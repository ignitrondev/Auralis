use thiserror::Error;

#[derive(Debug, Error, uniffi::Error)]
pub enum CoreError {
    #[error("{detail}")]
    Network { detail: String },
    #[error("{detail}")]
    Api { detail: String },
    #[error("{detail}")]
    NoStream { detail: String },
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct CoreTrack {
    pub id: String,
    pub title: String,
    pub artists: String,
    pub album: Option<String>,
    pub duration_ms: Option<u64>,
    pub artwork_url: Option<String>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct CoreAlbum {
    pub id: String,
    pub title: String,
    pub artists: String,
    pub year: Option<String>,
    pub artwork_url: Option<String>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct CorePlaylist {
    pub id: String,
    pub title: String,
    pub author: Option<String>,
    pub subtitle: Option<String>,
    pub artwork_url: Option<String>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct CoreArtist {
    pub id: String,
    pub name: String,
    pub subtitle: Option<String>,
    pub artwork_url: Option<String>,
}

#[derive(Debug, Clone, uniffi::Enum)]
pub enum CoreCatalogItem {
    Track { item: CoreTrack },
    Album { item: CoreAlbum },
    Playlist { item: CorePlaylist },
    Artist { item: CoreArtist },
}

impl CoreCatalogItem {
    pub fn title(&self) -> &str {
        match self {
            Self::Track { item } => &item.title,
            Self::Album { item } => &item.title,
            Self::Playlist { item } => &item.title,
            Self::Artist { item } => &item.name,
        }
    }

    pub fn subtitle(&self) -> String {
        match self {
            Self::Track { item } => item.artists.clone(),
            Self::Album { item } => match (item.artists.is_empty(), &item.year) {
                (false, Some(y)) => format!("{} • {}", item.artists, y),
                (false, None) => item.artists.clone(),
                (true, Some(y)) => y.clone(),
                (true, None) => String::from("Album"),
            },
            Self::Playlist { item } => match (&item.author, &item.subtitle) {
                (Some(a), Some(s)) if !a.is_empty() && !s.is_empty() => format!("{a} • {s}"),
                (Some(a), _) if !a.is_empty() => a.clone(),
                (_, Some(s)) if !s.is_empty() => s.clone(),
                _ => String::from("Playlist"),
            },
            Self::Artist { item } => item
                .subtitle
                .clone()
                .unwrap_or_else(|| String::from("Artist")),
        }
    }

    pub fn artwork_url(&self) -> Option<&str> {
        match self {
            Self::Track { item } => item.artwork_url.as_deref(),
            Self::Album { item } => item.artwork_url.as_deref(),
            Self::Playlist { item } => item.artwork_url.as_deref(),
            Self::Artist { item } => item.artwork_url.as_deref(),
        }
    }

    pub fn badge(&self) -> &'static str {
        match self {
            Self::Track { .. } => "SONG",
            Self::Album { .. } => "ALBUM",
            Self::Playlist { .. } => "PLAYLIST",
            Self::Artist { .. } => "ARTIST",
        }
    }
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct CoreCatalogSection {
    pub title: String,
    pub items: Vec<CoreCatalogItem>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct CoreMood {
    pub id: String,
    pub label: String,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct CoreHomeFeed {
    pub sections: Vec<CoreCatalogSection>,
    pub moods: Vec<CoreMood>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct CoreSearchResults {
    pub query: String,
    pub tracks: Vec<CoreTrack>,
    pub albums: Vec<CoreAlbum>,
    pub playlists: Vec<CorePlaylist>,
    pub artists: Vec<CoreArtist>,
}

impl CoreSearchResults {
    pub fn is_empty(&self) -> bool {
        self.tracks.is_empty()
            && self.albums.is_empty()
            && self.playlists.is_empty()
            && self.artists.is_empty()
    }
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct CoreAlbumDetail {
    pub album: CoreAlbum,
    pub tracks: Vec<CoreTrack>,
    pub description: Option<String>,
    pub track_count_text: Option<String>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct CorePlaylistDetail {
    pub playlist: CorePlaylist,
    pub tracks: Vec<CoreTrack>,
    pub description: Option<String>,
    pub track_count_text: Option<String>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct CoreArtistDetail {
    pub artist: CoreArtist,
    pub description: Option<String>,
    pub top_tracks: Vec<CoreTrack>,
    pub sections: Vec<CoreCatalogSection>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct CoreStream {
    pub track_id: String,
    pub url: String,
    pub mime_type: String,
    pub content_length_bytes: Option<u64>,
    pub duration_ms: Option<u64>,
    pub loudness_db: Option<f64>,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct CoreAudioData {
    pub bytes: Vec<u8>,
    pub duration_ms: Option<u64>,
}
