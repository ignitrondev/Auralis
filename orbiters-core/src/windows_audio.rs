use super::OrbitersCoreClient;
use reqwest::{header, StatusCode};
use std::time::Duration;

const FULL_DOWNLOAD_HEAD_START: Duration = Duration::from_millis(500);
const DOWNLOAD_TIMEOUT: Duration = Duration::from_secs(10);

impl OrbitersCoreClient {
    pub(super) async fn download_windows_stream_bytes(
        &self,
        url: &str,
        user_agent: &str,
        expected_size: u64,
    ) -> Result<Vec<u8>, String> {
        tokio::time::timeout(
            DOWNLOAD_TIMEOUT,
            self.download_with_range_fallback(url, user_agent, expected_size),
        )
        .await
        .map_err(|_| String::from("The YouTube audio download timed out"))?
    }

    async fn download_with_range_fallback(
        &self,
        url: &str,
        user_agent: &str,
        expected_size: u64,
    ) -> Result<Vec<u8>, String> {
        let full = async {
            self.download_full_stream(url, user_agent)
                .await
                .and_then(|bytes| validate_audio_length(bytes, expected_size))
        };
        if expected_size == 0 {
            return full.await;
        }

        let ranged = async {
            self.download_stream_payload(url, user_agent, expected_size)
                .await
                .and_then(|bytes| validate_audio_length(bytes, expected_size))
        };
        tokio::pin!(full, ranged);

        let (full_result, range_result) =
            match tokio::time::timeout(FULL_DOWNLOAD_HEAD_START, &mut full).await {
                Ok(Ok(bytes)) => return Ok(bytes),
                Ok(Err(error)) => (Err(error), ranged.await),
                Err(_) => tokio::select! {
                    result = &mut full => match result {
                        Ok(bytes) => return Ok(bytes),
                        Err(error) => (Err(error), ranged.await),
                    },
                    result = &mut ranged => match result {
                        Ok(bytes) => return Ok(bytes),
                        Err(error) => (full.await, Err(error)),
                    },
                },
            };

        match (full_result, range_result) {
            (Ok(bytes), _) | (_, Ok(bytes)) => Ok(bytes),
            (Err(full_error), Err(range_error)) => Err(format!(
                "Full stream download failed: {full_error}. Byte-range download failed: {range_error}"
            )),
        }
    }

    async fn download_full_stream(&self, url: &str, user_agent: &str) -> Result<Vec<u8>, String> {
        let response = self
            .http
            .get(url)
            .header(header::USER_AGENT, user_agent)
            .send()
            .await
            .map_err(|error| error.without_url().to_string())?;
        let status = response.status();
        if status != StatusCode::OK {
            return Err(format!("YouTube stream returned HTTP {}", status.as_u16()));
        }
        response
            .bytes()
            .await
            .map(|bytes| bytes.to_vec())
            .map_err(|error| error.without_url().to_string())
    }
}

fn validate_audio_length(bytes: Vec<u8>, expected_size: u64) -> Result<Vec<u8>, String> {
    if bytes.is_empty() {
        return Err(String::from("YouTube returned an empty audio stream"));
    }
    if expected_size > 0 && bytes.len() as u64 != expected_size {
        return Err(format!(
            "YouTube returned {} of {expected_size} expected audio bytes",
            bytes.len()
        ));
    }
    Ok(bytes)
}

#[cfg(test)]
mod tests {
    use super::*;
    use reqwest::Client;
    use rustypipe::client::RustyPipe;
    use std::io::{BufRead, BufReader, Write};
    use std::net::TcpListener;
    use std::thread;
    use std::time::Duration;

    fn audio_client() -> OrbitersCoreClient {
        OrbitersCoreClient {
            rp: RustyPipe::new(),
            http: Client::builder()
                .no_proxy()
                .timeout(Duration::from_secs(3))
                .build()
                .unwrap(),
        }
    }

