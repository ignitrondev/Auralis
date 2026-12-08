package com.ignitrondev.auralis.feature.camera

import androidx.camera.core.CameraSelector
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignitrondev.auralis.domain.auth.AuthRepository
import com.ignitrondev.auralis.domain.auth.AuthState
import com.ignitrondev.auralis.domain.model.LibraryCollection
import com.ignitrondev.auralis.domain.model.MusicAlbum
import com.ignitrondev.auralis.domain.model.MusicPlaylist
import com.ignitrondev.auralis.domain.model.MusicTrack
import com.ignitrondev.auralis.domain.player.PlayerController
import com.ignitrondev.auralis.domain.repository.CatalogException
import com.ignitrondev.auralis.domain.repository.CatalogRepository
import com.ignitrondev.auralis.domain.repository.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface OrbitSource {
    data object LikedSongs : OrbitSource
    data class Album(
        val id: String,
        val title: String,
        val artist: String,
        val artworkUri: String?,
    ) : OrbitSource
    data class Playlist(
        val id: String,
        val title: String,
        val author: String?,
        val artworkUri: String?,
    ) : OrbitSource
    data class CustomSongs(
        val tracks: List<OrbitCardSpec>,
    ) : OrbitSource
}

sealed interface OrbitLikedSongsState {
    data object Loading : OrbitLikedSongsState
    data object SignedOut : OrbitLikedSongsState
    data object Empty : OrbitLikedSongsState
    data object Error : OrbitLikedSongsState
    data class Ready(val cards: List<OrbitCardSpec>) : OrbitLikedSongsState
}

enum class OrbitBackgroundMode {
    Original,
    Adaptive,
    Artwork,
    Hybrid,
}

enum class OrbitCaptureStatus {
    Idle,
    Capturing,
    Saved,
    Failed,
}

data class OrbitAlbumPickerState(
    val savedAlbums: List<MusicAlbum> = emptyList(),
    val savedPlaylists: List<MusicPlaylist> = emptyList(),
    val loadingSaved: Boolean = false,
    val query: String = "",
    val searchResults: List<MusicAlbum> = emptyList(),
    val searchPlaylists: List<MusicPlaylist> = emptyList(),
    val suggestedSongs: List<OrbitCardSpec> = emptyList(),
    val searchSongs: List<OrbitCardSpec> = emptyList(),
    val selectedSongs: List<OrbitCardSpec> = emptyList(),
    val searching: Boolean = false,
)

