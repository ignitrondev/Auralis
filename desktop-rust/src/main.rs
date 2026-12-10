#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod audio;
mod icons;
mod single_instance;
mod theme;
mod tray;

use audio::AudioEngine;
use iced::animation::{Animation, Easing};
use iced::time::Instant;
use iced::widget::{
    button, canvas, column, container, image, pin, row, scrollable, slider, stack, text, text_input,
    Space,
};
use iced::{window, Alignment, Border, Color, Element, Length, Padding, Size, Subscription, Task, Theme};
use orbiters_core::model::{
    CoreAlbum as Album, CoreAlbumDetail as AlbumDetail, CoreArtist as Artist,
    CoreArtistDetail as ArtistDetail, CoreCatalogItem as CatalogItem,
    CoreCatalogSection as CatalogSection, CoreHomeFeed as HomeFeed, CoreMood as Mood,
    CorePlaylist as Playlist, CorePlaylistDetail as PlaylistDetail,
    CoreSearchResults as SearchResults, CoreTrack as Track,
};
use orbiters_core::OrbitersCoreClient;
use std::collections::{HashMap, HashSet};
use std::sync::Arc;
use std::time::Duration;
use theme::{
    accent_pill_button, colors_close, extract_palette_from_bytes, glass_card, glass_panel,
    glass_slider_style, lerp_color, search_input_style, small_text_size, with_alpha, AtmosphereCanvas,
    DEFAULT_ACCENT, DEFAULT_SECONDARY, OBSIDIAN, TEXT_PRIMARY, TEXT_SECONDARY,
};

const SIDEBAR_WIDTH: f32 = 232.0;
const SIDEBAR_GAP: f32 = 16.0;
const TAB_SLIDE_DISTANCE: f32 = 48.0;

pub fn main() -> iced::Result {
    if !single_instance::acquire_or_focus_existing() {
        return Ok(());
    }
    let app = iced::application(OrbitersApp::boot, OrbitersApp::update, OrbitersApp::view)
        .title("Orbiters")
        .theme(|_: &OrbitersApp| Theme::Dark)
        .subscription(OrbitersApp::subscription)
        .window_size(Size::new(1180.0, 760.0))
        .exit_on_close_request(false);
    #[cfg(windows)]
    let app = app.default_font(iced::Font::with_name("Segoe UI"));
    app.run()
}

#[derive(Debug, Clone)]
enum Screen {
    Home,
    Search,
    Album(AlbumDetail),
    Playlist(PlaylistDetail),
    Artist(ArtistDetail),
}

enum PlaybackLoad {
    Idle,
    Loading { _request: iced::task::Handle },
    Ready,
}

#[derive(Debug, Clone)]
enum Message {
    GoHome,
    GoSearch,
    GoBack,
    SelectMood(Mood),
    SearchInputChanged(String),
    SubmitSearch,
    ClearSearch,
    HomeLoaded(Result<HomeFeed, String>, Option<Mood>),
    SearchLoaded(Result<SearchResults, String>),
    AlbumLoaded(Result<AlbumDetail, String>),
    PlaylistLoaded(Result<PlaylistDetail, String>),
    ArtistLoaded(Result<ArtistDetail, String>),
    OpenAlbum(Album),
    OpenPlaylist(Playlist),
    OpenArtist(Artist),
    PlayTrack(Track, Vec<Track>),
    AudioReady(u64, Result<(Vec<u8>, Option<u64>), String>),
    TogglePlay,
    PlayPrev,
    PlayNext,
    SeekChanged(f32),
    VolumeChanged(f32),
    ToggleMute,
    ToggleSidebar,
    ToggleReducedMotion,
    ToggleStayInBackground,
    WindowCloseRequested(window::Id),
    PollTray,
    RestoreWindow(Option<window::Id>),
    Tick,
    AnimTick,
    NavigationTick(Instant),
    ImageLoaded(String, Result<Vec<u8>, String>),
    DismissError,
}

struct OrbitersApp {
    api: Option<Arc<OrbitersCoreClient>>,
    audio: AudioEngine,
    back_stack: Vec<Screen>,
    home_feed: Option<HomeFeed>,
    home_moods: Vec<Mood>,
    selected_mood: Option<Mood>,
    search_query: String,
    search_results: Option<SearchResults>,
    loading: bool,
    error: Option<String>,
    queue: Vec<Track>,
    current_index: usize,
    current_track: Option<Track>,
    play_token: u64,
    is_playing: bool,
    playback_load: PlaybackLoad,
    position_ms: u64,
    duration_ms: u64,
    volume: f32,
    accent: Color,
    secondary: Color,
    target_accent: Color,
    target_secondary: Color,
    anim_phase: f32,
    sidebar_width: Animation<f32>,
    tab_offset: Animation<f32>,
    navigation_time: Instant,
    reduced_motion: bool,
    stay_in_background: bool,
    window_hidden: bool,
    main_window_id: Option<window::Id>,
    tray: Option<tray::SystemTray>,
    images: HashMap<String, image::Handle>,
    inflight_images: HashSet<String>,
}

impl OrbitersApp {
    fn boot() -> (Self, Task<Message>) {
        let (api, init_error) = match OrbitersCoreClient::new() {
            Ok(client) => (Some(client), None),
            Err(err) => (None, Some(err.to_string())),
        };

        let mut app = Self {
            api,
            audio: AudioEngine::new(),
            back_stack: vec![Screen::Home],
            home_feed: None,
            home_moods: Vec::new(),
            selected_mood: None,
            search_query: String::new(),
            search_results: None,
            loading: false,
            error: init_error,
            queue: Vec::new(),
            current_index: 0,
            current_track: None,
            play_token: 0,
            is_playing: false,
            playback_load: PlaybackLoad::Idle,
            position_ms: 0,
            duration_ms: 0,
            volume: 0.85,
            accent: DEFAULT_ACCENT,
            secondary: DEFAULT_SECONDARY,
            target_accent: DEFAULT_ACCENT,
            target_secondary: DEFAULT_SECONDARY,
            anim_phase: 0.4,
            sidebar_width: Animation::new(SIDEBAR_WIDTH),
            tab_offset: Animation::new(0.0),
            navigation_time: Instant::now(),
            reduced_motion: false,
            stay_in_background: true,
            window_hidden: false,
            main_window_id: None,
            tray: tray::SystemTray::new(),
            images: HashMap::new(),
            inflight_images: HashSet::new(),
        };

        let task = app.fetch_home(None);
        (app, task)
    }

