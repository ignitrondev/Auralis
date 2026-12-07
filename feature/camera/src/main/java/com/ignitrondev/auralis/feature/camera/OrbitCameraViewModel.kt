package com.ignitrondev.auralis.feature.camera

import androidx.camera.core.CameraSelector
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignitrondev.auralis.domain.auth.AuthRepository
import com.ignitrondev.auralis.domain.auth.AuthState
import com.ignitrondev.auralis.domain.repository.CatalogException
import com.ignitrondev.auralis.domain.repository.CatalogRepository
import com.ignitrondev.auralis.domain.repository.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import javax.inject.Inject

sealed interface OrbitLikedSongsState {
    data object Loading : OrbitLikedSongsState
    data object SignedOut : OrbitLikedSongsState
    data object Empty : OrbitLikedSongsState
    data object Error : OrbitLikedSongsState
    data class Ready(val cards: List<OrbitCardSpec>) : OrbitLikedSongsState
}

enum class OrbitCaptureStatus {
    Idle,
    Capturing,
    Saved,
    Failed,
}

data class OrbitCameraUiState(
    val likedSongs: OrbitLikedSongsState = OrbitLikedSongsState.Loading,
    val lensFacing: Int = CameraSelector.LENS_FACING_FRONT,
    val captureStatus: OrbitCaptureStatus = OrbitCaptureStatus.Idle,
) {
    val cards: List<OrbitCardSpec>
        get() = (likedSongs as? OrbitLikedSongsState.Ready)?.cards.orEmpty()
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OrbitCameraViewModel @Inject constructor(
    auth: AuthRepository,
    private val catalog: CatalogRepository,
) : ViewModel() {

    private val reloads = MutableStateFlow(0)
    private val lensFacing = MutableStateFlow(CameraSelector.LENS_FACING_FRONT)
    private val captureStatus = MutableStateFlow(OrbitCaptureStatus.Idle)

    private val likedSongsState: StateFlow<OrbitLikedSongsState> =
        combine(auth.state, reloads) { account, _ -> account }
            .flatMapLatest { account ->
                when (account) {
                    AuthState.Restoring -> flowOf(OrbitLikedSongsState.Loading)
                    AuthState.SignedOut, AuthState.SessionExpired -> flowOf(OrbitLikedSongsState.SignedOut)
                    is AuthState.SignedIn -> flow {
                        emit(OrbitLikedSongsState.Loading)
                        emit(loadLikedSongs())
                    }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), OrbitLikedSongsState.Loading)

    val state: StateFlow<OrbitCameraUiState> =
        combine(likedSongsState, lensFacing, captureStatus) { liked, lens, capture ->
            OrbitCameraUiState(
                likedSongs = liked,
                lensFacing = lens,
                captureStatus = capture,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), OrbitCameraUiState())

    fun retry() = reloads.update { it + 1 }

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

    private companion object {
        const val MAX_ORBIT_CARDS = 6
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
