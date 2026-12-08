package com.ignitrondev.auralis.desktop

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.rememberWindowState
import coil3.compose.AsyncImage
import com.ignitrondev.auralis.domain.model.AlbumDetail
import com.ignitrondev.auralis.domain.model.ArtistDetail
import com.ignitrondev.auralis.domain.model.CatalogItem
import com.ignitrondev.auralis.domain.model.CatalogSection
import com.ignitrondev.auralis.domain.model.HomeFeed
import com.ignitrondev.auralis.domain.model.Mood
import com.ignitrondev.auralis.domain.model.MusicAlbum
import com.ignitrondev.auralis.domain.model.MusicArtist
import com.ignitrondev.auralis.domain.model.MusicPlaylist
import com.ignitrondev.auralis.domain.model.MusicTrack
import com.ignitrondev.auralis.domain.model.PlaylistDetail
import com.ignitrondev.auralis.domain.model.SearchResults
import com.ignitrondev.auralis.provider.api.StreamException
import com.ignitrondev.auralis.provider.youtube.YouTubeMusicProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URI
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private val orbitersIcon by lazy {
    val resource = requireNotNull(DesktopPlayerState::class.java.getResource("/orbiters.png"))
    BitmapPainter(ImageIO.read(resource).toComposeImageBitmap())
}

private val ObsidianBase = Color(0xFF07090F)
private val TextPrimary = Color(0xFFF5F7FB)
private val TextSecondary = Color(0xFFA0A8BA)
private val DefaultAccent = Color(0xFFB9F2DD)
private val DefaultSecondaryGlow = Color(0xFF5D7DF2)
private val GlassCardShape = RoundedCornerShape(26.dp)
private val CapsuleShape = RoundedCornerShape(999.dp)

private enum class DesktopTab { Home, Search }

private sealed interface DesktopScreen {
    data object Home : DesktopScreen
    data object Search : DesktopScreen
    data class Album(val detail: AlbumDetail) : DesktopScreen
    data class Playlist(val detail: PlaylistDetail) : DesktopScreen
    data class Artist(val detail: ArtistDetail) : DesktopScreen
}