    fn serve_audio(
        request_count: usize,
        respond: impl Fn(usize, Option<&str>) -> (&'static str, Vec<u8>) + Send + Sync + 'static,
    ) -> (String, thread::JoinHandle<()>) {
        let listener = TcpListener::bind(("127.0.0.1", 0)).unwrap();
        let url = format!("http://{}/audio", listener.local_addr().unwrap());
        let server = thread::spawn(move || {
            thread::scope(|scope| {
                for index in 0..request_count {
                    let (stream, _) = listener.accept().unwrap();
                    let respond = &respond;
                    scope.spawn(move || respond_to_request(stream, index, respond));
                }
            });
        });
        (url, server)
    }

    fn respond_to_request(
        mut stream: std::net::TcpStream,
        index: usize,
        respond: impl Fn(usize, Option<&str>) -> (&'static str, Vec<u8>),
    ) {
        stream
            .set_read_timeout(Some(Duration::from_secs(3)))
            .unwrap();
        let mut reader = BufReader::new(&stream);
        let mut range = None;
        loop {
            let mut line = String::new();
            if reader.read_line(&mut line).unwrap() == 0 || line == "\r\n" {
                break;
            }
            if let Some((name, value)) = line.split_once(':') {
                if name.eq_ignore_ascii_case("range") {
                    range = Some(value.trim().to_owned());
                }
            }
        }
        let (status, body) = respond(index, range.as_deref());
        if write!(
            stream,
            "HTTP/1.1 {status}\r\nContent-Length: {}\r\nConnection: close\r\n\r\n",
            body.len()
        )
        .is_ok()
        {
            let _ = stream.write_all(&body);
        }
    }

    #[tokio::test]
    async fn windows_download_succeeds_when_range_requests_are_forbidden() {
        let (url, server) = serve_audio(1, |_, range| {
            if range.is_some() {
                ("403 Forbidden", Vec::new())
            } else {
                ("200 OK", b"audio".to_vec())
            }
        });
        let audio = audio_client()
            .download_windows_stream_bytes(&url, "test-client", 5)
            .await;
        assert_eq!(audio.unwrap(), b"audio");
        server.join().unwrap();
    }

    #[tokio::test]
    async fn windows_download_falls_back_to_ranges_when_full_request_is_forbidden() {
        let (url, server) = serve_audio(2, |index, range| match (index, range) {
            (0, None) => ("403 Forbidden", Vec::new()),
            (1, Some("bytes=0-4")) => ("206 Partial Content", b"audio".to_vec()),
            _ => panic!("Unexpected request {index} with range {range:?}"),
        });
        let audio = audio_client()
            .download_windows_stream_bytes(&url, "test-client", 5)
            .await;
        assert_eq!(audio.unwrap(), b"audio");
        server.join().unwrap();
    }

    #[tokio::test]
    async fn windows_download_reports_the_offset_of_a_subsequent_403() {
        let (url, server) = serve_audio(3, |index, range| match (index, range) {
            (0, None) => ("200 OK", b"incomplete".to_vec()),
            (1, Some("bytes=0-524287")) => ("206 Partial Content", vec![1; 524_288]),
            (2, Some("bytes=524288-524288")) => ("403 Forbidden", Vec::new()),
            _ => panic!("Unexpected request {index} with range {range:?}"),
        });
        let audio = audio_client()
            .download_windows_stream_bytes(&url, "test-client", 524_289)
            .await;
        let error = audio.err().expect("A partial download must fail");
        assert!(error.contains("HTTP 403 at byte 524288"), "{error}");
        server.join().unwrap();
    }

    #[tokio::test]
    async fn windows_download_uses_a_fast_range_when_the_full_response_stalls() {
        let (url, server) = serve_audio(2, |index, range| match (index, range) {
            (0, None) => {
                thread::sleep(Duration::from_secs(2));
                ("200 OK", b"audio".to_vec())
            }
            (1, Some("bytes=0-4")) => ("206 Partial Content", b"audio".to_vec()),
            _ => panic!("Unexpected request {index} with range {range:?}"),
        });
        let client = audio_client();
        let audio = tokio::time::timeout(
            Duration::from_millis(1500),
            client.download_windows_stream_bytes(&url, "test-client", 5),
        )
        .await
        .expect("Playback must not wait for a stalled full response");
        assert_eq!(audio.unwrap(), b"audio");
        server.join().unwrap();
    }
}
