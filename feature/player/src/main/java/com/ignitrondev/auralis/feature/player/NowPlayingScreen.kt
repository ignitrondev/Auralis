/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.auralis.feature.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.toUpperCase
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignitrondev.auralis.core.designsystem.component.AmbientBackdrop
import com.ignitrondev.auralis.core.designsystem.component.Artwork
import com.ignitrondev.auralis.core.designsystem.component.GlassButton
import com.ignitrondev.auralis.core.designsystem.component.GlassIconButton
import com.ignitrondev.auralis.core.designsystem.component.GlassLayers
import com.ignitrondev.auralis.core.designsystem.component.GlassSegmentedControl
import com.ignitrondev.auralis.core.designsystem.component.GlassSlider
import com.ignitrondev.auralis.core.designsystem.component.GlassStyle
import com.ignitrondev.auralis.core.designsystem.component.GlassSurface
import com.ignitrondev.auralis.core.designsystem.component.GlowingArtwork
import com.ignitrondev.auralis.core.designsystem.icon.AuralisIcons
import com.ignitrondev.auralis.core.designsystem.theme.AuralisMotion
import com.ignitrondev.auralis.core.designsystem.theme.AuralisTheme
import com.ignitrondev.auralis.core.share.ShareCard
import com.ignitrondev.auralis.core.share.ShareSheet
import com.ignitrondev.auralis.core.share.R as ShareR
import com.ignitrondev.auralis.core.ui.MessageState
import com.ignitrondev.auralis.core.ui.formatDuration
import com.ignitrondev.auralis.domain.model.MusicTrack
import com.ignitrondev.auralis.domain.player.PlayerState
import com.ignitrondev.auralis.domain.player.RepeatMode
import com.ignitrondev.auralis.domain.auth.AuthState
import com.ignitrondev.auralis.domain.model.MusicPlaylist
import com.ignitrondev.auralis.domain.repository.CatalogException
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.ui.text.intl.Locale

/**
 * Now Playing (spec section 9). The cover, zoomed and blurred, is the background of the whole
 * screen. Under a small cover the lyrics show live; tapping them opens them full screen. One glass
 * panel holds the title, the progress and the controls.
 *
 * The lyrics and the full screen are one layout that changes shape: the cover shrinks away, the
 * lyrics grow to fill the screen, and the panel folds down to the progress and three buttons. It
 * is animated with springs and runs in reverse when the lyrics are closed. Songs without lyrics
 * keep the large cover.
 *
 * The app shell opens it from the mini player and knows nothing about the layout: it passes the
 * modifiers that animate that transition.
 *
 * @param modifier The whole screen; the shell grows it out of the mini player.
 * @param artworkModifier The cover, which moves from the mini player into place.
 * @param revealModifier The panel, which appears after the cover.
 */