@Composable
internal fun AuralisDesktopWindow(onCloseRequest: () -> Unit) {
    MaterialTheme {
        val scope = rememberCoroutineScope()
        val provider = remember { YouTubeMusicProvider() }
        val playerState = remember { DesktopPlayerState() }

        val backStack = remember { mutableStateListOf<DesktopScreen>(DesktopScreen.Home) }
        val currentScreen = backStack.lastOrNull() ?: DesktopScreen.Home
        val activeTab = when (currentScreen) {
            is DesktopScreen.Search -> DesktopTab.Search
            else -> DesktopTab.Home
        }

        var homeFeed by remember { mutableStateOf<HomeFeed?>(null) }
        var homeMoods by remember { mutableStateOf<List<Mood>>(emptyList()) }
        var selectedMood by remember { mutableStateOf<Mood?>(null) }
        var searchResults by remember { mutableStateOf<SearchResults?>(null) }
        var searchText by remember { mutableStateOf("") }
        val searchFocusRequester = remember { FocusRequester() }
        var loading by remember { mutableStateOf(false) }

        var rawAccent by remember { mutableStateOf(DefaultAccent) }
        var rawSecondary by remember { mutableStateOf(DefaultSecondaryGlow) }

        val adaptiveAccent by animateColorAsState(
            targetValue = rawAccent,
            animationSpec = tween(durationMillis = 700),
            label = "desktop_accent",
        )
        val adaptiveSecondary by animateColorAsState(
            targetValue = rawSecondary,
            animationSpec = tween(durationMillis = 850),
            label = "desktop_secondary",
        )

        var playNextCallback: () -> Unit = {}

        val audioPlayer = remember {
            DesktopAudioPlayer(
                onPlayingChanged = { playing ->
                    playerState.isPlaying = playing
                    if (playing) playerState.isBuffering = false
                },
                onProgressChanged = { posMs, totalMs ->
                    playerState.positionMs = posMs
                    if (totalMs > 0L) playerState.durationMs = totalMs
                },
                onEnded = { playNextCallback() },
                onError = { msg ->
                    playerState.isBuffering = false
                    playerState.error = msg
                },
            )
        }

        fun navigateRoot(screen: DesktopScreen) {
            backStack.clear()
            backStack.add(screen)
        }

        fun pushScreen(screen: DesktopScreen) {
            backStack.add(screen)
        }

        fun popBack() {
            if (backStack.size > 1) {
                backStack.removeAt(backStack.lastIndex)
            }
        }

        fun loadHome(mood: Mood? = null) {
            navigateRoot(DesktopScreen.Home)
            selectedMood = mood
            loading = true
            playerState.error = null
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) { provider.home(mood?.id) }
                }.onSuccess { feed ->
                    homeFeed = feed
                    if (mood == null && feed.moods.isNotEmpty()) {
                        homeMoods = feed.moods
                    }
                }.onFailure { error ->
                    playerState.error = error.message ?: "Could not load home feed right now."
                }
                loading = false
            }
        }

        fun search() {
            val query = searchText.trim()
            if (query.isEmpty()) return
            navigateRoot(DesktopScreen.Search)
            loading = true
            playerState.error = null
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) { provider.search(query) }
                }.onSuccess { results ->
                    searchResults = results
                }.onFailure { error ->
                    playerState.error = error.message ?: "Search failed. Please try again."
                }
                loading = false
            }
        }

        fun openAlbum(album: MusicAlbum) {
            loading = true
            playerState.error = null
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) { provider.album(album.id) }
                }.onSuccess { detail ->
                    pushScreen(DesktopScreen.Album(detail))
                }.onFailure { error ->
                    playerState.error = error.message ?: "Could not load album."
                }
                loading = false
            }
        }

        fun openPlaylist(playlist: MusicPlaylist) {
            loading = true
            playerState.error = null
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) { provider.playlist(playlist.id) }
                }.onSuccess { detail ->
                    pushScreen(DesktopScreen.Playlist(detail))
                }.onFailure { error ->
                    playerState.error = error.message ?: "Could not load playlist."
                }
                loading = false
            }
        }

        fun openArtist(artist: MusicArtist) {
            loading = true
            playerState.error = null
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) { provider.artist(artist.id) }
                }.onSuccess { detail ->
                    pushScreen(DesktopScreen.Artist(detail))
                }.onFailure { error ->
                    playerState.error = error.message ?: "Could not load artist."
                }
                loading = false
            }
        }

        fun playTrack(track: MusicTrack, queue: List<MusicTrack>) {
            val normalizedQueue = queue.ifEmpty { listOf(track) }.distinctBy { it.id }
            playerState.queue = normalizedQueue
            playerState.currentIndex = normalizedQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
            startPlayback(track, playerState, provider, audioPlayer, scope)
        }

        fun openCatalogItem(item: CatalogItem, trackQueue: List<MusicTrack> = emptyList()) {
            when (item) {
                is MusicTrack -> playTrack(item, trackQueue)
                is MusicAlbum -> openAlbum(item)
                is MusicPlaylist -> openPlaylist(item)
                is MusicArtist -> openArtist(item)
            }
        }

        fun playAdjacent(offset: Int) {
            val nextIndex = playerState.currentIndex + offset
            playerState.queue.getOrNull(nextIndex)?.let { track ->
                playerState.currentIndex = nextIndex
                startPlayback(track, playerState, provider, audioPlayer, scope)
            }
        }

        playNextCallback = {
            scope.launch {
                playAdjacent(1)
            }
        }

        LaunchedEffect(playerState.currentTrack?.artworkUri) {
            val url = playerState.currentTrack?.artworkUri
            if (url.isNullOrBlank()) {
                rawAccent = DefaultAccent
                rawSecondary = DefaultSecondaryGlow
            } else {
                val extracted = withContext(Dispatchers.IO) { extractArtworkPalette(url) }
                if (extracted != null) {
                    rawAccent = extracted.first
                    rawSecondary = extracted.second
                }
            }
        }

        Window(
            onCloseRequest = onCloseRequest,
            title = "Orbiters",
            icon = orbitersIcon,
            state = rememberWindowState(width = 1180.dp, height = 760.dp),
        ) {
            DisposableEffect(Unit) {
                loadHome(null)
                onDispose {
                    audioPlayer.close()
                    provider.close()
                }
            }

            Box(modifier = Modifier.fillMaxSize().background(ObsidianBase)) {
                AdaptiveAtmosphere(
                    accent = adaptiveAccent,
                    secondary = adaptiveSecondary,
                )

                Row(
                    modifier = Modifier.fillMaxSize().padding(18.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    LiquidSidebar(
                        activeTab = activeTab,
                        accent = adaptiveAccent,
                        currentTrack = playerState.currentTrack,
                        onHome = { loadHome(null) },
                        onSearchFocus = {
                            navigateRoot(DesktopScreen.Search)
                            searchFocusRequester.requestFocus()
                        },
                    )

                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        LiquidSearchBar(
                            value = searchText,
                            accent = adaptiveAccent,
                            onValueChange = { searchText = it },
                            onClear = { searchText = "" },
                            onSearch = ::search,
                            focusRequester = searchFocusRequester,
                        )

                        LiquidGlassPanel(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            accent = adaptiveAccent,
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                when (currentScreen) {
                                    is DesktopScreen.Home -> HomeContent(
                                        feed = homeFeed,
                                        moods = homeMoods,
                                        selectedMood = selectedMood,
                                        loading = loading,
                                        currentTrack = playerState.currentTrack,
                                        isPlaying = playerState.isPlaying,
                                        accent = adaptiveAccent,
                                        onSelectMood = { mood ->
                                            val next = if (selectedMood?.id == mood.id) null else mood
                                            loadHome(next)
                                        },
                                        onRetry = { loadHome(selectedMood) },
                                        onOpenItem = ::openCatalogItem,
                                    )

                                    is DesktopScreen.Search -> SearchContent(
                                        results = searchResults,
                                        loading = loading,
                                        currentTrack = playerState.currentTrack,
                                        isPlaying = playerState.isPlaying,
                                        accent = adaptiveAccent,
                                        onOpenItem = ::openCatalogItem,
                                    )

                                    is DesktopScreen.Album -> AlbumDetailContent(
                                        detail = currentScreen.detail,
                                        currentTrack = playerState.currentTrack,
                                        isPlaying = playerState.isPlaying,
                                        accent = adaptiveAccent,
                                        onBack = ::popBack,
                                        onPlayTrack = { track -> playTrack(track, currentScreen.detail.tracks) },
                                    )

                                    is DesktopScreen.Playlist -> PlaylistDetailContent(
                                        detail = currentScreen.detail,
                                        currentTrack = playerState.currentTrack,
                                        isPlaying = playerState.isPlaying,
                                        accent = adaptiveAccent,
                                        onBack = ::popBack,
                                        onPlayTrack = { track -> playTrack(track, currentScreen.detail.tracks) },
                                    )

                                    is DesktopScreen.Artist -> ArtistDetailContent(
                                        detail = currentScreen.detail,
                                        currentTrack = playerState.currentTrack,
                                        isPlaying = playerState.isPlaying,
                                        accent = adaptiveAccent,
                                        onBack = ::popBack,
                                        onOpenItem = ::openCatalogItem,
                                    )
                                }

                                if (loading && (currentScreen !is DesktopScreen.Home || homeFeed != null)) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(18.dp),
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp,
                                            color = adaptiveAccent,
                                        )
                                    }
                                }
                            }
                        }

                        playerState.error?.let { ErrorBanner(it, onDismiss = { playerState.error = null }) }

                        LiquidNowPlayingDock(
                            state = playerState,
                            accent = adaptiveAccent,
                            onPrevious = { playAdjacent(-1) },
                            onToggle = audioPlayer::toggle,
                            onNext = { playAdjacent(1) },
                            onSeek = { ms ->
                                playerState.positionMs = ms
                                audioPlayer.seekTo(ms)
                            },
                            onVolumeChange = { vol ->
                                playerState.volume = vol
                                audioPlayer.setVolume(vol)
                            },
                        )
                    }
                }
            }
        }
    }
}

