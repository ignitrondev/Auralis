use super::OrbitersCoreClient;
use reqwest::{header, StatusCode};

impl OrbitersCoreClient {
    pub(super) async fn download_windows_stream_bytes(
        &self,
        url: &str,
        user_agent: &str,
        expected_size: u64,
    ) -> Result<Vec<u8>, String> {
        let full_error = match self
            .download_full_stream(url, user_agent)
            .await
            .and_then(|bytes| validate_audio_length(bytes, expected_size))
        {
            Ok(bytes) => return Ok(bytes),
            Err(error) if expected_size == 0 => return Err(error),
            Err(error) => error,
        };

        self.download_stream_payload(url, user_agent, expected_size)
            .await
            .and_then(|bytes| validate_audio_length(bytes, expected_size))
            .map_err(|error| {
                format!("Full stream download failed: {full_error}. Byte-range download failed: {error}")
            })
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
        respond: impl Fn(usize, Option<&str>) -> (&'static str, Vec<u8>) + Send + 'static,
    ) -> (String, thread::JoinHandle<()>) {
        let listener = TcpListener::bind(("127.0.0.1", 0)).unwrap();
        let url = format!("http://{}/audio", listener.local_addr().unwrap());
        let server = thread::spawn(move || {
            for index in 0..request_count {
                let (mut stream, _) = listener.accept().unwrap();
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
                write!(
                    stream,
                    "HTTP/1.1 {status}\r\nContent-Length: {}\r\nConnection: close\r\n\r\n",
                    body.len()
                )
                .unwrap();
                stream.write_all(&body).unwrap();
            }
        });
        (url, server)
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
}
