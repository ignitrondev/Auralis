pub mod model;

#[cfg(any(windows, test))]
mod windows_audio;

use model::{
    CoreAlbum, CoreAlbumDetail, CoreArtist, CoreArtistDetail, CoreAudioData, CoreCatalogItem,
    CoreCatalogSection, CoreError, CoreHomeFeed, CoreMood, CorePlaylist, CorePlaylistDetail,
    CoreSearchResults, CoreStream, CoreTrack,
};
use rustypipe::client::{ClientType, RustyPipe};
use rustypipe::model::{
    AlbumItem, ArtistItem, AudioFormat, MusicItem, MusicPlaylistItem, Thumbnail, TrackItem,
};
use std::sync::Arc;

uniffi::setup_scaffolding!();

#[derive(uniffi::Object)]
pub struct OrbitersCoreClient {
    rp: RustyPipe,
    http: reqwest::Client,
}

#[uniffi::export(async_runtime = "tokio")]
impl OrbitersCoreClient {
    #[uniffi::constructor]
    pub fn new() -> Result<Arc<Self>, CoreError> {
        let rp = RustyPipe::new();
        let http = reqwest::Client::builder()
            .user_agent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
            .build()
            .map_err(|e| CoreError::Network {
                detail: e.to_string(),
            })?;
        Ok(Arc::new(Self { rp, http }))
    }

    pub async fn home(&self) -> Result<CoreHomeFeed, CoreError> {
        let q = self.rp.query();
        let (charts_res, new_albums_res, genres_res) = tokio::join!(
            q.music_charts(None),
            q.music_new_albums(),
            q.music_genres()
        );

        let mut sections = Vec::new();
        if let Ok(charts) = charts_res {
            if !charts.top_tracks.is_empty() {
                sections.push(CoreCatalogSection {
                    title: String::from("Top songs"),
                    items: charts
                        .top_tracks
                        .into_iter()
                        .take(10)
                        .map(|t| CoreCatalogItem::Track { item: map_track(t) })
                        .collect(),
                });
            }
            if !charts.trending_tracks.is_empty() {
                sections.push(CoreCatalogSection {
                    title: String::from("Trending"),
                    items: charts
                        .trending_tracks
                        .into_iter()
                        .take(10)
                        .map(|t| CoreCatalogItem::Track { item: map_track(t) })
                        .collect(),
                });
            }
            if !charts.playlists.is_empty() {
                sections.push(CoreCatalogSection {
                    title: String::from("Charts & playlists"),
                    items: charts
                        .playlists
                        .into_iter()
                        .map(|p| CoreCatalogItem::Playlist {
                            item: map_playlist(p),
                        })
                        .collect(),
                });
            }
            if !charts.artists.is_empty() {
                sections.push(CoreCatalogSection {
                    title: String::from("Top artists"),
                    items: charts
                        .artists
                        .into_iter()
                        .map(|a| CoreCatalogItem::Artist {
                            item: map_artist(a),
                        })
                        .collect(),
                });
            }
        }

        if let Ok(albums) = new_albums_res {
            if !albums.is_empty() {
                sections.push(CoreCatalogSection {
                    title: String::from("New releases"),
                    items: albums
                        .into_iter()
                        .map(|a| CoreCatalogItem::Album { item: map_album(a) })
                        .collect(),
                });
            }
        }

        let moods = genres_res
            .unwrap_or_default()
            .into_iter()
            .take(14)
            .map(|g| CoreMood {
                id: g.id,
                label: g.name,
            })
            .collect();

        if sections.is_empty() {
            return Err(CoreError::Api {
                detail: String::from("Could not load YouTube Music home feed."),
            });
        }

        Ok(CoreHomeFeed { sections, moods })
    }

    pub async fn mood(&self, mood_id: String) -> Result<CoreHomeFeed, CoreError> {
        let genre = self
            .rp
            .query()
            .music_genre(&mood_id)
            .await
            .map_err(|e| CoreError::Api {
                detail: e.to_string(),
            })?;

        let sections = genre
            .sections
            .into_iter()
            .filter(|s| !s.playlists.is_empty())
            .map(|s| CoreCatalogSection {
                title: s.name,
                items: s
                    .playlists
                    .into_iter()
                    .map(|p| CoreCatalogItem::Playlist {
                        item: map_playlist(p),
                    })
                    .collect(),
            })
            .collect();

        Ok(CoreHomeFeed {
            sections,
            moods: Vec::new(),
        })
    }