private class DesktopPlayerState {
    var currentTrack by mutableStateOf<MusicTrack?>(null)
    var isPlaying by mutableStateOf(false)
    var isBuffering by mutableStateOf(false)
    var positionMs by mutableLongStateOf(0L)
    var durationMs by mutableLongStateOf(0L)
    var volume by mutableFloatStateOf(0.85f)
    var error by mutableStateOf<String?>(null)
    var queue by mutableStateOf<List<MusicTrack>>(emptyList())
    var currentIndex by mutableStateOf(-1)
    var pendingPlayback: Job? = null
}

private fun startPlayback(
    track: MusicTrack,
    state: DesktopPlayerState,
    provider: YouTubeMusicProvider,
    audioPlayer: DesktopAudioPlayer,
    scope: CoroutineScope,
) {
    state.error = null
    state.currentTrack = track
    state.isPlaying = false
    state.isBuffering = true
    state.positionMs = 0L
    state.durationMs = track.durationMs ?: 0L
    state.pendingPlayback?.cancel()
    state.pendingPlayback = scope.launch {
        runCatching {
            withContext(Dispatchers.IO) { provider.resolveMp4Stream(track.id) }
        }.onSuccess { stream ->
            audioPlayer.play(stream)
        }.onFailure { error ->
            if (error is CancellationException) throw error
            state.isPlaying = false
            state.isBuffering = false
            state.error = when ((error as? StreamException)?.reason) {
                StreamException.Reason.Blocked -> "YouTube blocked playback while signed out. Desktop sign-in is not available yet."
                StreamException.Reason.Unavailable -> "This track is not available for playback."
                StreamException.Reason.NoStream -> "No playable audio stream was returned for this track."
                StreamException.Reason.Network -> "Network error while starting this track. Please try again."
                null -> error.message ?: "Could not start this track."
            }
        }
    }
}