    fn current_screen(&self) -> &Screen {
        self.back_stack.last().unwrap_or(&Screen::Home)
    }

    fn show_tab(&mut self, tab: Screen) {
        if !self.reduced_motion
            && std::mem::discriminant(self.current_screen()) != std::mem::discriminant(&tab)
        {
            let offset = if matches!(tab, Screen::Search) {
                TAB_SLIDE_DISTANCE
            } else {
                -TAB_SLIDE_DISTANCE
            };
            self.navigation_time = Instant::now();
            self.tab_offset = Animation::new(offset)
                .easing(Easing::EaseOutCubic)
                .quick()
                .go(0.0, self.navigation_time);
        }
        self.back_stack = vec![tab];
    }

    fn subscription(&self) -> Subscription<Message> {
        let mut subs = vec![window::close_requests().map(Message::WindowCloseRequested)];
        if self.tray.is_some() || cfg!(windows) {
            subs.push(iced::time::every(Duration::from_millis(180)).map(|_| Message::PollTray));
        }
        if self.is_playing {
            subs.push(iced::time::every(Duration::from_millis(300)).map(|_| Message::Tick));
        }
        let color_animating = !colors_close(self.accent, self.target_accent)
            || !colors_close(self.secondary, self.target_secondary);
        if !self.window_hidden && !self.reduced_motion && (color_animating || self.is_playing) {
            subs.push(iced::time::every(Duration::from_millis(33)).map(|_| Message::AnimTick));
        }
        if !self.window_hidden
            && (self.sidebar_width.is_animating(self.navigation_time)
                || self.tab_offset.is_animating(self.navigation_time))
        {
            subs.push(iced::time::every(Duration::from_millis(16)).map(Message::NavigationTick));
        }
        Subscription::batch(subs)
    }

    fn fetch_home(&mut self, mood: Option<Mood>) -> Task<Message> {
        self.show_tab(Screen::Home);
        let Some(api) = self.api.clone() else {
            return Task::none();
        };
        self.selected_mood = mood.clone();
        self.loading = true;
        self.error = None;
        Task::perform(
            async move {
                match &mood {
                    Some(m) => (
                        api.mood(m.id.clone()).await.map_err(|e| e.to_string()),
                        Some(m.clone()),
                    ),
                    None => (api.home().await.map_err(|e| e.to_string()), None),
                }
            },
            |(res, m)| Message::HomeLoaded(res, m),
        )
    }

    fn request_images(&mut self, urls: Vec<String>) -> Task<Message> {
        let Some(api) = self.api.clone() else {
            return Task::none();
        };
        let mut tasks = Vec::new();
        for url in urls {
            if url.is_empty() || self.images.contains_key(&url) || !self.inflight_images.insert(url.clone()) {
                continue;
            }
            let client = api.clone();
            let target = url.clone();
            tasks.push(Task::perform(
                async move {
                    let res = client
                        .fetch_image_bytes(target.clone())
                        .await
                        .map_err(|e| e.to_string());
                    (target, res)
                },
                |(u, r)| Message::ImageLoaded(u, r),
            ));
        }
        Task::batch(tasks)
    }

    fn collect_section_urls(sections: &[CatalogSection]) -> Vec<String> {
        let mut urls = Vec::new();
        for sec in sections {
            for item in sec.items.iter().take(12) {
                if let Some(url) = item.artwork_url() {
                    urls.push(url.to_string());
                }
            }
        }
        urls
    }

    fn start_track(&mut self, track: Track, queue: Vec<Track>) -> Task<Message> {
        let Some(api) = self.api.clone() else {
            return Task::none();
        };
        let normalized_queue = if queue.is_empty() {
            vec![track.clone()]
        } else {
            queue
        };
        let idx = normalized_queue
            .iter()
            .position(|t| t.id == track.id)
            .unwrap_or(0);
        self.queue = normalized_queue;
        self.current_index = idx;
        self.current_track = Some(track.clone());
        if let Some(ref tray) = self.tray {
            let label = if track.artists.is_empty() {
                track.title.clone()
            } else {
                format!("{} · {}", track.title, track.artists)
            };
            tray.set_tooltip(Some(&label));
        }
        self.play_token = self.play_token.wrapping_add(1);
        let token = self.play_token;
        self.audio.stop();
        self.is_playing = false;
        self.position_ms = 0;
        self.duration_ms = track.duration_ms.unwrap_or(0);
        self.error = None;

        let track_id = track.id.clone();
        let art_task = track
            .artwork_url
            .clone()
            .map(|u| self.request_images(vec![u]))
            .unwrap_or_else(Task::none);

        let audio_task = Task::perform(
            async move {
                let request = api.fetch_audio_bytes(track_id);
                let result = if cfg!(windows) {
                    tokio::time::timeout(Duration::from_secs(20), request)
                        .await
                        .map_err(|_| String::from("YouTube playback timed out. Press Play to retry."))?
                } else {
                    request.await
                };
                result
                    .map(|d| (d.bytes, d.duration_ms))
                    .map_err(|e| e.to_string())
            },
            move |res| Message::AudioReady(token, res),
        );
        let (audio_task, handle) = audio_task.abortable();
        self.playback_load = PlaybackLoad::Loading {
            _request: handle.abort_on_drop(),
        };

        Task::batch([art_task, audio_task])
    }

    fn toggle_playback(&mut self) -> Task<Message> {
        match &self.playback_load {
            PlaybackLoad::Loading { .. } => {}
            PlaybackLoad::Ready => self.is_playing = self.audio.toggle(),
            PlaybackLoad::Idle => {
                if let Some(track) = self.current_track.clone() {
                    return self.start_track(track, self.queue.clone());
                }
            }
        }
        Task::none()
    }