    pub async fn search(&self, query: String) -> Result<CoreSearchResults, CoreError> {
        let res = self
            .rp
            .query()
            .music_search_main(&query)
            .await
            .map_err(|e| CoreError::Api {
                detail: e.to_string(),
            })?;

        let mut tracks = Vec::new();
        let mut albums = Vec::new();
        let mut playlists = Vec::new();
        let mut artists = Vec::new();

        for item in res.items.items {
            match item {
                MusicItem::Track(t) => tracks.push(map_track(t)),
                MusicItem::Album(a) => albums.push(map_album(a)),
                MusicItem::Playlist(p) => playlists.push(map_playlist(p)),
                MusicItem::Artist(a) => artists.push(map_artist(a)),
                MusicItem::User(_) => {}
            }
        }

        Ok(CoreSearchResults {
            query,
            tracks,
            albums,
            playlists,
            artists,
        })
    }

    pub async fn album(&self, id: String) -> Result<CoreAlbumDetail, CoreError> {
        let album = self
            .rp
            .query()
            .music_album(&id)
            .await
            .map_err(|e| CoreError::Api {
                detail: e.to_string(),
            })?;

        let artwork = best_thumbnail(&album.cover);
        let artists = join_artists(&album.artists);
        let tracks = album
            .tracks
            .into_iter()
            .map(|mut t| {
                if t.cover.is_empty() {
                    if let Some(ref url) = artwork {
                        return CoreTrack {
                            id: t.id,
                            title: t.name,
                            artists: if t.artists.is_empty() {
                                artists.clone()
                            } else {
                                join_artists(&t.artists)
                            },
                            album: Some(album.name.clone()),
                            duration_ms: t.duration.map(|s| u64::from(s) * 1000),
                            artwork_url: Some(url.clone()),
                        };
                    }
                }
                if t.artists.is_empty() {
                    t.artists = album.artists.clone();
                }
                map_track(t)
            })
            .collect::<Vec<_>>();

        let track_count_text = Some(format!("{} songs", album.track_count));
        Ok(CoreAlbumDetail {
            album: CoreAlbum {
                id: album.id,
                title: album.name,
                artists,
                year: album.year.map(|y| y.to_string()),
                artwork_url: artwork,
            },
            tracks,
            description: album.description.map(rich_text_to_string),
            track_count_text,
        })
    }

    pub async fn playlist(&self, id: String) -> Result<CorePlaylistDetail, CoreError> {
        let playlist = self
            .rp
            .query()
            .music_playlist(&id)
            .await
            .map_err(|e| CoreError::Api {
                detail: e.to_string(),
            })?;

        let tracks = playlist
            .tracks
            .items
            .into_iter()
            .map(map_track)
            .collect::<Vec<_>>();
        let track_count_text = playlist
            .track_count
            .map(|c| format!("{c} songs"))
            .or_else(|| Some(format!("{} songs", tracks.len())));

        Ok(CorePlaylistDetail {
            playlist: CorePlaylist {
                id: playlist.id,
                title: playlist.name,
                author: playlist.channel.map(|c| c.name),
                subtitle: track_count_text.clone(),
                artwork_url: best_thumbnail(&playlist.thumbnail),
            },
            tracks,
            description: playlist.description.map(rich_text_to_string),
            track_count_text,
        })
    }