@Composable
private fun HomeContent(
    feed: HomeFeed?,
    moods: List<Mood>,
    selectedMood: Mood?,
    loading: Boolean,
    currentTrack: MusicTrack?,
    isPlaying: Boolean,
    accent: Color,
    onSelectMood: (Mood) -> Unit,
    onRetry: () -> Unit,
    onOpenItem: (CatalogItem, List<MusicTrack>) -> Unit,
) {
    if (feed == null && loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = accent)
        }
        return
    }
    if (feed == null || feed.sections.isEmpty()) {
        EmptyState(isLoading = loading, accent = accent, onRetry = onRetry)
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        item(key = "home_header") {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column {
                    Text(
                        text = selectedMood?.label ?: "Discover",
                        color = TextPrimary,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "YouTube Music, heard through glass.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                    )
                }
                if (moods.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(moods, key = { it.id }) { mood ->
                            val isSelected = selectedMood?.id == mood.id
                            Box(
                                modifier = Modifier
                                    .clip(CapsuleShape)
                                    .background(
                                        if (isSelected) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f),
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) accent.copy(alpha = 0.50f) else Color.White.copy(alpha = 0.14f),
                                        shape = CapsuleShape,
                                    )
                                    .clickable { onSelectMood(mood) }
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                            ) {
                                Text(
                                    text = mood.label,
                                    color = if (isSelected) TextPrimary else TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }
        }

        itemsIndexed(feed.sections, key = { idx, section -> "${section.title.orEmpty()}_$idx" }) { _, section ->
            CatalogSectionBlock(
                section = section,
                currentTrack = currentTrack,
                isPlaying = isPlaying,
                accent = accent,
                onOpenItem = onOpenItem,
            )
        }
    }
}

@Composable
private fun SearchContent(
    results: SearchResults?,
    loading: Boolean,
    currentTrack: MusicTrack?,
    isPlaying: Boolean,
    accent: Color,
    onOpenItem: (CatalogItem, List<MusicTrack>) -> Unit,
) {
    if (results == null && loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = accent)
        }
        return
    }
    if (results == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "Type a song, artist, album, or playlist above and press Enter.",
                color = TextSecondary,
                fontSize = 14.sp,
            )
        }
        return
    }
    if (results.isEmpty) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "No results found for “${results.query}”.",
                color = TextSecondary,
                fontSize = 14.sp,
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        item(key = "search_header") {
            Text(
                text = "Results for “${results.query}”",
                color = TextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        results.topResult?.let { top ->
            item(key = "top_result") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeading("Top result")
                    TopResultCard(
                        item = top,
                        accent = accent,
                        onClick = { onOpenItem(top, results.tracks) },
                    )
                }
            }
        }

        if (results.tracks.isNotEmpty()) {
            item(key = "search_tracks_heading") {
                SectionHeading("Songs")
            }
            itemsIndexed(results.tracks, key = { idx, track -> "search_track_${track.id}_$idx" }) { index, track ->
                TrackRow(
                    index = index + 1,
                    track = track,
                    selected = currentTrack?.id == track.id,
                    isPlaying = isPlaying,
                    accent = accent,
                    onClick = { onOpenItem(track, results.tracks) },
                )
            }
        }

        if (results.albums.isNotEmpty()) {
            item(key = "search_albums") {
                CatalogCardShelf(
                    title = "Albums",
                    items = results.albums,
                    accent = accent,
                    onOpenItem = { item -> onOpenItem(item, emptyList()) },
                )
            }
        }

        if (results.playlists.isNotEmpty()) {
            item(key = "search_playlists") {
                CatalogCardShelf(
                    title = "Playlists",
                    items = results.playlists,
                    accent = accent,
                    onOpenItem = { item -> onOpenItem(item, emptyList()) },
                )
            }
        }

        if (results.artists.isNotEmpty()) {
            item(key = "search_artists") {
                CatalogCardShelf(
                    title = "Artists",
                    items = results.artists,
                    accent = accent,
                    onOpenItem = { item -> onOpenItem(item, emptyList()) },
                )
            }
        }
    }
}

@Composable
private fun AlbumDetailContent(
    detail: AlbumDetail,
    currentTrack: MusicTrack?,
    isPlaying: Boolean,
    accent: Color,
    onBack: () -> Unit,
    onPlayTrack: (MusicTrack) -> Unit,
) {
    val subtitle = listOfNotNull(
        detail.album.artistNames.takeIf { it.isNotBlank() },
        detail.album.year,
        detail.trackCountText,
    ).joinToString(" • ")

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "album_header") {
            DetailHeroHeader(
                title = detail.album.title,
                subtitle = subtitle,
                description = detail.description,
                artworkUri = detail.album.artworkUri,
                isCircleArtwork = false,
                canPlayAll = detail.tracks.isNotEmpty(),
                accent = accent,
                onBack = onBack,
                onPlayAll = { detail.tracks.firstOrNull()?.let(onPlayTrack) },
            )
            Spacer(Modifier.height(10.dp))
        }
        itemsIndexed(detail.tracks, key = { idx, track -> "album_${track.id}_$idx" }) { index, track ->
            TrackRow(
                index = index + 1,
                track = track,
                selected = currentTrack?.id == track.id,
                isPlaying = isPlaying,
                accent = accent,
                onClick = { onPlayTrack(track) },
            )
        }
    }
}

@Composable
private fun PlaylistDetailContent(
    detail: PlaylistDetail,
    currentTrack: MusicTrack?,
    isPlaying: Boolean,
    accent: Color,
    onBack: () -> Unit,
    onPlayTrack: (MusicTrack) -> Unit,
) {
    val subtitle = listOfNotNull(
        detail.playlist.author?.takeIf { it.isNotBlank() },
        detail.trackCountText ?: detail.playlist.subtitle,
    ).joinToString(" • ")

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "playlist_header") {
            DetailHeroHeader(
                title = detail.playlist.title,
                subtitle = subtitle,
                description = detail.description,
                artworkUri = detail.playlist.artworkUri,
                isCircleArtwork = false,
                canPlayAll = detail.tracks.isNotEmpty(),
                accent = accent,
                onBack = onBack,
                onPlayAll = { detail.tracks.firstOrNull()?.let(onPlayTrack) },
            )
            Spacer(Modifier.height(10.dp))
        }
        itemsIndexed(detail.tracks, key = { idx, track -> "playlist_${track.id}_$idx" }) { index, track ->
            TrackRow(
                index = index + 1,
                track = track,
                selected = currentTrack?.id == track.id,
                isPlaying = isPlaying,
                accent = accent,
                onClick = { onPlayTrack(track) },
            )
        }
    }
}