    fn update(&mut self, message: Message) -> Task<Message> {
        match message {
            Message::GoHome => self.fetch_home(None),
            Message::GoSearch => {
                self.show_tab(Screen::Search);
                Task::none()
            }
            Message::GoBack => {
                if self.back_stack.len() > 1 {
                    self.back_stack.pop();
                }
                Task::none()
            }
            Message::SelectMood(mood) => {
                let next = if self.selected_mood.as_ref().map(|m| &m.id) == Some(&mood.id) {
                    None
                } else {
                    Some(mood)
                };
                self.fetch_home(next)
            }
            Message::SearchInputChanged(val) => {
                self.search_query = val;
                Task::none()
            }
            Message::ClearSearch => {
                self.search_query.clear();
                Task::none()
            }
            Message::SubmitSearch => {
                let query = self.search_query.trim().to_string();
                if query.is_empty() {
                    return Task::none();
                }
                let Some(api) = self.api.clone() else {
                    return Task::none();
                };
                self.show_tab(Screen::Search);
                self.loading = true;
                self.error = None;
                Task::perform(
                    async move { api.search(query).await.map_err(|e| e.to_string()) },
                    Message::SearchLoaded,
                )
            }
            Message::HomeLoaded(res, mood) => {
                self.loading = false;
                match res {
                    Ok(feed) => {
                        let urls = Self::collect_section_urls(&feed.sections);
                        if mood.is_none() && !feed.moods.is_empty() {
                            self.home_moods = feed.moods.clone();
                        }
                        self.home_feed = Some(feed);
                        self.request_images(urls)
                    }
                    Err(err) => {
                        self.error = Some(err);
                        Task::none()
                    }
                }
            }
            Message::SearchLoaded(res) => {
                self.loading = false;
                match res {
                    Ok(results) => {
                        let mut urls = Vec::new();
                        for t in results.tracks.iter().take(12) {
                            if let Some(u) = &t.artwork_url {
                                urls.push(u.clone());
                            }
                        }
                        for a in results.albums.iter().take(10) {
                            if let Some(u) = &a.artwork_url {
                                urls.push(u.clone());
                            }
                        }
                        for p in results.playlists.iter().take(10) {
                            if let Some(u) = &p.artwork_url {
                                urls.push(u.clone());
                            }
                        }
                        for a in results.artists.iter().take(10) {
                            if let Some(u) = &a.artwork_url {
                                urls.push(u.clone());
                            }
                        }
                        self.search_results = Some(results);
                        self.request_images(urls)
                    }
                    Err(err) => {
                        self.error = Some(err);
                        Task::none()
                    }
                }
            }
            Message::OpenAlbum(album) => {
                let Some(api) = self.api.clone() else {
                    return Task::none();
                };
                self.loading = true;
                self.error = None;
                let id = album.id;
                Task::perform(
                    async move { api.album(id).await.map_err(|e| e.to_string()) },
                    Message::AlbumLoaded,
                )
            }
            Message::OpenPlaylist(playlist) => {
                let Some(api) = self.api.clone() else {
                    return Task::none();
                };
                self.loading = true;
                self.error = None;
                let id = playlist.id;
                Task::perform(
                    async move { api.playlist(id).await.map_err(|e| e.to_string()) },
                    Message::PlaylistLoaded,
                )
            }
            Message::OpenArtist(artist) => {
                let Some(api) = self.api.clone() else {
                    return Task::none();
                };
                self.loading = true;
                self.error = None;
                let id = artist.id;
                Task::perform(
                    async move { api.artist(id).await.map_err(|e| e.to_string()) },
                    Message::ArtistLoaded,
                )
            }
            Message::AlbumLoaded(res) => {
                self.loading = false;
                match res {
                    Ok(detail) => {
                        let mut urls = Vec::new();
                        if let Some(u) = &detail.album.artwork_url {
                            urls.push(u.clone());
                        }
                        for t in detail.tracks.iter().take(20) {
                            if let Some(u) = &t.artwork_url {
                                urls.push(u.clone());
                            }
                        }
                        self.back_stack.push(Screen::Album(detail));
                        self.request_images(urls)
                    }
                    Err(err) => {
                        self.error = Some(err);
                        Task::none()
                    }
                }
            }
            Message::PlaylistLoaded(res) => {
                self.loading = false;
                match res {
                    Ok(detail) => {
                        let mut urls = Vec::new();
                        if let Some(u) = &detail.playlist.artwork_url {
                            urls.push(u.clone());
                        }
                        for t in detail.tracks.iter().take(20) {
                            if let Some(u) = &t.artwork_url {
                                urls.push(u.clone());
                            }
                        }
                        self.back_stack.push(Screen::Playlist(detail));
                        self.request_images(urls)
                    }
                    Err(err) => {
                        self.error = Some(err);
                        Task::none()
                    }
                }
            }
            Message::ArtistLoaded(res) => {
                self.loading = false;
                match res {
                    Ok(detail) => {
                        let mut urls = Self::collect_section_urls(&detail.sections);
                        if let Some(u) = &detail.artist.artwork_url {
                            urls.push(u.clone());
                        }
                        for t in detail.top_tracks.iter().take(12) {
                            if let Some(u) = &t.artwork_url {
                                urls.push(u.clone());
                            }
                        }
                        self.back_stack.push(Screen::Artist(detail));
                        self.request_images(urls)
                    }
                    Err(err) => {
                        self.error = Some(err);
                        Task::none()
                    }
                }
            }
            Message::PlayTrack(track, queue) => self.start_track(track, queue),
            Message::AudioReady(token, res) => {
                if token != self.play_token {
                    return Task::none();
                }
                let result = res.and_then(|(bytes, duration_hint)| {
                    self.audio
                        .play_bytes(bytes, duration_hint.unwrap_or(self.duration_ms))
                });
                match result {
                    Ok(duration_ms) => {
                        self.playback_load = PlaybackLoad::Ready;
                        self.duration_ms = duration_ms;
                        self.position_ms = 0;
                        self.is_playing = true;
                    }
                    Err(err) => {
                        self.playback_load = PlaybackLoad::Idle;
                        self.is_playing = false;
                        self.error = Some(err);
                    }
                }
                Task::none()
            }
            Message::TogglePlay => self.toggle_playback(),
            Message::PlayPrev => {
                if self.current_index > 0 {
                    if let Some(track) = self.queue.get(self.current_index - 1).cloned() {
                        let q = self.queue.clone();
                        return self.start_track(track, q);
                    }
                }
                Task::none()
            }
            Message::PlayNext => {
                if let Some(track) = self.queue.get(self.current_index + 1).cloned() {
                    let q = self.queue.clone();
                    return self.start_track(track, q);
                }
                Task::none()
            }
            Message::SeekChanged(fraction) => {
                if self.duration_ms > 0 {
                    let target = (fraction.clamp(0.0, 1.0) * self.duration_ms as f32) as u64;
                    self.position_ms = target;
                    self.audio.seek_to(target);
                }
                Task::none()
            }
            Message::VolumeChanged(vol) => {
                self.volume = vol.clamp(0.0, 1.0);
                self.audio.set_volume(self.volume);
                Task::none()
            }
            Message::ToggleMute => {
                self.volume = if self.volume <= 0.01 { 0.85 } else { 0.0 };
                self.audio.set_volume(self.volume);
                Task::none()
            }
            Message::ToggleSidebar => {
                let width = if self.sidebar_width.value() > 0.0 {
                    0.0
                } else {
                    SIDEBAR_WIDTH
                };
                self.navigation_time = Instant::now();
                if self.reduced_motion {
                    self.sidebar_width = Animation::new(width);
                } else {
                    let current_width = self
                        .sidebar_width
                        .interpolate_with(|width| width, self.navigation_time);
                    self.sidebar_width = Animation::new(current_width)
                        .duration(Duration::from_millis(240))
                        .easing(Easing::EaseOutCubic)
                        .go(width, self.navigation_time);
                }
                Task::none()
            }
            Message::ToggleReducedMotion => {
                self.reduced_motion = !self.reduced_motion;
                if self.reduced_motion {
                    self.accent = self.target_accent;
                    self.secondary = self.target_secondary;
                    self.sidebar_width = Animation::new(self.sidebar_width.value());
                    self.tab_offset = Animation::new(0.0);
                }
                Task::none()
            }
            Message::ToggleStayInBackground => {
                self.stay_in_background = !self.stay_in_background;
                Task::none()
            }
            Message::WindowCloseRequested(id) => {
                self.main_window_id = Some(id);
                if self.stay_in_background && self.tray.is_some() {
                    self.window_hidden = true;
                    window::set_mode(id, window::Mode::Hidden)
                } else {
                    iced::exit()
                }
            }
            Message::PollTray => {
                let mut actions = self
                    .tray
                    .as_ref()
                    .map(|t| t.poll_actions())
                    .unwrap_or_default();
                if single_instance::take_wake_signal() {
                    actions.push(tray::TrayAction::Show);
                }
                let mut tasks = Vec::new();
                for action in actions {
                    match action {
                        tray::TrayAction::Show => {
                            self.window_hidden = false;
                            if let Some(id) = self.main_window_id {
                                tasks.push(Task::batch([
                                    window::set_mode(id, window::Mode::Windowed),
                                    window::minimize(id, false),
                                    window::gain_focus(id),
                                ]));
                            } else {
                                tasks.push(window::latest().map(Message::RestoreWindow));
                            }
                        }
                        tray::TrayAction::TogglePlay => tasks.push(self.toggle_playback()),
                        tray::TrayAction::Next => {
                            if let Some(track) = self.queue.get(self.current_index + 1).cloned() {
                                let q = self.queue.clone();
                                tasks.push(self.start_track(track, q));
                            }
                        }
                        tray::TrayAction::Quit => {
                            return iced::exit();
                        }
                    }
                }
                Task::batch(tasks)
            }
            Message::RestoreWindow(Some(id)) => {
                self.main_window_id = Some(id);
                self.window_hidden = false;
                Task::batch([
                    window::set_mode(id, window::Mode::Windowed),
                    window::minimize(id, false),
                    window::gain_focus(id),
                ])
            }
            Message::RestoreWindow(None) => Task::none(),
            Message::AnimTick => {
                if !self.reduced_motion {
                    self.accent = lerp_color(self.accent, self.target_accent, 0.08);
                    self.secondary = lerp_color(self.secondary, self.target_secondary, 0.08);
                    if self.is_playing {
                        self.anim_phase = (self.anim_phase + 0.018) % std::f32::consts::TAU;
                    }
                }
                Task::none()
            }
            Message::NavigationTick(now) => {
                self.navigation_time = self.navigation_time.max(now);
                Task::none()
            }
            Message::Tick => {
                let snap = self.audio.snapshot();
                self.is_playing = snap.is_playing;
                self.position_ms = snap.position_ms;
                if snap.duration_ms > 0 {
                    self.duration_ms = snap.duration_ms;
                }
                if snap.finished {
                    self.playback_load = PlaybackLoad::Idle;
                    if let Some(next_track) = self.queue.get(self.current_index + 1).cloned() {
                        let q = self.queue.clone();
                        return self.start_track(next_track, q);
                    }
                }
                Task::none()
            }
            Message::ImageLoaded(url, res) => {
                self.inflight_images.remove(&url);
                if let Ok(bytes) = res {
                    if self.current_track.as_ref().and_then(|t| t.artwork_url.as_deref()) == Some(url.as_str()) {
                        if let Some((a, s)) = extract_palette_from_bytes(&bytes) {
                            self.target_accent = a;
                            self.target_secondary = s;
                            if self.reduced_motion {
                                self.accent = a;
                                self.secondary = s;
                            }
                        }
                    }
                    if self.images.len() > 140 {
                        self.images.clear();
                    }
                    self.images.insert(url, image::Handle::from_bytes(bytes));
                }
                Task::none()
            }
            Message::DismissError => {
                self.error = None;
                Task::none()
            }
        }
    }

