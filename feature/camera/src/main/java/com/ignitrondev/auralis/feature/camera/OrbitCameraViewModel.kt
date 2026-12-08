package com.ignitrondev.auralis.feature.camera

import androidx.camera.core.CameraSelector
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignitrondev.auralis.domain.auth.AuthRepository
import com.ignitrondev.auralis.domain.auth.AuthState
import com.ignitrondev.auralis.domain.model.LibraryCollection
import com.ignitrondev.auralis.domain.model.MusicAlbum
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
    val loadingSaved: Boolean = false,
    val query: String = "",
    val searchResults: List<MusicAlbum> = emptyList(),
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
        }

    val featuredArtworkUri: String?
        get() = playingArtworkUri ?: (source as? OrbitSource.Album)?.artworkUri ?: cards.firstOrNull()?.artworkUri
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

    private val controlState = combine(lensFacing, backgroundMode, captureStatus, player.state) { lens, mode, capture, playerState ->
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

    fun loadSavedAlbums() {
        if (auth.state.value !is AuthState.SignedIn) {
            albumPickerState.update { it.copy(savedAlbums = emptyList(), loadingSaved = false) }
            return
        }
        viewModelScope.launch {
            albumPickerState.update { it.copy(loadingSaved = true) }
            val albums = try {
                library.collection(LibraryCollection.ALBUMS).items.filterIsInstance<MusicAlbum>()
            } catch (_: Throwable) {
                emptyList()
            }
            albumPickerState.update { it.copy(savedAlbums = albums, loadingSaved = false) }
        }
    }

    fun onAlbumSearchQueryChange(query: String) {
        albumPickerState.update { it.copy(query = query) }
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            albumPickerState.update { it.copy(searchResults = emptyList(), searching = false) }
            return
        }
        searchJob = viewModelScope.launch {
            albumPickerState.update { it.copy(searching = true) }
            delay(SEARCH_DEBOUNCE_MS)
            val results = try {
                catalog.search(trimmed).albums
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                emptyList()
            }
            albumPickerState.update { it.copy(searchResults = results, searching = false) }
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
        OrbitLikedSongsState.Error
    }

    private data class ControlSnapshot(
        val lensFacing: Int,
        val backgroundMode: OrbitBackgroundMode,
        val captureStatus: OrbitCaptureStatus,
        val playingArtworkUri: String?,
    )

    private companion object {
        const val MAX_ORBIT_CARDS = 5
        const val STOP_TIMEOUT_MS = 5_000L
        const val SEARCH_DEBOUNCE_MS = 320L
    }
}