@Composable
private fun ArtistDetailContent(
    detail: ArtistDetail,
    currentTrack: MusicTrack?,
    isPlaying: Boolean,
    accent: Color,
    onBack: () -> Unit,
    onOpenItem: (CatalogItem, List<MusicTrack>) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "artist_header") {
            DetailHeroHeader(
                title = detail.artist.name,
                subtitle = detail.artist.subtitle.orEmpty(),
                description = detail.description,
                artworkUri = detail.artist.artworkUri,
                isCircleArtwork = true,
                canPlayAll = detail.topTracks.isNotEmpty(),
                accent = accent,
                onBack = onBack,
                onPlayAll = {
                    detail.topTracks.firstOrNull()?.let { first ->
                        onOpenItem(first, detail.topTracks)
                    }
                },
            )
        }

        if (detail.topTracks.isNotEmpty()) {
            item(key = "artist_top_tracks_heading") {
                SectionHeading("Top songs")
            }
            itemsIndexed(detail.topTracks, key = { idx, track -> "artist_top_${track.id}_$idx" }) { index, track ->
                TrackRow(
                    index = index + 1,
                    track = track,
                    selected = currentTrack?.id == track.id,
                    isPlaying = isPlaying,
                    accent = accent,
                    onClick = { onOpenItem(track, detail.topTracks) },
                )
            }
        }

        itemsIndexed(detail.sections, key = { idx, section -> "artist_sec_${section.title.orEmpty()}_$idx" }) { _, section ->
            CatalogSectionBlock(
                section = section,
                currentTrack = currentTrack,
                isPlaying = isPlaying,
                accent = accent,
                onOpenItem = onOpenItem,
            )
        }
    }
}

@Composable
private fun DetailHeroHeader(
    title: String,
    subtitle: String,
    description: String?,
    artworkUri: String?,
    isCircleArtwork: Boolean,
    canPlayAll: Boolean,
    accent: Color,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(
            modifier = Modifier
                .clip(CapsuleShape)
                .background(Color.White.copy(alpha = 0.08f))
                .border(1.dp, Color.White.copy(alpha = 0.18f), CapsuleShape)
                .clickable(onClick = onBack)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = DesktopIcons.ArrowBack,
                contentDescription = "Back",
                tint = TextPrimary,
                modifier = Modifier.size(16.dp),
            )
            Text("Back", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            TrackArtwork(
                url = artworkUri,
                description = title,
                size = 132.dp,
                shape = if (isCircleArtwork) CircleShape else RoundedCornerShape(20.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    color = TextPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        color = TextSecondary,
                        fontSize = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!description.isNullOrBlank()) {
                    Text(
                        text = description,
                        color = TextSecondary.copy(alpha = 0.85f),
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (canPlayAll) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .clip(CapsuleShape)
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(accent.copy(alpha = 0.92f), accent.copy(alpha = 0.72f)),
                                ),
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.50f), CapsuleShape)
                            .clickable(onClick = onPlayAll)
                            .padding(horizontal = 18.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = DesktopIcons.Play,
                            contentDescription = "Play",
                            tint = ObsidianBase,
                            modifier = Modifier.size(18.dp),
                        )
                        Text("Play", color = ObsidianBase, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogSectionBlock(
    section: CatalogSection,
    currentTrack: MusicTrack?,
    isPlaying: Boolean,
    accent: Color,
    onOpenItem: (CatalogItem, List<MusicTrack>) -> Unit,
) {
    if (section.items.isEmpty()) return
    val tracksOnly = section.items.filterIsInstance<MusicTrack>()
    val isTrackSection = tracksOnly.size == section.items.size

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        section.title?.takeIf { it.isNotBlank() }?.let { title ->
            SectionHeading(title)
        }
        if (isTrackSection) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                tracksOnly.take(8).forEachIndexed { index, track ->
                    TrackRow(
                        index = index + 1,
                        track = track,
                        selected = currentTrack?.id == track.id,
                        isPlaying = isPlaying,
                        accent = accent,
                        onClick = { onOpenItem(track, tracksOnly) },
                    )
                }
            }
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                itemsIndexed(section.items, key = { idx, item -> "${item.id}_$idx" }) { _, item ->
                    CatalogItemCard(
                        item = item,
                        accent = accent,
                        onClick = { onOpenItem(item, tracksOnly) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CatalogCardShelf(
    title: String,
    items: List<CatalogItem>,
    accent: Color,
    onOpenItem: (CatalogItem) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeading(title)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            itemsIndexed(items, key = { idx, item -> "${item.id}_$idx" }) { _, item ->
                CatalogItemCard(
                    item = item,
                    accent = accent,
                    onClick = { onOpenItem(item) },
                )
            }
        }
    }
}

@Composable
private fun TopResultCard(
    item: CatalogItem,
    accent: Color,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    val title = catalogItemTitle(item)
    val subtitle = catalogItemSubtitle(item)
    val artwork = catalogItemArtwork(item)
    val badge = when (item) {
        is MusicTrack -> "SONG"
        is MusicAlbum -> "ALBUM"
        is MusicPlaylist -> "PLAYLIST"
        is MusicArtist -> "ARTIST"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    colors = listOf(accent.copy(alpha = 0.22f), Color.White.copy(alpha = 0.06f)),
                ),
            )
            .border(1.dp, accent.copy(alpha = 0.36f), shape)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TrackArtwork(
            url = artwork,
            description = title,
            size = 76.dp,
            shape = if (item is MusicArtist) CircleShape else RoundedCornerShape(16.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = badge,
                color = accent,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
            )
            Text(
                text = title,
                color = TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = TextSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun CatalogItemCard(
    item: CatalogItem,
    accent: Color,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    val isArtist = item is MusicArtist
    val title = catalogItemTitle(item)
    val subtitle = catalogItemSubtitle(item)
    val artwork = catalogItemArtwork(item)

    Column(
        modifier = Modifier
            .width(164.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.05f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), shape)
            .clickable(onClick = onClick)
            .padding(12.dp),
        horizontalAlignment = if (isArtist) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TrackArtwork(
            url = artwork,
            description = title,
            size = 140.dp,
            shape = if (isArtist) CircleShape else RoundedCornerShape(14.dp),
        )
        Text(
            text = title,
            color = TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle.ifBlank {
                when (item) {
                    is MusicAlbum -> "Album"
                    is MusicPlaylist -> "Playlist"
                    is MusicArtist -> "Artist"
                    is MusicTrack -> "Song"
                }
            },
            color = if (item is MusicTrack) accent.copy(alpha = 0.85f) else TextSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SectionHeading(title: String) {
    Text(
        text = title,
        color = TextPrimary,
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun AdaptiveAtmosphere(
    accent: Color,
    secondary: Color,
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    accent.copy(alpha = 0.14f),
                    ObsidianBase,
                    secondary.copy(alpha = 0.12f),
                ),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            ),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.28f), Color.Transparent),
                center = Offset(size.width * 0.84f, size.height * 0.14f),
                radius = size.minDimension * 0.68f,
            ),
            radius = size.minDimension * 0.68f,
            center = Offset(size.width * 0.84f, size.height * 0.14f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(secondary.copy(alpha = 0.24f), Color.Transparent),
                center = Offset(size.width * 0.14f, size.height * 0.88f),
                radius = size.minDimension * 0.62f,
            ),
            radius = size.minDimension * 0.62f,
            center = Offset(size.width * 0.14f, size.height * 0.88f),
        )
    }
}

@Composable
private fun LiquidGlassPanel(
    modifier: Modifier = Modifier,
    accent: Color = DefaultAccent,
    shape: Shape = GlassCardShape,
    content: @Composable BoxScope.() -> Unit,
) {
    val fillBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.10f),
            accent.copy(alpha = 0.05f),
            Color.White.copy(alpha = 0.04f),
        ),
    )
    val rimBrush = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.34f),
            accent.copy(alpha = 0.18f),
            Color.White.copy(alpha = 0.07f),
            Color.White.copy(alpha = 0.20f),
        ),
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(Color(0x88101420))
            .background(fillBrush)
            .border(width = 1.dp, brush = rimBrush, shape = shape),
        content = content,
    )
}

