package com.ignitrondev.auralis.feature.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ignitrondev.auralis.core.designsystem.component.Artwork
import com.ignitrondev.auralis.core.designsystem.component.GlassIconButton
import com.ignitrondev.auralis.core.designsystem.component.GlassLayers
import com.ignitrondev.auralis.core.designsystem.component.GlassMiniPlayer
import com.ignitrondev.auralis.core.designsystem.component.GlassStyle
import com.ignitrondev.auralis.core.designsystem.component.GlassSurface
import com.ignitrondev.auralis.core.designsystem.component.OrbitersAtmosphere
import com.ignitrondev.auralis.core.designsystem.icon.AuralisIcons
import com.ignitrondev.auralis.core.designsystem.theme.AuralisTheme
import com.ignitrondev.auralis.domain.player.PlayerState
import com.ignitrondev.auralis.domain.player.RepeatMode

@Composable
internal fun PlayQueueSheet(
    state: PlayerState,
    onSkipTo: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = AuralisTheme.spacing
    val colors = AuralisTheme.colors
    val adaptive = AuralisTheme.adaptive
    val currentTrack = state.currentTrack
    val upNext = if (state.currentIndex in state.queue.indices) {
        state.queue.drop(state.currentIndex + 1).mapIndexed { offset, track ->
            (state.currentIndex + 1 + offset) to track
        }
    } else {
        emptyList()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BackHandler(onBack = onDismiss)
        GlassLayers(
            modifier = Modifier.fillMaxSize(),
            overlay = {
                if (currentTrack != null) {
                    GlassMiniPlayer(
                        title = currentTrack.title,
                        artist = currentTrack.artistNames.ifBlank { null },
                        isPlaying = state.isPlaying,
                        progress = {
                            val dur = state.durationMs
                            if (dur > 0) state.positionMs.toFloat() / dur else 0f
                        },
                        onPlayPauseClick = onTogglePlayPause,
                        onClick = onDismiss,
                        artwork = {
                            Artwork(
                                uri = currentTrack.artworkUri,
                                contentDescription = null,
                                shape = AuralisTheme.shapes.small,
                            )
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = spacing.lg, vertical = spacing.md),
                    )
                }
            },
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                OrbitersAtmosphere(intensity = 1.15f)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.systemBars)
                        .padding(horizontal = spacing.screenGutter),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    ) {
                        GlassIconButton(
                            icon = AuralisIcons.Close,
                            contentDescription = stringResource(R.string.feature_player_collapse),
                            onClick = onDismiss,
                            style = GlassStyle.Floating,
                        )
                        Text(
                            text = stringResource(R.string.feature_player_queue),
                            style = AuralisTheme.typography.sectionTitle,
                            color = colors.contentPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        GlassIconButton(
                            icon = if (state.repeatMode == RepeatMode.ONE) AuralisIcons.RepeatOne else AuralisIcons.Repeat,
                            contentDescription = stringResource(R.string.feature_player_repeat_all),
                            onClick = onCycleRepeat,
                            style = if (state.repeatMode != RepeatMode.OFF) GlassStyle.Adaptive else GlassStyle.Floating,
                        )
                        GlassIconButton(
                            icon = AuralisIcons.Shuffle,
                            contentDescription = stringResource(R.string.feature_player_shuffle),
                            onClick = onToggleShuffle,
                            style = if (state.shuffleEnabled) GlassStyle.Adaptive else GlassStyle.Floating,
                        )
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = spacing.md, bottom = 104.dp),
                        verticalArrangement = Arrangement.spacedBy(spacing.sm),
                    ) {
                        if (currentTrack != null) {
                            item(key = "playing-now-header") {
                                Text(
                                    text = stringResource(R.string.feature_player_queue_playing_now),
                                    style = AuralisTheme.typography.labelSmall,
                                    color = colors.contentSecondary,
                                    modifier = Modifier.padding(bottom = spacing.xs),
                                )
                            }
                            item(key = "playing-now-card") {
                                GlassSurface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = AuralisTheme.shapes.extraLarge,
                                    style = GlassStyle.Adaptive,
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(spacing.md),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(spacing.md),
                                    ) {
                                        Artwork(
                                            uri = currentTrack.artworkUri,
                                            contentDescription = null,
                                            shape = AuralisTheme.shapes.small,
                                            modifier = Modifier.size(48.dp),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = currentTrack.title,
                                                style = AuralisTheme.typography.itemTitle,
                                                color = colors.contentPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (currentTrack.artistNames.isNotBlank()) {
                                                Text(
                                                    text = currentTrack.artistNames,
                                                    style = AuralisTheme.typography.itemSubtitle,
                                                    color = colors.contentSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            verticalAlignment = Alignment.Bottom,
                                            modifier = Modifier.height(18.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(3.dp)
                                                    .height(10.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(adaptive.glassHighlight),
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .width(3.dp)
                                                    .height(18.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(adaptive.vibrant),
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .width(3.dp)
                                                    .height(13.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(adaptive.glassHighlight),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (upNext.isNotEmpty()) {
                            item(key = "up-next-header") {
                                Text(
                                    text = stringResource(R.string.feature_player_queue_up_next, upNext.size),
                                    style = AuralisTheme.typography.labelSmall,
                                    color = colors.contentSecondary,
                                    modifier = Modifier.padding(top = spacing.md, bottom = spacing.xs),
                                )
                            }
                            itemsIndexed(upNext, key = { idx, (queueIdx, track) -> "$queueIdx:${track.id}:$idx" }) { _, (queueIdx, track) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(AuralisTheme.shapes.large)
                                        .clickable { onSkipTo(queueIdx) }
                                        .padding(vertical = spacing.xs + spacing.xxs, horizontal = spacing.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(spacing.md),
                                ) {
                                    Artwork(
                                        uri = track.artworkUri,
                                        contentDescription = null,
                                        shape = AuralisTheme.shapes.small,
                                        modifier = Modifier.size(46.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = track.title,
                                            style = AuralisTheme.typography.itemTitle,
                                            color = colors.contentPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (track.artistNames.isNotBlank()) {
                                            Text(
                                                text = track.artistNames,
                                                style = AuralisTheme.typography.itemSubtitle,
                                                color = colors.contentSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = AuralisIcons.Library,
                                        contentDescription = null,
                                        tint = colors.contentTertiary,
                                        modifier = Modifier.size(18.dp),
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