@Composable
fun NowPlayingScreen(
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier,
    artworkModifier: Modifier = Modifier,
    revealModifier: Modifier = Modifier,
    viewModel: NowPlayingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val like by viewModel.like.collectAsStateWithLifecycle()
    val lyricsState by viewModel.lyrics.collectAsStateWithLifecycle()
    // The account may have changed since the screen was last open (another device, another app).
    LaunchedEffect(Unit) { viewModel.refreshLike() }
    val track = state.currentTrack
    if (track == null) {
        MessageState(stringResource(R.string.feature_player_nothing))
        return
    }
    val motion = AuralisTheme.motion
    val spacing = AuralisTheme.spacing
    val lyrics = (lyricsState as? LyricsUiState.Shown)?.lyrics

    val account by viewModel.account.collectAsStateWithLifecycle()
    var choosingPlaylist by remember(track.id, account) { mutableStateOf(false) }
    if (choosingPlaylist && account is AuthState.SignedIn) {
        key(track.id, account) {
            PlaylistPicker(track.id, viewModel, onDismiss = { choosingPlaylist = false })
        }
    }

    var sharing by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    if (showQueue) {
        PlayQueueSheet(
            state = state,
            onSkipTo = { idx ->
                viewModel.skipTo(idx)
                showQueue = false
            },
            onTogglePlayPause = viewModel::togglePlayPause,
            onToggleShuffle = viewModel::toggleShuffle,
            onCycleRepeat = viewModel::cycleRepeat,
            onDismiss = { showQueue = false },
        )
    }
    if (showEqualizer) {
        EqualizerSheet(onDismiss = { showEqualizer = false })
    }
    if (sharing) {
        val kind = stringResource(if (track.isVideo) ShareR.string.core_share_kind_video else ShareR.string.core_share_kind_song)
        ShareSheet(
            card = ShareCard(
                title = track.title,
                subtitle = listOf(kind, track.artistNames).filter { it.isNotBlank() }.joinToString(" • "),
                artworkUri = track.artworkUri,
                link = viewModel.shareLink(track),
            ),
            onDismiss = { sharing = false },
        )
    }

    var expanded by rememberSaveable { mutableStateOf(false) }
    // A song without lyrics has nothing to show full screen.
    LaunchedEffect(lyrics == null) { if (lyrics == null) expanded = false }
    // Registered after the shell's handler, so it is asked first: Back closes the lyrics, not the player.
    BackHandler(enabled = expanded) { expanded = false }
    // How far the lyrics are open (0 live, 1 full screen) and how much the screen has become a
    // lyrics screen at all (0 large cover, 1 small cover with lyrics). Springs, so they can be
    // interrupted and reversed; with reduced motion they jump.
    //
    // Neither value is read while composing. They are read where things are measured or drawn, so
    // a frame of the animation re-draws layers instead of recomposing and laying out the screen;
    // that is what keeps the morph at the display's frame rate.
    // A soft spring with no bounce: the morph is a large move and reads as smooth when it eases.
    val morph: FiniteAnimationSpec<Float> = if (motion.reducedMotion) snap() else spring(dampingRatio = 1f, stiffness = MORPH_STIFFNESS)
    val expandState = animateFloatAsState(if (expanded) 1f else 0f, morph, label = "lyrics expand")
    val lyricsModeState = animateFloatAsState(if (lyrics != null) 1f else 0f, motion.standard(), label = "lyrics mode")
    // The springs overshoot a little; sizes derived from them must never go negative.
    val expand = remember { { expandState.value.coerceIn(0f, 1f) } }
    val lyricsMode = remember { { lyricsModeState.value.coerceIn(0f, 1f) } }
    // The two headers are only in the tree while they can be seen.
    val showTopBar by remember { derivedStateOf { expand() < 0.999f } }
    val showLyricsHeader by remember { derivedStateOf { expand() > 0.001f } }

    val density = LocalDensity.current
    val failed = lyricsState is LyricsUiState.Failed
    val liveBandPx = with(density) { (CoverSize + spacing.xl + spacing.lg).toPx() }
    val coverGapPx = with(density) { spacing.xl.toPx() }
    val retryPx = if (failed) with(density) { RetryRowHeight.toPx() } else 0f
    // The panel floats over the bottom of the stage; this is the room it takes, margins included.
    var panelHeightPx by remember { mutableIntStateOf(0) }
    val panelMarginPx = with(density) { (spacing.md + spacing.lg).toPx() }
    val panelRoom = remember(panelMarginPx) { { panelHeightPx + panelMarginPx } }
    // The cover's band: everything above the panel for a song without lyrics, a small cover when
    // there are lyrics.
    val coverBand: (Int) -> Int = { stageHeight ->
        lerp(stageHeight - panelRoom() - retryPx, liveBandPx, lyricsMode()).roundToInt().coerceAtLeast(0)
    }

    GlassLayers(
        modifier = modifier.fillMaxSize(),
        overlay = {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars)
                    .padding(horizontal = spacing.screenGutter),
            ) {
                // The top bar and the lyrics header share one row and cross-fade.
                Box(modifier = Modifier.fillMaxWidth().height(HeaderHeight)) {
                    if (showTopBar) {
                        TopBar(
                            onCollapse = onCollapse,
                            like = like,
                            onAddToPlaylist = if (account is AuthState.SignedIn) ({ choosingPlaylist = true }) else null,
                            onToggleLike = viewModel::toggleLike,
                            onShare = { sharing = true },
                            modifier = Modifier.graphicsLayer { alpha = 1f - expand() },
                        )
                    }
                    if (showLyricsHeader) {
                        LyricsHeader(
                            track = track,
                            expanded = expanded,
                            onToggleMode = { expanded = it },
                            onClose = { expanded = false },
                            modifier = Modifier.graphicsLayer { alpha = expand() },
                        )
                    }
                }
                // The stage. Its size never changes: the lyrics fill all of it, the cover sits over
                // its top and the panel over its bottom. Opening the lyrics moves and fades those
                // layers; nothing is measured again.
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    var stageHeightPx by remember { mutableIntStateOf(0) }
                    if (lyrics != null) {
                        LyricsStage(
                            lyrics = lyrics,
                            positionMs = state.positionMs,
                            isPlaying = state.isPlaying,
                            expand = expand,
                            expanded = expanded,
                            topInset = liveBandPx,
                            bottomInset = panelRoom,
                            onSeek = viewModel::seekTo,
                            onExpand = { expanded = true },
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = lyricsMode() },
                        )
                    }
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .layout { measurable, constraints ->
                                stageHeightPx = constraints.maxHeight
                                val band = coverBand(constraints.maxHeight)
                                // The cover sits a little lower when there are lyrics under it.
                                val gap = (coverGapPx * lyricsMode()).roundToInt().coerceAtMost(band)
                                val placeable = measurable.measure(constraints.copy(minHeight = band - gap, maxHeight = band - gap))
                                layout(placeable.width, band) { placeable.place(0, gap) }
                            }
                            // Full-screen lyrics: the cover shrinks away upwards.
                            .graphicsLayer {
                                val open = expand()
                                alpha = 1f - open
                                scaleX = lerp(1f, COVER_GONE_SCALE, open)
                                scaleY = scaleX
                                translationY = -size.height * COVER_GONE_SHIFT * open
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        val side = minOf(maxWidth * 0.86f, maxHeight - spacing.sm, 420.dp)
                        if (side > spacing.sm) {
                            GlowingArtwork(
                                uri = track.artworkUri,
                                contentDescription = stringResource(R.string.feature_player_artwork),
                                shape = AuralisTheme.shapes.large,
                                modifier = artworkModifier.size(side),
                            )
                        }
                    }
                    if (lyrics == null && failed) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(RetryRowHeight)
                                .offset { IntOffset(0, coverBand(stageHeightPx)) },
                            contentAlignment = Alignment.Center,
                        ) {
                            GlassButton(
                                text = stringResource(R.string.feature_player_lyrics_failed_retry),
                                icon = AuralisIcons.Retry,
                                onClick = viewModel::retryLyrics,
                            )
                        }
                    }
                    Box(
                        modifier = revealModifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = spacing.lg)
                            .onSizeChanged { panelHeightPx = it.height },
                    ) {
                        PlayerPanel(
                            track = track,
                            state = state,
                            like = like,
                            expanded = expanded,
                            hasLyrics = lyrics != null,
                            onOpenLyrics = { if (lyrics != null) expanded = !expanded },
                            onOpenEqualizer = { showEqualizer = true },
                            onOpenQueue = { showQueue = true },
                            viewModel = viewModel,
                        )
                    }
                }
            }
        },
    ) {
        AmbientBackdrop(uri = track.artworkUri, vivid = true)
    }
}