@Composable
private fun LiquidSidebar(
    activeTab: DesktopTab,
    accent: Color,
    currentTrack: MusicTrack?,
    onHome: () -> Unit,
    onSearchFocus: () -> Unit,
) {
    val indicatorOffset by animateDpAsState(
        targetValue = if (activeTab == DesktopTab.Home) 0.dp else 52.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "sidebar_pill_offset",
    )

    LiquidGlassPanel(
        modifier = Modifier.width(236.dp).fillMaxHeight(),
        accent = accent,
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.10f))
                            .border(1.dp, Color.White.copy(alpha = 0.26f), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = orbitersIcon,
                            contentDescription = "Orbiters",
                            modifier = Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)),
                        )
                    }
                    Column {
                        Text("Orbiters", color = TextPrimary, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                        Text("Liquid Glass", color = TextSecondary, fontSize = 11.sp)
                    }
                }

                Spacer(Modifier.height(24.dp))

                Box(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .offset(y = indicatorOffset)
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        accent.copy(alpha = 0.24f),
                                        Color.White.copy(alpha = 0.10f),
                                    ),
                                ),
                            )
                            .border(
                                width = 1.dp,
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.42f),
                                        accent.copy(alpha = 0.22f),
                                        Color.White.copy(alpha = 0.10f),
                                    ),
                                ),
                                shape = RoundedCornerShape(16.dp),
                            ),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SidebarNavItem(
                            icon = DesktopIcons.Home,
                            label = "Home",
                            selected = activeTab == DesktopTab.Home,
                            accent = accent,
                            onClick = onHome,
                        )
                        SidebarNavItem(
                            icon = DesktopIcons.Search,
                            label = "Search",
                            selected = activeTab == DesktopTab.Search,
                            accent = accent,
                            onClick = onSearchFocus,
                        )
                    }
                }
            }

            if (currentTrack != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
                        .padding(12.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!currentTrack.artworkUri.isNullOrBlank()) {
                            AsyncImage(
                                model = currentTrack.artworkUri,
                                contentDescription = currentTrack.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(152.dp)
                                    .clip(RoundedCornerShape(14.dp)),
                            )
                        }
                        Text(
                            text = currentTrack.title,
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = currentTrack.artistNames,
                            color = TextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                Column(modifier = Modifier.padding(4.dp)) {
                    Text("DESIGNED TO FEEL QUIET", color = TextSecondary.copy(alpha = 0.8f), fontSize = 10.sp, letterSpacing = 1.sp)
                    Spacer(Modifier.height(4.dp))
                    Text("Your music, in its own space.", color = TextSecondary, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun SidebarNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) accent else TextSecondary,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            color = if (selected) TextPrimary else TextSecondary,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
        )
    }
}