data class OrbitCameraUiState(
    val source: OrbitSource = OrbitSource.LikedSongs,
    val likedSongs: OrbitLikedSongsState = OrbitLikedSongsState.Loading,
    val lensFacing: Int = CameraSelector.LENS_FACING_FRONT,
    val backgroundMode: OrbitBackgroundMode = OrbitBackgroundMode.Original,
    val playingArtworkUri: String? = null,
    val captureStatus: OrbitCaptureStatus = OrbitCaptureStatus.Idle,
    val albumPicker: OrbitAlbumPickerState = OrbitAlbumPickerState(),
) {
    val cards: List<OrbitCardSpec>
        get() = (likedSongs as? OrbitLikedSongsState.Ready)?.cards.orEmpty()

    val sourceLabel: String?
        get() = when (val current = source) {
            OrbitSource.LikedSongs -> null
            is OrbitSource.Album -> current.title
            is OrbitSource.Playlist -> current.title
            is OrbitSource.CustomSongs -> null
        }

    val featuredArtworkUri: String?
        get() = playingArtworkUri
            ?: (source as? OrbitSource.Album)?.artworkUri
            ?: (source as? OrbitSource.Playlist)?.artworkUri
            ?: cards.firstOrNull()?.artworkUri
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OrbitCameraViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val catalog: CatalogRepository,
    private val library: LibraryRepository,
    private val player: PlayerController,
) : ViewModel() {

    private val reloads = MutableStateFlow(0)
    private val selectedSource = MutableStateFlow<OrbitSource>(OrbitSource.LikedSongs)
    private val lensFacing = MutableStateFlow(CameraSelector.LENS_FACING_FRONT)
    private val backgroundMode = MutableStateFlow(OrbitBackgroundMode.Original)
    private val captureStatus = MutableStateFlow(OrbitCaptureStatus.Idle)
    private val albumPickerState = MutableStateFlow(OrbitAlbumPickerState())
    private var searchJob: Job? = null

    private val cardsState: StateFlow<OrbitLikedSongsState> =
        combine(auth.state, selectedSource, reloads) { account, source, _ -> account to source }
            .flatMapLatest { (account, source) ->
                when (source) {
                    is OrbitSource.CustomSongs -> flowOf(
                        if (source.tracks.isEmpty()) OrbitLikedSongsState.Empty else OrbitLikedSongsState.Ready(source.tracks),
                    )
                    is OrbitSource.Playlist -> flow {
                        emit(OrbitLikedSongsState.Loading)
                        emit(loadPlaylistCards(source))
                    }
                    is OrbitSource.Album -> flow {
                        emit(OrbitLikedSongsState.Loading)
                        emit(loadAlbumCards(source))
                    }
                    OrbitSource.LikedSongs -> when (account) {
                        AuthState.Restoring -> flowOf(OrbitLikedSongsState.Loading)
                        AuthState.SignedOut, AuthState.SessionExpired -> flowOf(OrbitLikedSongsState.SignedOut)
                        is AuthState.SignedIn -> flow {
                            emit(OrbitLikedSongsState.Loading)
                            emit(loadLikedSongs())
                        }
                    }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), OrbitLikedSongsState.Loading)

    private val controlState = combine(
        lensFacing,
        backgroundMode,
        captureStatus,
        player.state,
    ) { lens, mode, capture, playerState ->
        ControlSnapshot(
            lensFacing = lens,
            backgroundMode = mode,
            captureStatus = capture,
            playingArtworkUri = playerState.currentTrack?.artworkUri,
        )
    }

    val state: StateFlow<OrbitCameraUiState> =
        combine(selectedSource, cardsState, controlState, albumPickerState) { source, cards, controls, picker ->
            OrbitCameraUiState(
                source = source,
                likedSongs = cards,
                lensFacing = controls.lensFacing,
                backgroundMode = controls.backgroundMode,
                playingArtworkUri = controls.playingArtworkUri,
                captureStatus = controls.captureStatus,
                albumPicker = picker,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), OrbitCameraUiState())

    fun selectBackgroundMode(mode: OrbitBackgroundMode) {
        backgroundMode.value = mode
    }

    fun retry() = reloads.update { it + 1 }

    fun selectLikedSongs() {
        selectedSource.value = OrbitSource.LikedSongs
    }

    fun selectAlbum(album: MusicAlbum) {
        selectedSource.value = OrbitSource.Album(
            id = album.id,
            title = album.title,
            artist = album.artistNames,
            artworkUri = album.artworkUri,
        )
    }

    fun selectPlaylist(playlist: MusicPlaylist) {
        selectedSource.value = OrbitSource.Playlist(
            id = playlist.id,
            title = playlist.title,
            author = playlist.author,
            artworkUri = playlist.artworkUri,
        )
    }

    fun toggleCustomSong(track: OrbitCardSpec) {
        albumPickerState.update { current ->
            val exists = current.selectedSongs.any { it.trackId == track.trackId }
            val next = if (exists) {
                current.selectedSongs.filterNot { it.trackId == track.trackId }
            } else if (current.selectedSongs.size < MAX_ORBIT_CARDS) {
                current.selectedSongs + track
            } else {
                current.selectedSongs
            }
            current.copy(selectedSongs = next)
        }
    }

    fun clearCustomSongs() {
        albumPickerState.update { it.copy(selectedSongs = emptyList()) }
    }

    fun applyCustomSongs() {
        val chosen = albumPickerState.value.selectedSongs
        if (chosen.isNotEmpty()) {
            selectedSource.value = OrbitSource.CustomSongs(chosen)
        }
    }

    fun loadSavedAlbums() {
        viewModelScope.launch {
            albumPickerState.update { it.copy(loadingSaved = true) }
            val combined = LinkedHashMap<String, MusicAlbum>()
            val playlists = LinkedHashMap<String, MusicPlaylist>()
            val songs = LinkedHashMap<String, OrbitCardSpec>()

            val queueTracks = listOfNotNull(player.state.value.currentTrack) + player.state.value.queue
            for (track in queueTracks) {
                songs.putIfAbsent(track.id, track.toCardSpec())
            }

            if (auth.state.value is AuthState.SignedIn) {
                val likedTracks = try {
                    catalog.playlist(LibraryRepository.LIKED_MUSIC_PLAYLIST_ID).tracks
                } catch (_: Throwable) {
                    emptyList()
                }
                for (track in likedTracks.take(30)) {
                    songs.putIfAbsent(track.id, track.toCardSpec())
                }

                val savedPlaylists = try {
                    library.collection(LibraryCollection.PLAYLISTS).items.filterIsInstance<MusicPlaylist>()
                } catch (_: Throwable) {
                    emptyList()
                }
                for (playlist in savedPlaylists) {
                    playlists.putIfAbsent(playlist.id, playlist)
                }

                val saved = try {
                    library.collection(LibraryCollection.ALBUMS).items.filterIsInstance<MusicAlbum>()
                } catch (_: Throwable) {
                    emptyList()
                }
                for (album in saved) {
                    combined.putIfAbsent(album.id, album)
                }

                val historyTracks = try {
                    library.history().sections.flatMap { it.tracks }
                } catch (_: Throwable) {
                    emptyList()
                }
                for (track in historyTracks.take(30)) {
                    songs.putIfAbsent(track.id, track.toCardSpec())
                }
                for (album in albumsFromTracks(historyTracks)) {
                    combined.putIfAbsent(album.id, album)
                }
            }

            val queueAlbums = albumsFromTracks(queueTracks)
            for (album in queueAlbums) {
                combined.putIfAbsent(album.id, album)
            }

            if (combined.isEmpty() || songs.isEmpty() || playlists.isEmpty()) {
                val homeItems = try {
                    catalog.home().sections.flatMap { it.items }
                } catch (_: Throwable) {
                    emptyList()
                }
                val homeTracks = homeItems.filterIsInstance<MusicTrack>()
                for (track in homeTracks.take(30)) {
                    songs.putIfAbsent(track.id, track.toCardSpec())
                }
                if (playlists.isEmpty()) {
                    for (playlist in homeItems.filterIsInstance<MusicPlaylist>()) {
                        playlists.putIfAbsent(playlist.id, playlist)
                    }
                }
                if (combined.isEmpty()) {
                    val direct = homeItems.filterIsInstance<MusicAlbum>()
                    for (album in direct + albumsFromTracks(homeTracks)) {
                        combined.putIfAbsent(album.id, album)
                    }
                }
            }

            albumPickerState.update {
                it.copy(
                    savedAlbums = combined.values.toList(),
                    savedPlaylists = playlists.values.toList(),
                    suggestedSongs = songs.values.toList(),
                    loadingSaved = false,
                )
            }
        }
    }

    fun onAlbumSearchQueryChange(query: String) {
        albumPickerState.update { it.copy(query = query) }
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            albumPickerState.update {
                it.copy(searchResults = emptyList(), searchPlaylists = emptyList(), searchSongs = emptyList(), searching = false)
            }
            return
        }
        searchJob = viewModelScope.launch {
            albumPickerState.update { it.copy(searching = true) }
            delay(SEARCH_DEBOUNCE_MS)
            val result = try {
                val search = catalog.search(trimmed)
                val albums = LinkedHashMap<String, MusicAlbum>()
                (search.topResult as? MusicAlbum)?.let { albums.putIfAbsent(it.id, it) }
                for (album in search.albums) {
                    albums.putIfAbsent(album.id, album)
                }
                for (album in albumsFromTracks(search.tracks)) {
                    albums.putIfAbsent(album.id, album)
                }

                val playlists = LinkedHashMap<String, MusicPlaylist>()
                (search.topResult as? MusicPlaylist)?.let { playlists.putIfAbsent(it.id, it) }
                for (playlist in search.playlists) {
                    playlists.putIfAbsent(playlist.id, playlist)
                }

                val songs = LinkedHashMap<String, OrbitCardSpec>()
                (search.topResult as? MusicTrack)?.let { songs.putIfAbsent(it.id, it.toCardSpec()) }
                for (track in search.tracks) {
                    songs.putIfAbsent(track.id, track.toCardSpec())
                }
                Triple(albums.values.toList(), playlists.values.toList(), songs.values.toList())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                Triple(emptyList(), emptyList(), emptyList())
            }
            albumPickerState.update {
                it.copy(
                    searchResults = result.first,
                    searchPlaylists = result.second,
                    searchSongs = result.third,
                    searching = false,
                )
            }
        }
    }

    fun toggleLens() {
        lensFacing.update { current ->
            if (current == CameraSelector.LENS_FACING_FRONT) {
                CameraSelector.LENS_FACING_BACK
            } else {
                CameraSelector.LENS_FACING_FRONT
            }
        }
    }

    fun markCapturing() {
        captureStatus.value = OrbitCaptureStatus.Capturing
    }

    fun markCaptureResult(saved: Boolean) {
        captureStatus.value = if (saved) OrbitCaptureStatus.Saved else OrbitCaptureStatus.Failed
    }

    fun clearCaptureStatus() {
        if (captureStatus.value != OrbitCaptureStatus.Capturing) {
            captureStatus.value = OrbitCaptureStatus.Idle
        }
    }

    private suspend fun loadLikedSongs(): OrbitLikedSongsState = try {
        val playlist = catalog.playlist(LibraryRepository.LIKED_MUSIC_PLAYLIST_ID)
        val cards = playlist.tracks
            .distinctBy { it.id }
            .take(MAX_ORBIT_CARDS)
            .map { track ->
                OrbitCardSpec(
                    trackId = track.id,
                    title = track.title,
                    artist = track.artistNames,
                    artworkUri = track.artworkUri,
                )
            }
        if (cards.isEmpty()) OrbitLikedSongsState.Empty else OrbitLikedSongsState.Ready(cards)
    } catch (error: CatalogException) {
        if (error.reason == CatalogException.Reason.SignInRequired) {
            OrbitLikedSongsState.SignedOut
        } else {
            OrbitLikedSongsState.Error
        }
    } catch (_: Throwable) {
        OrbitLikedSongsState.Error
    }

    private suspend fun loadPlaylistCards(source: OrbitSource.Playlist): OrbitLikedSongsState = try {
        val detail = catalog.playlist(source.id)
        val fallbackArt = detail.playlist.artworkUri ?: source.artworkUri
        val cards = detail.tracks
            .distinctBy { it.id }
            .take(MAX_ORBIT_CARDS)
            .map { track ->
                OrbitCardSpec(
                    trackId = track.id,
                    title = track.title,
                    artist = track.artistNames.ifBlank { source.author.orEmpty() },
                    artworkUri = track.artworkUri ?: fallbackArt,
                )
            }
        if (cards.isEmpty()) OrbitLikedSongsState.Empty else OrbitLikedSongsState.Ready(cards)
    } catch (_: Throwable) {
        OrbitLikedSongsState.Error
    }

    private suspend fun loadAlbumCards(source: OrbitSource.Album): OrbitLikedSongsState = try {
        val detail = catalog.album(source.id)
        val fallbackArt = detail.album.artworkUri ?: source.artworkUri
        val cards = detail.tracks
            .distinctBy { it.id }
            .take(MAX_ORBIT_CARDS)
            .map { track ->
                OrbitCardSpec(
                    trackId = track.id,
                    title = track.title,
                    artist = track.artistNames.ifBlank { detail.album.artistNames },
                    artworkUri = track.artworkUri ?: fallbackArt,
                )
            }
        if (cards.isEmpty()) OrbitLikedSongsState.Empty else OrbitLikedSongsState.Ready(cards)
    } catch (_: Throwable) {
        try {
            val playlist = catalog.playlist(source.id)
            val fallbackArt = playlist.playlist.artworkUri ?: source.artworkUri
            val cards = playlist.tracks
                .distinctBy { it.id }
                .take(MAX_ORBIT_CARDS)
                .map { track ->
                    OrbitCardSpec(
                        trackId = track.id,
                        title = track.title,
                        artist = track.artistNames.ifBlank { source.artist },
                        artworkUri = track.artworkUri ?: fallbackArt,
                    )
                }
            if (cards.isEmpty()) OrbitLikedSongsState.Empty else OrbitLikedSongsState.Ready(cards)
        } catch (_: Throwable) {
            OrbitLikedSongsState.Error
        }
    }

    private fun MusicTrack.toCardSpec(): OrbitCardSpec = OrbitCardSpec(
        trackId = id,
        title = title,
        artist = artistNames,
        artworkUri = artworkUri,
    )

    private fun albumsFromTracks(tracks: List<MusicTrack>): List<MusicAlbum> =
        tracks.mapNotNull { track ->
            val ref = track.album ?: return@mapNotNull null
            val albumId = ref.id?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            MusicAlbum(
                id = albumId,
                sourceId = track.sourceId,
                title = ref.title,
                artists = track.artists,
                year = null,
                artworkUri = track.artworkUri,
            )
        }

    private data class ControlSnapshot(
        val lensFacing: Int,
        val backgroundMode: OrbitBackgroundMode,
        val captureStatus: OrbitCaptureStatus,
        val playingArtworkUri: String?,
    )

    private companion object {
        const val MAX_ORBIT_CARDS = OrbitStudioSettings.MAX_CARD_COUNT
        const val STOP_TIMEOUT_MS = 5_000L
        const val SEARCH_DEBOUNCE_MS = 320L
    }
}