@Composable
private fun PlaylistPicker(trackId: String, viewModel: NowPlayingViewModel, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val spacing = AuralisTheme.spacing
    val colors = AuralisTheme.colors
    var choices by remember { mutableStateOf<List<MusicPlaylist>?>(null) }
    var failure by remember { mutableStateOf(false) }
    var savingId by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    val saving = savingId != null

    LaunchedEffect(attempt) {
        failure = false
        try {
            choices = viewModel.editablePlaylists()
        } catch (_: CatalogException) {
            failure = true
        }
    }

    Dialog(
        onDismissRequest = { if (!saving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BackHandler(enabled = !saving, onBack = onDismiss)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (!saving) onDismiss() },
                ),
            contentAlignment = Alignment.BottomCenter,
        ) {
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.md, vertical = spacing.md)
                    .navigationBarsPadding()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                shape = AuralisTheme.shapes.extraLarge,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(spacing.xl),
                    verticalArrangement = Arrangement.spacedBy(spacing.md),
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(36.dp)
                            .height(4.dp)
                            .clip(AuralisTheme.shapes.capsule)
                            .background(colors.borderSubtle),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.feature_player_add_playlist),
                            style = AuralisTheme.typography.sectionTitle,
                            color = colors.contentPrimary,
                        )
                        GlassIconButton(
                            icon = AuralisIcons.Close,
                            contentDescription = stringResource(android.R.string.cancel),
                            onClick = onDismiss,
                            enabled = !saving,
                            size = 40.dp,
                        )
                    }
                    when {
                        failure && choices == null -> {
                            Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
                                Text(
                                    text = stringResource(R.string.feature_player_playlist_failed),
                                    style = AuralisTheme.typography.body,
                                    color = colors.contentSecondary,
                                )
                                GlassButton(
                                    text = stringResource(R.string.feature_player_lyrics_retry),
                                    icon = AuralisIcons.Retry,
                                    onClick = { attempt++ },
                                )
                            }
                        }
                        choices == null -> {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = spacing.lg),
                                horizontalArrangement = Arrangement.spacedBy(spacing.md),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CircularProgressIndicator(
                                    color = colors.contentSecondary,
                                    trackColor = colors.selection,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = stringResource(R.string.feature_player_loading_playlists),
                                    style = AuralisTheme.typography.body,
                                    color = colors.contentSecondary,
                                )
                            }
                        }
                        choices?.isEmpty() == true -> {
                            Text(
                                text = stringResource(R.string.feature_player_no_playlists),
                                style = AuralisTheme.typography.body,
                                color = colors.contentSecondary,
                                modifier = Modifier.padding(vertical = spacing.md),
                            )
                        }
                        else -> {
                            if (failure) {
                                Text(
                                    text = stringResource(R.string.feature_player_playlist_failed),
                                    style = AuralisTheme.typography.bodySmall,
                                    color = colors.contentSecondary,
                                )
                            }
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                                verticalArrangement = Arrangement.spacedBy(spacing.sm),
                            ) {
                                items(choices.orEmpty(), key = { it.id }) { playlist ->
                                    val isRowSaving = savingId == playlist.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(AuralisTheme.shapes.large)
                                            .background(colors.selection)
                                            .border(1.dp, colors.borderSubtle, AuralisTheme.shapes.large)
                                            .clickable(enabled = !saving) {
                                                savingId = playlist.id
                                                failure = false
                                                scope.launch {
                                                    try {
                                                        viewModel.addTrackToPlaylist(playlist.id, trackId)
                                                        onDismiss()
                                                    } catch (_: CatalogException) {
                                                        failure = true
                                                    } finally {
                                                        savingId = null
                                                    }
                                                }
                                            }
                                            .padding(spacing.sm + spacing.xxs),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(spacing.md),
                                    ) {
                                        Artwork(
                                            uri = playlist.artworkUri,
                                            contentDescription = null,
                                            shape = AuralisTheme.shapes.small,
                                            modifier = Modifier.size(44.dp),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = playlist.title,
                                                style = AuralisTheme.typography.itemTitle,
                                                color = colors.contentPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            playlist.author?.let { author ->
                                                if (author.isNotBlank()) {
                                                    Text(
                                                        text = author,
                                                        style = AuralisTheme.typography.itemSubtitle,
                                                        color = colors.contentSecondary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                        if (isRowSaving) {
                                            CircularProgressIndicator(
                                                color = colors.contentPrimary,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        } else {
                                            Icon(
                                                imageVector = AuralisIcons.Add,
                                                contentDescription = null,
                                                tint = colors.contentSecondary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBar(
    onCollapse: () -> Unit,
    like: LikeUiState,
    onAddToPlaylist: (() -> Unit)?,
    onToggleLike: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        GlassIconButton(
            icon = AuralisIcons.Collapse,
            contentDescription = stringResource(R.string.feature_player_collapse),
            onClick = onCollapse,
        )
        Text(
            text = stringResource(R.string.feature_player_now_playing).toUpperCase(Locale.current),
            style = AuralisTheme.typography.labelSmall,
            color = AuralisTheme.colors.contentSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = AuralisTheme.spacing.sm),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(AuralisTheme.spacing.sm),
        ) {
            GlassIconButton(
                icon = AuralisIcons.Share,
                contentDescription = stringResource(R.string.feature_player_share),
                onClick = onShare,
            )
            if (onAddToPlaylist != null) {
                GlassIconButton(
                    icon = AuralisIcons.Add,
                    contentDescription = stringResource(R.string.feature_player_add_playlist),
                    onClick = onAddToPlaylist,
                )
            }
            if (like.visible) {
                val liked = like.liked == true
                // Liked is shown by shape (filled or outline), never by colour (spec 8.2.1).
                GlassIconButton(
                    icon = if (like.liked == null) AuralisIcons.Retry else if (liked) AuralisIcons.Liked else AuralisIcons.NotLiked,
                    contentDescription = stringResource(if (like.liked == null) R.string.feature_player_like_retry else if (liked) R.string.feature_player_unlike else R.string.feature_player_like),
                    onClick = onToggleLike,
                    enabled = !like.pending,
                )
            }
        }
    }
}

@Composable
private fun LyricsHeader(
    track: MusicTrack,
    expanded: Boolean,
    onToggleMode: (Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = AuralisTheme.spacing
    val songLabel = stringResource(R.string.feature_player_tab_song)
    val lyricsLabel = stringResource(R.string.feature_player_tab_lyrics)
    Row(
        modifier = modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        GlassIconButton(
            icon = AuralisIcons.Back,
            contentDescription = stringResource(R.string.feature_player_close_lyrics),
            onClick = onClose,
            style = GlassStyle.Floating,
        )
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            GlassSegmentedControl(
                options = listOf(false, true),
                selected = expanded,
                labelOf = { isLyrics -> if (isLyrics) lyricsLabel else songLabel },
                onSelect = onToggleMode,
            )
        }
        Artwork(uri = track.artworkUri, contentDescription = null, shape = AuralisTheme.shapes.small, modifier = Modifier.size(HeaderCoverSize))
    }
}

@Composable
private fun PlayerPanel(
    track: MusicTrack,
    state: PlayerState,
    like: LikeUiState,
    expanded: Boolean,
    hasLyrics: Boolean,
    onOpenLyrics: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenQueue: () -> Unit,
    viewModel: NowPlayingViewModel,
) {
    val motion = AuralisTheme.motion
    val spacing = AuralisTheme.spacing
    val adaptive = AuralisTheme.adaptive
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val duration = state.durationMs.coerceAtLeast(0)
    val fraction = dragFraction ?: if (duration > 0) state.positionMs.toFloat() / duration else 0f
    val resize: FiniteAnimationSpec<IntSize> = if (motion.reducedMotion) snap() else spring(dampingRatio = 1f, stiffness = MORPH_STIFFNESS)
    val enter = fadeIn(tween(AuralisMotion.DURATION_MEDIUM_MS))
    val exit = fadeOut(tween(AuralisMotion.DURATION_MEDIUM_MS))
    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = AuralisTheme.shapes.extraLarge,
        style = GlassStyle.Adaptive,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = spacing.xl, vertical = spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.sm),
        ) {
            AnimatedVisibility(
                visible = !expanded,
                enter = enter + expandVertically(resize),
                exit = exit + shrinkVertically(resize),
            ) {
                Column(modifier = Modifier.padding(bottom = spacing.sm)) {
                    Text(
                        text = track.title,
                        style = AuralisTheme.typography.nowPlayingTitle,
                        color = AuralisTheme.colors.contentPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = track.artistNames,
                        style = AuralisTheme.typography.body,
                        color = AuralisTheme.colors.contentSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = spacing.xs),
                    )
                    if (like.failed) {
                        Text(
                            text = stringResource(R.string.feature_player_like_failed),
                            style = AuralisTheme.typography.bodySmall,
                            color = AuralisTheme.colors.contentSecondary,
                            modifier = Modifier.padding(top = spacing.xs),
                        )
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                Text(
                    text = formatDuration((fraction * duration).toLong()),
                    style = AuralisTheme.typography.timestamp,
                    color = AuralisTheme.colors.contentPrimary,
                )
                GlassSlider(
                    value = fraction,
                    onValueChange = { dragFraction = it },
                    onValueChangeFinished = {
                        dragFraction?.let { viewModel.seekTo((it * duration).toLong()) }
                        dragFraction = null
                    },
                    contentDescription = stringResource(R.string.feature_player_seek),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (duration > 0) formatDuration(duration) else "--:--",
                    style = AuralisTheme.typography.timestamp,
                    color = AuralisTheme.colors.contentPrimary,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Shuffle and repeat fold away with the lyrics full screen, and the row re-centres.
                AnimatedVisibility(
                    visible = !expanded,
                    enter = enter + expandHorizontally(resize),
                    exit = exit + shrinkHorizontally(resize),
                ) {
                    TransportButton(
                        icon = AuralisIcons.Shuffle,
                        contentDescription = stringResource(R.string.feature_player_shuffle),
                        onClick = viewModel::toggleShuffle,
                        selected = state.shuffleEnabled,
                    )
                }
                TransportButton(
                    icon = AuralisIcons.SkipPrevious,
                    contentDescription = stringResource(R.string.feature_player_previous),
                    onClick = viewModel::previous,
                    size = 56.dp,
                    iconSize = 34.dp,
                )
                TransportButton(
                    icon = if (state.isPlaying) AuralisIcons.Pause else AuralisIcons.Play,
                    contentDescription = stringResource(if (state.isPlaying) R.string.feature_player_pause else R.string.feature_player_play),
                    onClick = viewModel::togglePlayPause,
                    size = 72.dp,
                    iconSize = 44.dp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    adaptive.vibrant.copy(alpha = 0.72f),
                                    adaptive.dominant.copy(alpha = 0.56f),
                                ),
                            ),
                        )
                        .border(
                            width = 1.5.dp,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    adaptive.glassHighlight.copy(alpha = 0.85f),
                                    adaptive.vibrant.copy(alpha = 0.35f),
                                ),
                            ),
                            shape = CircleShape,
                        ),
                )
                TransportButton(
                    icon = AuralisIcons.SkipNext,
                    contentDescription = stringResource(R.string.feature_player_next),
                    onClick = viewModel::next,
                    enabled = state.currentIndex < state.queue.lastIndex || state.repeatMode != RepeatMode.OFF,
                    size = 56.dp,
                    iconSize = 34.dp,
                )
                AnimatedVisibility(
                    visible = !expanded,
                    enter = enter + expandHorizontally(resize),
                    exit = exit + shrinkHorizontally(resize),
                ) {
                    TransportButton(
                        icon = if (state.repeatMode == RepeatMode.ONE) AuralisIcons.RepeatOne else AuralisIcons.Repeat,
                        contentDescription = stringResource(
                            when (state.repeatMode) {
                                RepeatMode.OFF -> R.string.feature_player_repeat_off
                                RepeatMode.ALL -> R.string.feature_player_repeat_all
                                RepeatMode.ONE -> R.string.feature_player_repeat_one
                            },
                        ),
                        onClick = viewModel::cycleRepeat,
                        selected = state.repeatMode != RepeatMode.OFF,
                    )
                }
            }
            val outputRoute = rememberAudioOutputRoute()
            val context = LocalContext.current
            AnimatedVisibility(
                visible = !expanded,
                enter = enter + expandVertically(resize),
                exit = exit + shrinkVertically(resize),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TransportButton(
                        icon = AuralisIcons.Lyrics,
                        contentDescription = stringResource(R.string.feature_player_open_lyrics),
                        onClick = onOpenLyrics,
                        enabled = hasLyrics,
                        size = 40.dp,
                        iconSize = 20.dp,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                    ) {
                        AudioOutputBadge(
                            route = outputRoute,
                            onClick = { openAudioOutputSettings(context) },
                        )
                        TransportButton(
                            icon = AuralisIcons.Settings,
                            contentDescription = stringResource(R.string.feature_player_equalizer),
                            onClick = onOpenEqualizer,
                            size = 38.dp,
                            iconSize = 18.dp,
                        )
                    }
                    TransportButton(
                        icon = AuralisIcons.Library,
                        contentDescription = stringResource(R.string.feature_player_queue),
                        onClick = onOpenQueue,
                        size = 40.dp,
                        iconSize = 20.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioOutputBadge(
    route: AudioOutputRoute,
    onClick: () -> Unit,
) {
    val colors = AuralisTheme.colors
    val spacing = AuralisTheme.spacing
    val icon = when (route.kind) {
        AudioOutputKind.Bluetooth -> AuralisIcons.BluetoothAudio
        AudioOutputKind.WiredHeadphones, AudioOutputKind.Usb -> AuralisIcons.Headphones
        AudioOutputKind.Speaker -> AuralisIcons.Speaker
    }
    val label = route.name ?: stringResource(
        when (route.kind) {
            AudioOutputKind.Bluetooth -> R.string.feature_player_output_bluetooth
            AudioOutputKind.WiredHeadphones -> R.string.feature_player_output_headphones
            AudioOutputKind.Usb -> R.string.feature_player_output_usb
            AudioOutputKind.Speaker -> R.string.feature_player_output_speaker
        },
    )
    Row(
        modifier = Modifier
            .clip(AuralisTheme.shapes.capsule)
            .background(colors.selection)
            .border(1.dp, colors.borderSubtle, AuralisTheme.shapes.capsule)
            .clickable(onClick = onClick)
            .padding(horizontal = spacing.md, vertical = spacing.xs + spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.xs + spacing.xxs),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (route.kind == AudioOutputKind.Speaker) colors.contentPrimary else AuralisTheme.adaptive.vibrant,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            style = AuralisTheme.typography.labelSmall,
            color = colors.contentSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
@Composable
private fun TransportButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    size: androidx.compose.ui.unit.Dp = 48.dp,
    iconSize: androidx.compose.ui.unit.Dp = 26.dp,
) {
    val colors = AuralisTheme.colors
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .then(if (selected) Modifier.background(colors.selection) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = contentDescription, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) colors.contentPrimary else colors.contentDisabled,
            modifier = Modifier.size(iconSize),
        )
    }
}

private val HeaderHeight = 56.dp
private val CoverSize = 150.dp
private val HeaderCoverSize = 44.dp
private val RetryRowHeight = 56.dp
// About 0.45 s to settle.
private const val MORPH_STIFFNESS = 210f
private const val COVER_GONE_SCALE = 0.72f
private const val COVER_GONE_SHIFT = 0.3f