@Composable
private fun LiquidSearchBar(
    value: String,
    accent: Color,
    onValueChange: (String) -> Unit,
    onClear: () -> Unit,
    onSearch: () -> Unit,
    focusRequester: FocusRequester,
) {
    LiquidGlassPanel(
        modifier = Modifier.fillMaxWidth().height(52.dp),
        accent = accent,
        shape = CapsuleShape,
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = DesktopIcons.Search,
                contentDescription = "Search",
                tint = TextSecondary,
                modifier = Modifier.size(20.dp),
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    Text(
                        text = "Search songs, artists, albums, or playlists…",
                        color = TextSecondary,
                        fontSize = 14.sp,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = TextStyle(color = TextPrimary, fontSize = 14.sp),
                    cursorBrush = SolidColor(accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                )
            }
            if (value.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .clickable(onClick = onClear),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = DesktopIcons.Close,
                        contentDescription = "Clear",
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(CapsuleShape)
                    .background(accent.copy(alpha = 0.20f))
                    .border(1.dp, accent.copy(alpha = 0.42f), CapsuleShape)
                    .clickable(onClick = onSearch)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            ) {
                Text("Search", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun TrackRow(
    index: Int,
    track: MusicTrack,
    selected: Boolean,
    isPlaying: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val rowShape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(
                if (selected) {
                    Brush.horizontalGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.22f),
                            Color.White.copy(alpha = 0.07f),
                        ),
                    )
                } else {
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.04f),
                            Color.White.copy(alpha = 0.02f),
                        ),
                    )
                },
            )
            .border(
                width = 1.dp,
                color = if (selected) accent.copy(alpha = 0.36f) else Color.White.copy(alpha = 0.07f),
                shape = rowShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(modifier = Modifier.width(24.dp), contentAlignment = Alignment.Center) {
            if (selected && isPlaying) {
                Icon(
                    imageVector = DesktopIcons.GraphicEq,
                    contentDescription = "Playing",
                    tint = accent,
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Text(
                    text = "$index",
                    color = if (selected) accent else TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        TrackArtwork(track.artworkUri, track.title, 44.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (selected) accent else TextPrimary,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val secondary = listOfNotNull(
                track.artistNames.takeIf { it.isNotBlank() },
                track.album?.title?.takeIf { it.isNotBlank() },
            ).joinToString(" • ").ifBlank { "Unknown artist" }
            Text(
                text = secondary,
                color = TextSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        track.durationMs?.takeIf { it > 0L }?.let { ms ->
            Text(
                text = formatDuration(ms),
                color = TextSecondary,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun LiquidNowPlayingDock(
    state: DesktopPlayerState,
    accent: Color,
    onPrevious: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onVolumeChange: (Float) -> Unit,
) {
    val track = state.currentTrack
    val progress = if (state.durationMs > 0L) {
        (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    LiquidGlassPanel(
        modifier = Modifier.fillMaxWidth().height(92.dp),
        accent = accent,
        shape = RoundedCornerShape(28.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Row(
                modifier = Modifier.width(250.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TrackArtwork(track?.artworkUri, track?.title ?: "Orbiters", 54.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track?.title ?: "Nothing playing",
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track?.artistNames?.ifBlank { "Pick a song to start" }
                            ?: "Pick a song to start",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlassIconCircle(
                        icon = DesktopIcons.SkipPrevious,
                        contentDescription = "Previous",
                        onClick = onPrevious,
                    )
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        accent.copy(alpha = 0.92f),
                                        accent.copy(alpha = 0.70f),
                                    ),
                                ),
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                            .clickable(onClick = onToggle),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state.isBuffering) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = ObsidianBase,
                            )
                        } else {
                            Icon(
                                imageVector = if (state.isPlaying) DesktopIcons.Pause else DesktopIcons.Play,
                                contentDescription = if (state.isPlaying) "Pause" else "Play",
                                tint = ObsidianBase,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    GlassIconCircle(
                        icon = DesktopIcons.SkipNext,
                        contentDescription = "Next",
                        onClick = onNext,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = formatDuration(state.positionMs),
                        color = TextSecondary,
                        fontSize = 11.sp,
                    )
                    LiquidGlassSlider(
                        value = progress,
                        accent = accent,
                        modifier = Modifier.weight(1f),
                        onValueChange = { fraction ->
                            if (state.durationMs > 0L) {
                                onSeek((fraction * state.durationMs).toLong())
                            }
                        },
                    )
                    Text(
                        text = formatDuration(state.durationMs),
                        color = TextSecondary,
                        fontSize = 11.sp,
                    )
                }
            }

            Row(
                modifier = Modifier.width(150.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (state.volume <= 0.01f) DesktopIcons.VolumeOff else DesktopIcons.VolumeUp,
                    contentDescription = "Volume",
                    tint = TextSecondary,
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .clickable {
                            onVolumeChange(if (state.volume <= 0.01f) 0.85f else 0f)
                        },
                )
                LiquidGlassSlider(
                    value = state.volume,
                    accent = accent,
                    modifier = Modifier.weight(1f),
                    onValueChange = onVolumeChange,
                )
            }
        }
    }
}

@Composable
private fun GlassIconCircle(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = TextPrimary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun LiquidGlassSlider(
    value: Float,
    accent: Color,
    modifier: Modifier = Modifier,
    onValueChange: (Float) -> Unit,
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    val clamped = value.coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = clamped,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "slider_fraction",
    )

    Box(
        modifier = modifier
            .height(22.dp)
            .onSizeChanged { widthPx = max(1f, it.width.toFloat()) }
            .pointerInput(onValueChange) {
                detectTapGestures { offset ->
                    onValueChange((offset.x / widthPx).coerceIn(0f, 1f))
                }
            }
            .pointerInput(onValueChange) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    onValueChange((change.position.x / widthPx).coerceIn(0f, 1f))
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CapsuleShape)
                .background(Color.White.copy(alpha = 0.12f))
                .border(0.5.dp, Color.White.copy(alpha = 0.18f), CapsuleShape),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedFraction)
                    .fillMaxHeight()
                    .clip(CapsuleShape)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.72f),
                                Color.White.copy(alpha = 0.92f),
                            ),
                        ),
                    ),
            )
        }
    }
}

@Composable
private fun TrackArtwork(
    url: String?,
    description: String,
    size: Dp,
    shape: Shape = RoundedCornerShape(12.dp),
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = description,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Image(
                painter = orbitersIcon,
                contentDescription = description,
                modifier = Modifier.size(size * 0.55f),
            )
        }
    }
}