    pub async fn artist(&self, id: String) -> Result<CoreArtistDetail, CoreError> {
        let artist = self
            .rp
            .query()
            .music_artist(&id, false)
            .await
            .map_err(|e| CoreError::Api {
                detail: e.to_string(),
            })?;

        let top_tracks = artist.tracks.into_iter().map(map_track).collect();
        let mut sections = Vec::new();
        if !artist.albums.is_empty() {
            sections.push(CoreCatalogSection {
                title: String::from("Albums & singles"),
                items: artist
                    .albums
                    .into_iter()
                    .map(|a| CoreCatalogItem::Album { item: map_album(a) })
                    .collect(),
            });
        }
        if !artist.playlists.is_empty() {
            sections.push(CoreCatalogSection {
                title: String::from("Featured playlists"),
                items: artist
                    .playlists
                    .into_iter()
                    .map(|p| CoreCatalogItem::Playlist {
                        item: map_playlist(p),
                    })
                    .collect(),
            });
        }
        if !artist.similar_artists.is_empty() {
            sections.push(CoreCatalogSection {
                title: String::from("Fans might also like"),
                items: artist
                    .similar_artists
                    .into_iter()
                    .map(|a| CoreCatalogItem::Artist {
                        item: map_artist(a),
                    })
                    .collect(),
            });
        }

        let subtitle = artist.subscriber_count.map(format_subscribers);
        Ok(CoreArtistDetail {
            artist: CoreArtist {
                id: artist.id,
                name: artist.name,
                subtitle,
                artwork_url: best_thumbnail(&artist.header_image),
            },
            description: artist.description,
            top_tracks,
            sections,
        })
    }

    pub async fn resolve_stream(
        &self,
        track_id: String,
        prefer_mp4: bool,
    ) -> Result<CoreStream, CoreError> {
        if let Ok((stream, _)) = self.resolve_visionos_stream(&track_id, prefer_mp4).await {
            return Ok(stream);
        }
        if let Ok((stream, _)) = self.resolve_android_vr_stream(&track_id, prefer_mp4).await {
            return Ok(stream);
        }

        let player = self
            .rp
            .query()
            .player(&track_id)
            .await
            .map_err(|e| CoreError::Api {
                detail: e.to_string(),
            })?;

        let mut streams = player.audio_streams;
        if prefer_mp4 {
            let m4a: Vec<_> = streams
                .iter()
                .filter(|s| matches!(s.format, AudioFormat::M4a))
                .cloned()
                .collect();
            if !m4a.is_empty() {
                streams = m4a;
            }
        }
        streams.sort_by_key(|s| std::cmp::Reverse(s.bitrate));

        let chosen = streams.into_iter().next().ok_or_else(|| CoreError::NoStream {
            detail: String::from("No playable audio stream returned for this track."),
        })?;

        Ok(CoreStream {
            track_id,
            url: chosen.url,
            mime_type: chosen.mime,
            content_length_bytes: if chosen.size > 0 {
                Some(chosen.size)
            } else {
                None
            },
            duration_ms: chosen.duration_ms.map(u64::from),
            loudness_db: chosen.loudness_db.map(f64::from),
        })
    }

    pub async fn fetch_audio_bytes(&self, track_id: String) -> Result<CoreAudioData, CoreError> {
        let primary_err = match self.resolve_visionos_stream(&track_id, true).await {
            Ok((stream, ua)) => {
                let expected = stream.content_length_bytes.unwrap_or(0);
                match self.download_stream_bytes(&stream.url, &ua, expected).await {
                    Ok(bytes) if !bytes.is_empty() => {
                        return Ok(CoreAudioData {
                            bytes,
                            duration_ms: stream.duration_ms,
                        });
                    }
                    Ok(_) => String::from("Empty audio stream returned."),
                    Err(e) => e,
                }
            }
            Err(e) => e,
        };

        if let Ok((stream, ua)) = self.resolve_android_vr_stream(&track_id, true).await {
            let expected = stream.content_length_bytes.unwrap_or(0);
            if let Ok(bytes) = self.download_stream_bytes(&stream.url, &ua, expected).await {
                if !bytes.is_empty() {
                    return Ok(CoreAudioData {
                        bytes,
                        duration_ms: stream.duration_ms,
                    });
                }
            }
        }

        let q = self.rp.query();
        let clients = [ClientType::Ios, ClientType::Tv, ClientType::Android];

        for ctype in clients {
            let Ok(player) = q.player_from_client(&track_id, ctype).await else {
                continue;
            };

            let mut streams = player
                .audio_streams
                .into_iter()
                .filter(|s| matches!(s.format, AudioFormat::M4a))
                .collect::<Vec<_>>();
            streams.sort_by_key(|s| std::cmp::Reverse(s.bitrate));

            let Some(chosen) = streams.into_iter().next() else {
                continue;
            };

            let ua = q.user_agent(ctype).into_owned();
            let duration_ms = chosen.duration_ms.map(u64::from);

            if let Ok(bytes) = self.download_stream_bytes(&chosen.url, &ua, chosen.size).await {
                if !bytes.is_empty() {
                    return Ok(CoreAudioData { bytes, duration_ms });
                }
            }
        }

        Err(CoreError::Network {
            detail: primary_err,
        })
    }