    fn view(&self) -> Element<'_, Message> {
        let atmosphere = canvas(AtmosphereCanvas {
            accent: self.accent,
            secondary: self.secondary,
            phase: self.anim_phase,
        })
        .width(Length::Fill)
        .height(Length::Fill);

        let search_bar = self.view_search_bar();
        let tab_offset = match self.current_screen() {
            Screen::Home | Screen::Search => {
                self.tab_offset.interpolate_with(|x| x, self.navigation_time)
            }
            _ => 0.0,
        };
        let main_panel = container(
            stack![
                Space::new().width(Length::Fill).height(Length::Fill),
                pin(self.view_main_content()).x(tab_offset),
            ]
            .clip(true),
        )
        .width(Length::Fill)
        .height(Length::Fill)
        .style(glass_panel(self.accent, 26.0));

        let mut right_col = column![search_bar, main_panel].spacing(14);
        if let Some(err) = &self.error {
            right_col = right_col.push(self.view_error_banner(err));
        }
        right_col = right_col.push(self.view_now_playing_dock());

        let sidebar_width = self
            .sidebar_width
            .interpolate_with(|width| width, self.navigation_time);
        let mut sidebar = stack![Space::new().width(sidebar_width).height(Length::Fill)]
            .width(sidebar_width)
            .height(Length::Fill)
            .clip(true);
        if sidebar_width > 0.0 {
            let sidebar_ready = !self.sidebar_width.is_animating(self.navigation_time);
            sidebar = sidebar
                .push(pin(self.view_sidebar(sidebar_ready)).x(sidebar_width - SIDEBAR_WIDTH));
        }