@Composable
private fun EmptyState(
    isLoading: Boolean,
    accent: Color,
    onRetry: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = if (isLoading) "Loading music…" else "Nothing to show right now.",
                color = TextSecondary,
                fontSize = 14.sp,
            )
            if (!isLoading) {
                Box(
                    modifier = Modifier
                        .clip(CapsuleShape)
                        .background(accent.copy(alpha = 0.18f))
                        .border(1.dp, accent.copy(alpha = 0.40f), CapsuleShape)
                        .clickable(onClick = onRetry)
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                ) {
                    Text("Retry", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun ErrorBanner(
    message: String,
    onDismiss: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0x665B1A26))
            .border(1.dp, Color(0x66FF7B93), shape)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = message,
            color = Color(0xFFFFD8DF),
            fontSize = 13.sp,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = DesktopIcons.Close,
            contentDescription = "Dismiss",
            tint = Color(0xFFFFD8DF),
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .clickable(onClick = onDismiss),
        )
    }
}

private fun catalogItemTitle(item: CatalogItem): String = when (item) {
    is MusicTrack -> item.title
    is MusicAlbum -> item.title
    is MusicPlaylist -> item.title
    is MusicArtist -> item.name
}

private fun catalogItemSubtitle(item: CatalogItem): String = when (item) {
    is MusicTrack -> item.artistNames
    is MusicAlbum -> listOfNotNull(item.artistNames.takeIf { it.isNotBlank() }, item.year).joinToString(" • ")
    is MusicPlaylist -> listOfNotNull(item.author?.takeIf { it.isNotBlank() }, item.subtitle?.takeIf { it.isNotBlank() }).joinToString(" • ")
    is MusicArtist -> item.subtitle.orEmpty()
}

private fun catalogItemArtwork(item: CatalogItem): String? = when (item) {
    is MusicTrack -> item.artworkUri
    is MusicAlbum -> item.artworkUri
    is MusicPlaylist -> item.artworkUri
    is MusicArtist -> item.artworkUri
}

private fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}

private fun extractArtworkPalette(artworkUrl: String): Pair<Color, Color>? = try {
    val image = ImageIO.read(URI.create(artworkUrl).toURL()) ?: return null
    val stepX = max(1, image.width / 24)
    val stepY = max(1, image.height / 24)
    var rSum = 0L
    var gSum = 0L
    var bSum = 0L
    var count = 0L
    var bestSat = -1f
    var bestR = 185
    var bestG = 242
    var bestB = 221

    var y = 0
    while (y < image.height) {
        var x = 0
        while (x < image.width) {
            val rgb = image.getRGB(x, y)
            val r = (rgb shr 16) and 0xFF
            val g = (rgb shr 8) and 0xFF
            val b = rgb and 0xFF
            rSum += r
            gSum += g
            bSum += b
            count++

            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val luma = (r * 0.299f + g * 0.587f + b * 0.114f) / 255f
            val sat = if (maxC == 0) 0f else (maxC - minC).toFloat() / maxC.toFloat()
            val score = sat * (1f - abs(luma - 0.55f))
            if (luma in 0.18f..0.88f && score > bestSat) {
                bestSat = score
                bestR = r
                bestG = g
                bestB = b
            }
            x += stepX
        }
        y += stepY
    }

    if (count == 0L) return null
    val avgR = (rSum / count).toInt().coerceIn(40, 220)
    val avgG = (gSum / count).toInt().coerceIn(40, 220)
    val avgB = (bSum / count).toInt().coerceIn(40, 220)
    val primary = Color(
        red = ((bestR * 0.8f + 255 * 0.2f) / 255f).coerceIn(0.35f, 0.96f),
        green = ((bestG * 0.8f + 255 * 0.2f) / 255f).coerceIn(0.35f, 0.96f),
        blue = ((bestB * 0.8f + 255 * 0.2f) / 255f).coerceIn(0.35f, 0.96f),
    )
    val secondary = Color(
        red = (avgR / 255f).coerceIn(0.20f, 0.85f),
        green = (avgG / 255f).coerceIn(0.20f, 0.85f),
        blue = (avgB / 255f).coerceIn(0.20f, 0.85f),
    )
    primary to secondary
} catch (_: Throwable) {
    null
}