    pub async fn fetch_image_bytes(&self, url: String) -> Result<Vec<u8>, CoreError> {
        let resp = self
            .http
            .get(&url)
            .send()
            .await
            .map_err(|e| CoreError::Network {
                detail: e.to_string(),
            })?;
        if !resp.status().is_success() {
            return Err(CoreError::Network {
                detail: format!("HTTP {}", resp.status().as_u16()),
            });
        }
        resp.bytes()
            .await
            .map(|b| b.to_vec())
            .map_err(|e| CoreError::Network {
                detail: e.to_string(),
            })
    }
}

const VISIONOS_USER_AGENT: &str = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15";
const WATCH_USER_AGENT: &str = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

const ANDROID_VR_CLIENTS: [(&str, &str); 2] = [
    (
        "1.61.48",
        "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
    ),
    (
        "1.43.32",
        "com.google.android.apps.youtube.vr.oculus/1.43.32 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
    ),
];

impl OrbitersCoreClient {
    async fn resolve_visionos_stream(
        &self,
        track_id: &str,
        prefer_mp4: bool,
    ) -> Result<(CoreStream, String), String> {
        let watch_url = format!(
            "https://www.youtube.com/watch?v={track_id}&bpctr=9999999999&has_verified=1"
        );
        let watch_resp = self
            .http
            .get(&watch_url)
            .header(reqwest::header::USER_AGENT, WATCH_USER_AGENT)
            .header(reqwest::header::ACCEPT_LANGUAGE, "en-US,en;q=0.5")
            .header(reqwest::header::COOKIE, "PREF=hl=en&tz=UTC; SOCS=CAI")
            .send()
            .await
            .map_err(|e| format!("Watch page request failed: {e}"))?;

        let mut cookies = vec![String::from("PREF=hl=en&tz=UTC"), String::from("SOCS=CAI")];
        for val in watch_resp.headers().get_all(reqwest::header::SET_COOKIE) {
            if let Ok(s) = val.to_str() {
                if let Some(pair) = s.split(';').next() {
                    if !pair.is_empty() {
                        cookies.push(pair.to_string());
                    }
                }
            }
        }
        let cookie_header = cookies.join("; ");
        let html = watch_resp
            .text()
            .await
            .map_err(|e| format!("Failed reading watch page: {e}"))?;
        let visitor_data = extract_json_string_field(&html, "VISITOR_DATA");

        let mut req = self
            .http
            .post("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
            .header(reqwest::header::USER_AGENT, VISIONOS_USER_AGENT)
            .header("X-YouTube-Client-Name", "101")
            .header("X-YouTube-Client-Version", "1.02")
            .header("Origin", "https://www.youtube.com")
            .header(reqwest::header::COOKIE, &cookie_header);
        if let Some(ref vd) = visitor_data {
            req = req.header("X-Goog-Visitor-Id", vd);
        }

        let body = serde_json::json!({
            "videoId": track_id,
            "context": {
                "client": {
                    "clientName": "VISIONOS",
                    "clientVersion": "1.02",
                    "deviceMake": "Apple",
                    "deviceModel": "RealityDevice17,1",
                    "hl": "en",
                    "timeZone": "UTC",
                    "utcOffsetMinutes": 0,
                    "osName": "visionOS",
                    "osVersion": "26.5.23O471",
                    "userAgent": VISIONOS_USER_AGENT
                }
            },
            "playbackContext": {
                "contentPlaybackContext": {
                    "html5Preference": "HTML5_PREF_WANTS"
                }
            },
            "contentCheckOk": true,
            "racyCheckOk": true
        });

        let resp = req
            .json(&body)
            .send()
            .await
            .map_err(|e| format!("Player request failed: {e}"))?;

        if !resp.status().is_success() {
            return Err(format!("Player API returned HTTP {}", resp.status().as_u16()));
        }

        let root: serde_json::Value = resp
            .json()
            .await
            .map_err(|e| format!("Invalid player response: {e}"))?;

        let stream = extract_stream_from_player_json(track_id, &root, prefer_mp4)?;
        Ok((stream, VISIONOS_USER_AGENT.to_string()))
    }
    async fn resolve_android_vr_stream(
        &self,
        track_id: &str,
        prefer_mp4: bool,
    ) -> Result<(CoreStream, String), String> {
        let mut last_err = String::from("No direct audio stream found");

        for (client_version, user_agent) in ANDROID_VR_CLIENTS {
            match self
                .resolve_android_vr_with_version(track_id, prefer_mp4, client_version, user_agent)
                .await
            {
                Ok(found) => return Ok(found),
                Err(err) => last_err = err,
            }
        }

        Err(last_err)
    }

    async fn resolve_android_vr_with_version(
        &self,
        track_id: &str,
        prefer_mp4: bool,
        client_version: &str,
        user_agent: &str,
    ) -> Result<(CoreStream, String), String> {
        let mut client_ctx = serde_json::json!({
            "clientName": "ANDROID_VR",
            "clientVersion": client_version,
            "deviceMake": "Oculus",
            "deviceModel": "Quest 3",
            "androidSdkVersion": 32,
            "osName": "Android",
            "osVersion": "12L",
            "hl": "en",
            "gl": "US"
        });

        let visitor_data = self
            .fetch_vr_visitor_data(&client_ctx, client_version, user_agent)
            .await;
        if let Some(ref vd) = visitor_data {
            if let Some(obj) = client_ctx.as_object_mut() {
                obj.insert("visitorData".to_string(), serde_json::Value::String(vd.clone()));
            }
        }

        let body = serde_json::json!({
            "videoId": track_id,
            "context": {
                "client": client_ctx
            },
            "contentCheckOk": true,
            "racyCheckOk": true
        });

        let mut req = self
            .http
            .post("https://youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false")
            .header(reqwest::header::USER_AGENT, user_agent)
            .header("X-YouTube-Client-Name", "28")
            .header("X-YouTube-Client-Version", client_version);
        if let Some(ref vd) = visitor_data {
            req = req.header("X-Goog-Visitor-Id", vd);
        }

        let resp = req
            .json(&body)
            .send()
            .await
            .map_err(|e| format!("Player request failed: {e}"))?;

        if !resp.status().is_success() {
            return Err(format!("Player API returned HTTP {}", resp.status().as_u16()));
        }

        let root: serde_json::Value = resp
            .json()
            .await
            .map_err(|e| format!("Invalid player response: {e}"))?;

        let stream = extract_stream_from_player_json(track_id, &root, prefer_mp4)?;
        Ok((stream, user_agent.to_string()))
    }

    async fn fetch_vr_visitor_data(
        &self,
        client_ctx: &serde_json::Value,
        client_version: &str,
        user_agent: &str,
    ) -> Option<String> {
        let body = serde_json::json!({
            "context": {
                "client": client_ctx
            }
        });
        let resp = self
            .http
            .post("https://youtubei.googleapis.com/youtubei/v1/visitor_id?prettyPrint=false")
            .header(reqwest::header::USER_AGENT, user_agent)
            .header("X-YouTube-Client-Name", "28")
            .header("X-YouTube-Client-Version", client_version)
            .json(&body)
            .send()
            .await
            .ok()?;
        let root: serde_json::Value = resp.json().await.ok()?;
        root.pointer("/responseContext/visitorData")
            .and_then(|v| v.as_str())
            .filter(|s| !s.is_empty())
            .map(ToString::to_string)
    }

    async fn download_stream_bytes(
        &self,
        url: &str,
        user_agent: &str,
        expected_size: u64,
    ) -> Result<Vec<u8>, String> {
        #[cfg(windows)]
        return self
            .download_windows_stream_bytes(url, user_agent, expected_size)
            .await;
        #[cfg(not(windows))]
        self.download_stream_payload(url, user_agent, expected_size)
            .await
    }

    async fn download_stream_payload(
        &self,
        url: &str,
        user_agent: &str,
        expected_size: u64,
    ) -> Result<Vec<u8>, String> {
        let chunk_size: u64 = 512 * 1024;
        if expected_size > 0 {
            let mut out = Vec::with_capacity(expected_size as usize);
            let mut offset = 0u64;
            while offset < expected_size {
                let end = (offset + chunk_size - 1).min(expected_size - 1);
                let resp = self
                    .http
                    .get(url)
                    .header(reqwest::header::USER_AGENT, user_agent)
                    .header(reqwest::header::RANGE, format!("bytes={offset}-{end}"))
                    .send()
                    .await
                    .map_err(|e| {
                        if cfg!(any(windows, test)) {
                            format!("Stream download failed at byte {offset}: {}", e.without_url())
                        } else {
                            format!("Stream download failed: {e}")
                        }
                    })?;

                let status = resp.status();
                if !status.is_success() {
                    let detail = format!("YouTube stream returned HTTP {}", status.as_u16());
                    return Err(if cfg!(any(windows, test)) {
                        format!("{detail} at byte {offset}")
                    } else {
                        detail
                    });
                }
                let chunk = resp
                    .bytes()
                    .await
                    .map_err(|e| {
                        if cfg!(any(windows, test)) {
                            format!("Failed reading audio chunk at byte {offset}: {}", e.without_url())
                        } else {
                            format!("Failed reading audio chunk: {e}")
                        }
                    })?;
                if cfg!(any(windows, test)) && status == reqwest::StatusCode::OK {
                    return Ok(chunk.to_vec());
                }
                if chunk.is_empty() {
                    break;
                }
                out.extend_from_slice(&chunk);
                offset += chunk.len() as u64;
                if status == reqwest::StatusCode::OK {
                    break;
                }
            }
            return Ok(out);
        }

        let resp = self
            .http
            .get(url)
            .header(reqwest::header::USER_AGENT, user_agent)
            .send()
            .await
            .map_err(|e| format!("Stream download failed: {e}"))?;

        if !resp.status().is_success() {
            return Err(format!(
                "YouTube stream returned HTTP {}",
                resp.status().as_u16()
            ));
        }

        resp.bytes()
            .await
            .map(|b| b.to_vec())
            .map_err(|e| format!("Failed reading audio stream: {e}"))
    }
}

fn extract_json_string_field(text: &str, key: &str) -> Option<String> {
    let marker = format!("\"{key}\":\"");
    let start = text.find(&marker)? + marker.len();
    let rest = &text[start..];
    let end = rest.find('"')?;
    Some(rest[..end].to_string())
}

fn extract_stream_from_player_json(
    track_id: &str,
    root: &serde_json::Value,
    prefer_mp4: bool,
) -> Result<CoreStream, String> {
    let status = root
        .pointer("/playabilityStatus/status")
        .and_then(|v| v.as_str())
        .unwrap_or("");
    if status != "OK" {
        let reason = root
            .pointer("/playabilityStatus/reason")
            .and_then(|v| v.as_str())
            .unwrap_or("Track unavailable");
        return Err(reason.to_string());
    }

    let formats = root
        .pointer("/streamingData/adaptiveFormats")
        .and_then(|v| v.as_array())
        .ok_or_else(|| String::from("No adaptive formats in player response"))?;

    let mut candidates: Vec<&serde_json::Value> = formats
        .iter()
        .filter(|f| {
            let mime = f.get("mimeType").and_then(|m| m.as_str()).unwrap_or("");
            let has_url = f.get("url").and_then(|u| u.as_str()).is_some();
            if !has_url || !mime.starts_with("audio/") {
                return false;
            }
            if prefer_mp4 {
                mime.contains("audio/mp4")
            } else {
                true
            }
        })
        .collect();

    if candidates.is_empty() && prefer_mp4 {
        candidates = formats
            .iter()
            .filter(|f| {
                let mime = f.get("mimeType").and_then(|m| m.as_str()).unwrap_or("");
                mime.starts_with("audio/") && f.get("url").and_then(|u| u.as_str()).is_some()
            })
            .collect();
    }

    candidates.sort_by_key(|f| {
        std::cmp::Reverse(f.get("bitrate").and_then(|b| b.as_u64()).unwrap_or(0))
    });

    let chosen = candidates
        .into_iter()
        .next()
        .ok_or_else(|| String::from("No direct audio stream found"))?;

    let url = chosen
        .get("url")
        .and_then(|u| u.as_str())
        .ok_or_else(|| String::from("Missing stream URL"))?
        .to_string();
    let mime_type = chosen
        .get("mimeType")
        .and_then(|m| m.as_str())
        .unwrap_or("audio/mp4")
        .to_string();
    let content_length_bytes = chosen
        .get("contentLength")
        .and_then(|c| c.as_str())
        .and_then(|s| s.parse::<u64>().ok())
        .or_else(|| chosen.get("contentLength").and_then(|c| c.as_u64()));
    let duration_ms = chosen
        .get("approxDurationMs")
        .and_then(|d| d.as_str())
        .and_then(|s| s.parse::<u64>().ok())
        .or_else(|| chosen.get("approxDurationMs").and_then(|d| d.as_u64()));
    let loudness_db = root
        .pointer("/playerConfig/audioConfig/loudnessDb")
        .and_then(|v| v.as_f64());

    Ok(CoreStream {
        track_id: track_id.to_string(),
        url,
        mime_type,
        content_length_bytes,
        duration_ms,
        loudness_db,
    })
}

fn best_thumbnail(thumbs: &[Thumbnail]) -> Option<String> {
    thumbs
        .iter()
        .max_by_key(|t| t.width.saturating_mul(t.height))
        .map(|t| t.url.clone())
}

fn join_artists(artists: &[rustypipe::model::ArtistId]) -> String {
    artists
        .iter()
        .map(|a| a.name.as_str())
        .collect::<Vec<_>>()
        .join(", ")
}

fn map_track(t: TrackItem) -> CoreTrack {
    CoreTrack {
        id: t.id,
        title: t.name,
        artists: join_artists(&t.artists),
        album: t.album.map(|a| a.name),
        duration_ms: t.duration.map(|s| u64::from(s) * 1000),
        artwork_url: best_thumbnail(&t.cover),
    }
}

fn map_album(a: AlbumItem) -> CoreAlbum {
    CoreAlbum {
        id: a.id,
        title: a.name,
        artists: join_artists(&a.artists),
        year: a.year.map(|y| y.to_string()),
        artwork_url: best_thumbnail(&a.cover),
    }
}

fn map_playlist(p: MusicPlaylistItem) -> CorePlaylist {
    CorePlaylist {
        id: p.id,
        title: p.name,
        author: p.channel.map(|c| c.name),
        subtitle: p.track_count.map(|c| format!("{c} songs")),
        artwork_url: best_thumbnail(&p.thumbnail),
    }
}

fn map_artist(a: ArtistItem) -> CoreArtist {
    CoreArtist {
        id: a.id,
        name: a.name,
        subtitle: a.subscriber_count.map(format_subscribers),
        artwork_url: best_thumbnail(&a.avatar),
    }
}

fn rich_text_to_string(rt: rustypipe::model::richtext::RichText) -> String {
    use rustypipe::model::richtext::TextComponent;
    rt.0.into_iter()
        .map(|c| match c {
            TextComponent::Text { text, .. }
            | TextComponent::Web { text, .. }
            | TextComponent::YouTube { text, .. } => text,
            _ => String::new(),
        })
        .collect::<String>()
}

fn format_subscribers(count: u64) -> String {
    if count >= 1_000_000 {
        format!("{:.1}M subscribers", count as f64 / 1_000_000.0)
    } else if count >= 1_000 {
        format!("{:.1}K subscribers", count as f64 / 1_000.0)
    } else {
        format!("{count} subscribers")
    }
}