        let layout = container(
            row![
                sidebar,
                Space::new().width(SIDEBAR_GAP * sidebar_width / SIDEBAR_WIDTH),
                right_col.width(Length::Fill).height(Length::Fill),
            ]
            .width(Length::Fill)
            .height(Length::Fill),
        )
        .padding(18)
        .width(Length::Fill)
        .height(Length::Fill);

        stack![atmosphere, layout].into()
    }

    fn view_sidebar(&self, interactive: bool) -> Element<'_, Message> {
        let is_search = matches!(self.current_screen(), Screen::Search);
        let brand = row![
            container(icons::orbiters_mark(24.0, self.accent))
                .padding(8)
                .style(glass_panel(self.accent, 14.0)),
            text("Orbiters").size(20).color(TEXT_PRIMARY),
        ]
        .spacing(12)
        .align_y(Alignment::Center);

        let home_btn = button(
            row![
                icons::home(18.0, if !is_search { self.accent } else { TEXT_SECONDARY }),
                text("Home").size(14),
            ]
            .spacing(12)
            .align_y(Alignment::Center),
        )
        .width(Length::Fill)
        .padding(Padding::from([11, 14]))
        .style(glass_card(!is_search, self.accent, 14.0))
        .on_press_maybe(interactive.then_some(Message::GoHome));

        let search_btn = button(
            row![
                icons::search(18.0, if is_search { self.accent } else { TEXT_SECONDARY }),
                text("Search").size(14),
            ]
            .spacing(12)
            .align_y(Alignment::Center),
        )
        .width(Length::Fill)
        .padding(Padding::from([11, 14]))
        .style(glass_card(is_search, self.accent, 14.0))
        .on_press_maybe(interactive.then_some(Message::GoSearch));

        let bottom_block: Element<'_, Message> = if let Some(track) = &self.current_track {
            let mut card = column![].spacing(8);
            if let Some(handle) = track.artwork_url.as_ref().and_then(|u| self.images.get(u)) {
                card = card.push(
                    image(handle.clone())
                        .width(Length::Fill)
                        .height(164)
                        .content_fit(iced::ContentFit::Cover),
                );
            }
            card = card
                .push(text(&track.title).size(13).color(TEXT_PRIMARY))
                .push(text(&track.artists).size(small_text_size(11)).color(TEXT_SECONDARY));
            container(card)
                .padding(12)
                .width(Length::Fill)
                .style(glass_panel(self.accent, 18.0))
                .into()
        } else {
            column![
                text("DESIGNED TO FEEL QUIET").size(small_text_size(10)).color(TEXT_SECONDARY),
                text("Your music, in its own space.").size(small_text_size(12)).color(TEXT_SECONDARY),
            ]
            .spacing(4)
            .into()
        };

        let motion_label = if self.reduced_motion {
            "Reduced motion"
        } else {
            "Animations: On"
        };
        let motion_btn = button(
            row![
                icons::motion(
                    16.0,
                    if self.reduced_motion {
                        TEXT_SECONDARY
                    } else {
                        self.accent
                    },
                ),
                text(motion_label).size(small_text_size(12)),
            ]
            .spacing(10)
            .align_y(Alignment::Center),
        )
        .width(Length::Fill)
        .padding(Padding::from([9, 12]))
        .style(glass_card(!self.reduced_motion, self.accent, 14.0))
        .on_press_maybe(interactive.then_some(Message::ToggleReducedMotion));

        let bg_label = if self.stay_in_background {
            "Stay in tray: On"
        } else {
            "Stay in tray: Off"
        };
        let bg_btn = button(
            row![
                icons::tray(
                    16.0,
                    if self.stay_in_background {
                        self.accent
                    } else {
                        TEXT_SECONDARY
                    },
                ),
                text(bg_label).size(small_text_size(12)),
            ]
            .spacing(10)
            .align_y(Alignment::Center),
        )
        .width(Length::Fill)
        .padding(Padding::from([9, 12]))
        .style(glass_card(self.stay_in_background, self.accent, 14.0))
        .on_press_maybe(interactive.then_some(Message::ToggleStayInBackground));

        let content = column![
            brand,
            Space::new().height(20),
            home_btn,
            search_btn,
            Space::new().height(Length::Fill),
            bottom_block,
            bg_btn,
            motion_btn,
        ]
        .spacing(10)
        .padding(18)
        .height(Length::Fill);

        container(content)
            .width(SIDEBAR_WIDTH)
            .height(Length::Fill)
            .style(glass_panel(self.accent, 26.0))
            .into()
    }

    fn view_search_bar(&self) -> Element<'_, Message> {
        let input = text_input("Search songs, artists, albums, or playlists…", &self.search_query)
            .on_input(Message::SearchInputChanged)
            .on_submit(Message::SubmitSearch)
            .padding(Padding::from([10, 12]))
            .size(14)
            .style(search_input_style(self.accent))
            .width(Length::Fill);

        let mut bar_row = row![
            icons::search(18.0, TEXT_SECONDARY),
            input,
        ]
        .spacing(10)
        .align_y(Alignment::Center);
        if !self.search_query.is_empty() {
            bar_row = bar_row.push(
                button(icons::close(16.0, TEXT_SECONDARY))
                    .padding(Padding::from([6, 8]))
                    .style(glass_card(false, self.accent, 999.0))
                    .on_press(Message::ClearSearch),
            );
        }
        bar_row = bar_row.push(
            button(text("Search").size(13))
                .padding(Padding::from([8, 16]))
                .style(accent_pill_button(self.accent))
                .on_press(Message::SubmitSearch),
        );
        let sidebar_label = if self.sidebar_width.value() > 0.0 {
            "Hide sidebar"
        } else {
            "Show sidebar"
        };
        bar_row = bar_row.push(
            button(text(sidebar_label).size(13))
                .padding(Padding::from([8, 12]))
                .style(glass_card(false, self.accent, 999.0))
                .on_press(Message::ToggleSidebar),
        );

        container(bar_row)
            .padding(Padding::from([6, 12]))
            .width(Length::Fill)
            .style(glass_panel(self.accent, 999.0))
            .into()
    }

    fn view_main_content(&self) -> Element<'_, Message> {
        match self.current_screen() {
            Screen::Home => self.view_home(),
            Screen::Search => self.view_search(),
            Screen::Album(detail) => self.view_album_detail(detail),
            Screen::Playlist(detail) => self.view_playlist_detail(detail),
            Screen::Artist(detail) => self.view_artist_detail(detail),
        }
    }

    fn view_home(&self) -> Element<'_, Message> {
        let title_label = self
            .selected_mood
            .as_ref()
            .map(|m| m.label.as_str())
            .unwrap_or("Discover");

        let mut col = column![
            row![
                column![
                    text(title_label).size(28).color(TEXT_PRIMARY),
                    text("YouTube Music, heard through glass.").size(13).color(TEXT_SECONDARY),
                ]
                .spacing(4),
                Space::new().width(Length::Fill),
                if self.loading {
                    text("Loading…").size(small_text_size(12)).color(self.accent)
                } else {
                    text("").size(small_text_size(12))
                }
            ]
            .align_y(Alignment::Center),
        ]
        .spacing(18);

        if !self.home_moods.is_empty() {
            let mut mood_row = row![].spacing(8);
            for mood in &self.home_moods {
                let selected = self.selected_mood.as_ref().map(|m| &m.id) == Some(&mood.id);
                mood_row = mood_row.push(
                    button(text(&mood.label).size(small_text_size(12)))
                        .padding(Padding::from([7, 14]))
                        .style(glass_card(selected, self.accent, 999.0))
                        .on_press(Message::SelectMood(mood.clone())),
                );
            }
            col = col.push(scrollable(mood_row).direction(scrollable::Direction::Horizontal(
                scrollable::Scrollbar::new().width(4).scroller_width(4),
            )));
        }

        if let Some(feed) = &self.home_feed {
            for section in &feed.sections {
                col = col.push(self.view_section(section));
            }
        } else if self.loading {
            col = col.push(
                container(text("Loading YouTube Music…").size(14).color(TEXT_SECONDARY))
                    .padding(40)
                    .center_x(Length::Fill),
            );
        } else {
            col = col.push(
                container(
                    button(text("Retry").size(13))
                        .padding(Padding::from([8, 18]))
                        .style(accent_pill_button(self.accent))
                        .on_press(Message::GoHome),
                )
                .padding(40)
                .center_x(Length::Fill),
            );
        }

        scrollable(col.padding(24)).width(Length::Fill).height(Length::Fill).into()
    }

    fn view_search(&self) -> Element<'_, Message> {
        let mut col = column![].spacing(18);

        if self.loading && self.search_results.is_none() {
            col = col.push(
                container(text("Searching…").size(14).color(self.accent))
                    .padding(40)
                    .center_x(Length::Fill),
            );
        } else if let Some(results) = &self.search_results {
            col = col.push(
                text(format!("Results for “{}”", results.query))
                    .size(26)
                    .color(TEXT_PRIMARY),
            );
            if results.is_empty() {
                col = col.push(text("No results found.").size(14).color(TEXT_SECONDARY));
            } else {
                if !results.tracks.is_empty() {
                    col = col.push(text("Songs").size(18).color(TEXT_PRIMARY));
                    let mut track_col = column![].spacing(8);
                    for (idx, track) in results.tracks.iter().enumerate() {
                        track_col = track_col.push(self.view_track_row(idx + 1, track, &results.tracks));
                    }
                    col = col.push(track_col);
                }
                if !results.albums.is_empty() {
                    let items: Vec<CatalogItem> = results
                        .albums
                        .iter()
                        .cloned()
                        .map(|item| CatalogItem::Album { item })
                        .collect();
                    col = col.push(self.view_card_shelf("Albums", items));
                }
                if !results.playlists.is_empty() {
                    let items: Vec<CatalogItem> = results
                        .playlists
                        .iter()
                        .cloned()
                        .map(|item| CatalogItem::Playlist { item })
                        .collect();
                    col = col.push(self.view_card_shelf("Playlists", items));
                }
                if !results.artists.is_empty() {
                    let items: Vec<CatalogItem> = results
                        .artists
                        .iter()
                        .cloned()
                        .map(|item| CatalogItem::Artist { item })
                        .collect();
                    col = col.push(self.view_card_shelf("Artists", items));
                }
            }
        } else {
            col = col.push(
                container(
                    text("Type a song, artist, album, or playlist above and press Enter.")
                        .size(14)
                        .color(TEXT_SECONDARY),
                )
                .padding(40)
                .center_x(Length::Fill),
            );
        }

        scrollable(col.padding(24)).width(Length::Fill).height(Length::Fill).into()
    }

    fn view_album_detail<'a>(&'a self, detail: &'a AlbumDetail) -> Element<'a, Message> {
        let subtitle = [
            Some(detail.album.artists.as_str()).filter(|s| !s.is_empty()),
            detail.album.year.as_deref(),
            detail.track_count_text.as_deref(),
        ]
        .into_iter()
        .flatten()
        .collect::<Vec<_>>()
        .join(" • ");

        let play_first = detail
            .tracks
            .first()
            .cloned()
            .map(|t| Message::PlayTrack(t, detail.tracks.clone()));

        let mut col = column![self.view_detail_hero(
            &detail.album.title,
            subtitle,
            detail.description.as_deref(),
            detail.album.artwork_url.as_deref(),
            play_first,
        )]
        .spacing(12);

        for (idx, track) in detail.tracks.iter().enumerate() {
            col = col.push(self.view_track_row(idx + 1, track, &detail.tracks));
        }

        scrollable(col.padding(24)).width(Length::Fill).height(Length::Fill).into()
    }

    fn view_playlist_detail<'a>(&'a self, detail: &'a PlaylistDetail) -> Element<'a, Message> {
        let subtitle = [
            detail.playlist.author.as_deref().filter(|s| !s.is_empty()),
            detail.track_count_text.as_deref(),
        ]
        .into_iter()
        .flatten()
        .collect::<Vec<_>>()
        .join(" • ");

        let play_first = detail
            .tracks
            .first()
            .cloned()
            .map(|t| Message::PlayTrack(t, detail.tracks.clone()));

        let mut col = column![self.view_detail_hero(
            &detail.playlist.title,
            subtitle,
            detail.description.as_deref(),
            detail.playlist.artwork_url.as_deref(),
            play_first,
        )]
        .spacing(12);

        for (idx, track) in detail.tracks.iter().enumerate() {
            col = col.push(self.view_track_row(idx + 1, track, &detail.tracks));
        }

        scrollable(col.padding(24)).width(Length::Fill).height(Length::Fill).into()
    }

    fn view_artist_detail<'a>(&'a self, detail: &'a ArtistDetail) -> Element<'a, Message> {
        let play_first = detail
            .top_tracks
            .first()
            .cloned()
            .map(|t| Message::PlayTrack(t, detail.top_tracks.clone()));

        let mut col = column![self.view_detail_hero(
            &detail.artist.name,
            detail.artist.subtitle.clone().unwrap_or_default(),
            detail.description.as_deref(),
            detail.artist.artwork_url.as_deref(),
            play_first,
        )]
        .spacing(16);

        if !detail.top_tracks.is_empty() {
            col = col.push(text("Top songs").size(18).color(TEXT_PRIMARY));
            let mut track_col = column![].spacing(8);
            for (idx, track) in detail.top_tracks.iter().enumerate() {
                track_col = track_col.push(self.view_track_row(idx + 1, track, &detail.top_tracks));
            }
            col = col.push(track_col);
        }

        for section in &detail.sections {
            col = col.push(self.view_section(section));
        }

        scrollable(col.padding(24)).width(Length::Fill).height(Length::Fill).into()
    }

    fn view_detail_hero<'a>(
        &'a self,
        title: &'a str,
        subtitle: String,
        description: Option<&'a str>,
        artwork_url: Option<&'a str>,
        play_msg: Option<Message>,
    ) -> Element<'a, Message> {
        let back_btn = button(
            row![icons::back(16.0, TEXT_PRIMARY), text("Back").size(small_text_size(12))]
                .spacing(6)
                .align_y(Alignment::Center),
        )
        .padding(Padding::from([6, 14]))
        .style(glass_card(false, self.accent, 999.0))
        .on_press(Message::GoBack);

        let art = self.view_artwork_box(artwork_url, 128.0);
        let mut info = column![text(title).size(26).color(TEXT_PRIMARY)].spacing(6);
        if !subtitle.is_empty() {
            info = info.push(text(subtitle).size(13).color(TEXT_SECONDARY));
        }
        if let Some(desc) = description.filter(|d| !d.is_empty()) {
            let trimmed: String = desc.chars().take(160).collect();
            info = info.push(text(trimmed).size(small_text_size(12)).color(TEXT_SECONDARY));
        }
        if let Some(msg) = play_msg {
            info = info.push(Space::new().height(4)).push(
                button(
                    row![icons::play(16.0, OBSIDIAN), text("Play").size(13)]
                        .spacing(6)
                        .align_y(Alignment::Center),
                )
                .padding(Padding::from([9, 18]))
                .style(accent_pill_button(self.accent))
                .on_press(msg),
            );
        }

        column![
            back_btn,
            row![art, info.width(Length::Fill)].spacing(20).align_y(Alignment::Center),
        ]
        .spacing(16)
        .into()
    }

    fn view_section<'a>(&'a self, section: &'a CatalogSection) -> Element<'a, Message> {
        let tracks: Vec<Track> = section
            .items
            .iter()
            .filter_map(|item| match item {
                CatalogItem::Track { item } => Some(item.clone()),
                _ => None,
            })
            .collect();

        if tracks.len() == section.items.len() && !tracks.is_empty() {
            let mut col = column![text(&section.title).size(18).color(TEXT_PRIMARY)].spacing(10);
            for (idx, item) in section.items.iter().take(8).enumerate() {
                if let CatalogItem::Track { item: track } = item {
                    col = col.push(self.view_track_row(idx + 1, track, &tracks));
                }
            }
            col.into()
        } else {
            self.view_card_shelf(&section.title, section.items.clone())
        }
    }

    fn view_card_shelf<'a>(&'a self, title: &'a str, items: Vec<CatalogItem>) -> Element<'a, Message> {
        let mut shelf = row![].spacing(14);
        for item in items.into_iter().take(12) {
            let badge = item.badge();
            let item_title = item.title().to_string();
            let item_subtitle = item.subtitle();
            let artwork = self.view_artwork_box(item.artwork_url(), 138.0);
            let msg = match item {
                CatalogItem::Track { item: t } => Message::PlayTrack(t.clone(), vec![t]),
                CatalogItem::Album { item: a } => Message::OpenAlbum(a),
                CatalogItem::Playlist { item: p } => Message::OpenPlaylist(p),
                CatalogItem::Artist { item: a } => Message::OpenArtist(a),
            };
            let card_content = column![
                artwork,
                text(badge).size(9).color(self.accent),
                text(item_title).size(13).color(TEXT_PRIMARY),
                text(item_subtitle).size(small_text_size(11)).color(TEXT_SECONDARY),
            ]
            .spacing(5)
            .width(142);

            shelf = shelf.push(
                button(card_content)
                    .padding(10)
                    .style(glass_card(false, self.accent, 18.0))
                    .on_press(msg),
            );
        }

        column![
            text(title).size(18).color(TEXT_PRIMARY),
            scrollable(shelf).direction(scrollable::Direction::Horizontal(
                scrollable::Scrollbar::new().width(4).scroller_width(4),
            )),
        ]
        .spacing(10)
        .into()
    }

    fn view_track_row<'a>(&'a self, index: usize, track: &'a Track, queue: &[Track]) -> Element<'a, Message> {
        let selected = self.current_track.as_ref().map(|t| &t.id) == Some(&track.id);
        let idx_widget: Element<'a, Message> = if selected && self.is_playing {
            icons::eq(16.0, self.accent)
        } else {
            text(index.to_string())
                .size(small_text_size(12))
                .color(if selected { self.accent } else { TEXT_SECONDARY })
                .into()
        };

        let subtitle = match &track.album {
            Some(alb) if !alb.is_empty() && !track.artists.is_empty() => format!("{} • {}", track.artists, alb),
            _ if !track.artists.is_empty() => track.artists.clone(),
            _ => String::from("Unknown artist"),
        };

        let duration_text = track
            .duration_ms
            .filter(|&ms| ms > 0)
            .map(format_duration)
            .unwrap_or_default();

        let content = row![
            container(idx_widget)
                .width(24)
                .center_x(24),
            self.view_artwork_box(track.artwork_url.as_deref(), 42.0),
            column![
                text(&track.title)
                    .size(14)
                    .color(if selected { self.accent } else { TEXT_PRIMARY }),
                text(subtitle).size(small_text_size(12)).color(TEXT_SECONDARY),
            ]
            .spacing(2)
            .width(Length::Fill),
            text(duration_text).size(small_text_size(12)).color(TEXT_SECONDARY),
        ]
        .spacing(12)
        .align_y(Alignment::Center);

        button(content)
            .width(Length::Fill)
            .padding(Padding::from([9, 14]))
            .style(glass_card(selected, self.accent, 14.0))
            .on_press(Message::PlayTrack(track.clone(), queue.to_vec()))
            .into()
    }

    fn view_now_playing_dock(&self) -> Element<'_, Message> {
        let (title, artist, art_url) = match &self.current_track {
            Some(t) => (t.title.as_str(), t.artists.as_str(), t.artwork_url.as_deref()),
            None => ("Nothing playing", "Pick a song to start", None),
        };

        let left = row![
            self.view_artwork_box(art_url, 52.0),
            column![
                text(title).size(14).color(TEXT_PRIMARY),
                text(artist).size(small_text_size(12)).color(TEXT_SECONDARY),
            ]
            .spacing(2)
            .width(190),
        ]
        .spacing(12)
        .align_y(Alignment::Center);

        let play_widget: Element<'_, Message> = if matches!(self.playback_load, PlaybackLoad::Loading { .. }) {
            text("…").size(16).color(OBSIDIAN).into()
        } else if self.is_playing {
            icons::pause(20.0, OBSIDIAN)
        } else {
            icons::play(20.0, OBSIDIAN)
        };

        let controls = row![
            button(icons::prev(18.0, TEXT_PRIMARY))
                .padding(9)
                .style(glass_card(false, self.accent, 999.0))
                .on_press(Message::PlayPrev),
            button(play_widget)
                .padding(11)
                .style(accent_pill_button(self.accent))
                .on_press(Message::TogglePlay),
            button(icons::next(18.0, TEXT_PRIMARY))
                .padding(9)
                .style(glass_card(false, self.accent, 999.0))
                .on_press(Message::PlayNext),
        ]
        .spacing(12)
        .align_y(Alignment::Center);

        let progress = if self.duration_ms > 0 {
            (self.position_ms as f32 / self.duration_ms as f32).clamp(0.0, 1.0)
        } else {
            0.0
        };

        let seek_row = row![
            text(format_duration(self.position_ms)).size(small_text_size(11)).color(TEXT_SECONDARY),
            slider(0.0..=1.0, progress, Message::SeekChanged)
                .step(0.005_f32)
                .style(glass_slider_style(self.accent))
                .width(Length::Fill),
            text(format_duration(self.duration_ms)).size(small_text_size(11)).color(TEXT_SECONDARY),
        ]
        .spacing(10)
        .align_y(Alignment::Center)
        .width(Length::Fill);

        let center = column![controls, seek_row]
            .spacing(6)
            .align_x(Alignment::Center)
            .width(Length::Fill);

        let vol_widget = if self.volume <= 0.01 {
            icons::volume_off(18.0, TEXT_SECONDARY)
        } else {
            icons::volume_up(18.0, TEXT_SECONDARY)
        };
        let right = row![
            button(vol_widget)
                .padding(7)
                .style(glass_card(false, self.accent, 999.0))
                .on_press(Message::ToggleMute),
            slider(0.0..=1.0, self.volume, Message::VolumeChanged)
                .step(0.02_f32)
                .style(glass_slider_style(self.accent))
                .width(105),
        ]
        .spacing(8)
        .align_y(Alignment::Center);

        container(
            row![left, center, right]
                .spacing(20)
                .align_y(Alignment::Center),
        )
        .padding(Padding::from([12, 20]))
        .width(Length::Fill)
        .style(glass_panel(self.accent, 28.0))
        .into()
    }

    fn view_error_banner<'a>(&'a self, err: &'a str) -> Element<'a, Message> {
        container(
            row![
                text(err)
                    .size(if cfg!(windows) { 15 } else { 13 })
                    .color(Color::from_rgb(1.0, 0.85, 0.88))
                    .width(Length::Fill),
                button(icons::close(15.0, Color::from_rgb(1.0, 0.85, 0.88)))
                    .padding(6)
                    .style(glass_card(false, self.accent, 999.0))
                    .on_press(Message::DismissError),
            ]
            .spacing(12)
            .align_y(Alignment::Center),
        )
        .padding(Padding::from([10, 16]))
        .width(Length::Fill)
        .style(|_| container::Style {
            background: Some(iced::Background::Color(Color::from_rgba(0.36, 0.10, 0.15, 0.55))),
            border: Border {
                color: Color::from_rgba(1.0, 0.48, 0.58, 0.45),
                width: 1.0,
                radius: 14.0.into(),
            },
            ..Default::default()
        })
        .into()
    }

    fn view_artwork_box<'a>(&'a self, url: Option<&str>, size: f32) -> Element<'a, Message> {
        let inner: Element<'a, Message> = if let Some(handle) = url.and_then(|u| self.images.get(u)) {
            image(handle.clone())
                .width(size)
                .height(size)
                .content_fit(iced::ContentFit::Cover)
                .into()
        } else {
            container(icons::note(size * 0.40, with_alpha(self.accent, 0.75)))
                .width(size)
                .height(size)
                .center_x(size)
                .center_y(size)
                .into()
        };

        container(inner)
            .width(size)
            .height(size)
            .style(|_| container::Style {
                background: Some(iced::Background::Color(Color::from_rgba(1.0, 1.0, 1.0, 0.06))),
                border: Border {
                    color: Color::from_rgba(1.0, 1.0, 1.0, 0.16),
                    width: 1.0,
                    radius: 12.0.into(),
                },
                ..Default::default()
            })
            .into()
    }
}

fn format_duration(duration_ms: u64) -> String {
    let total_secs = duration_ms / 1000;
    let mins = total_secs / 60;
    let secs = total_secs % 60;
    format!("{mins}:{secs:02}")
}
