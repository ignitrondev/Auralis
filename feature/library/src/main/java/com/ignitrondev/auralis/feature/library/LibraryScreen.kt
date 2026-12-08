/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.auralis.feature.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignitrondev.auralis.core.designsystem.component.GlassButton
import com.ignitrondev.auralis.core.designsystem.component.GlassCard
import com.ignitrondev.auralis.core.designsystem.component.GlassIconButton
import com.ignitrondev.auralis.core.designsystem.component.GlassSegmentedControl
import com.ignitrondev.auralis.core.designsystem.component.GlassStyle
import com.ignitrondev.auralis.core.designsystem.component.GlassSurface
import com.ignitrondev.auralis.core.designsystem.component.LocalBottomChromePadding
import com.ignitrondev.auralis.core.designsystem.icon.AuralisIcons
import com.ignitrondev.auralis.core.designsystem.theme.AuralisTheme
import com.ignitrondev.auralis.core.ui.CatalogActions
import com.ignitrondev.auralis.core.ui.CatalogRow
import com.ignitrondev.auralis.core.ui.CatalogUiState
import com.ignitrondev.auralis.core.ui.ErrorState
import com.ignitrondev.auralis.core.ui.LoadingState
import com.ignitrondev.auralis.core.ui.MessageState
import com.ignitrondev.auralis.core.ui.SectionCarousel
import com.ignitrondev.auralis.core.ui.SectionTitle
import com.ignitrondev.auralis.domain.model.AlbumRef
import com.ignitrondev.auralis.domain.model.ArtistRef
import com.ignitrondev.auralis.domain.model.CatalogSection
import com.ignitrondev.auralis.domain.model.HistorySection
import com.ignitrondev.auralis.domain.model.LibraryCollection
import com.ignitrondev.auralis.domain.model.ListeningHistory
import com.ignitrondev.auralis.domain.model.ListeningStreak
import com.ignitrondev.auralis.domain.model.MusicAlbum
import com.ignitrondev.auralis.domain.model.MusicPlaylist
import com.ignitrondev.auralis.domain.model.MusicTrack
import com.ignitrondev.auralis.domain.repository.CatalogException
import com.ignitrondev.auralis.domain.repository.LibraryRepository

@Composable
fun LibraryDestination(
    actions: CatalogActions,
    onSignIn: () -> Unit,
    onOpenCollection: (LibraryCollection) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = hiltViewModel(),
    achievements: AchievementsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val streak by achievements.streak.collectAsStateWithLifecycle()
    LibraryScreen(
        streak = streak,
        state = state,
        actions = actions,
        onSignIn = onSignIn,
        onRetry = viewModel::retry,
        onOpenCollection = onOpenCollection,
        modifier = modifier,
    )
}

@Composable
fun LibraryScreen(
    state: CatalogUiState<LibraryContent>,
    actions: CatalogActions,
    onSignIn: () -> Unit,
    onRetry: () -> Unit,
    onOpenCollection: (LibraryCollection) -> Unit,
    modifier: Modifier = Modifier,
    streak: ListeningStreak = ListeningStreak(),
) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Column(modifier = modifier.fillMaxSize().padding(top = top + AuralisTheme.spacing.xl)) {
        Text(
            text = stringResource(R.string.feature_library_title),
            style = AuralisTheme.typography.screenTitle,
            color = AuralisTheme.colors.contentPrimary,
            modifier = Modifier
                .padding(horizontal = AuralisTheme.spacing.screenGutter)
                .semantics { heading() },
        )
        Achievements(streak)
        when (state) {
            CatalogUiState.Loading -> LoadingState()
            is CatalogUiState.Error -> if (state.reason == CatalogException.Reason.SignInRequired) {
                MessageState(message = stringResource(R.string.feature_library_sign_in_message)) {
                    GlassButton(text = stringResource(R.string.feature_library_sign_in), onClick = onSignIn)
                }
            } else {
                ErrorState(state.reason, onRetry)
            }
            is CatalogUiState.Content -> LibraryContentList(content = state.data, actions = actions, onOpenCollection = onOpenCollection)
        }
    }
}

@Composable
private fun Achievements(streak: ListeningStreak) {
    var open by rememberSaveable { mutableStateOf(false) }
    val spacing = AuralisTheme.spacing
    val colors = AuralisTheme.colors
    val current = pluralStringResource(R.plurals.feature_library_streak, streak.current, streak.current)
    val best = pluralStringResource(R.plurals.feature_library_best_streak, streak.best, streak.best)

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = spacing.screenGutter)
            .padding(top = spacing.md, bottom = spacing.xs),
        onClick = { open = true },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.md),
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(AuralisTheme.shapes.capsule)
                            .background(if (streak.current > 0) AuralisTheme.adaptive.vibrant.copy(alpha = 0.28f) else colors.selection)
                            .border(
                                1.dp,
                                if (streak.current > 0) AuralisTheme.adaptive.glassHighlight.copy(alpha = 0.7f) else colors.borderSubtle,
                                AuralisTheme.shapes.capsule,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = AuralisIcons.Flame,
                            contentDescription = null,
                            tint = if (streak.current > 0) AuralisTheme.adaptive.vibrant else colors.contentSecondary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                        Text(
                            text = stringResource(R.string.feature_library_achievements),
                            style = AuralisTheme.typography.labelSmall,
                            color = colors.contentSecondary,
                        )
                        Text(
                            text = current,
                            style = AuralisTheme.typography.sectionTitle,
                            color = colors.contentPrimary,
                        )
                        Text(
                            text = best,
                            style = AuralisTheme.typography.bodySmall,
                            color = colors.contentTertiary,
                        )
                    }
                }
                Icon(
                    imageVector = AuralisIcons.Forward,
                    contentDescription = null,
                    tint = colors.contentSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                ListeningStreak.milestones.forEach { goal ->
                    val unlocked = streak.best >= goal
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(AuralisTheme.shapes.capsule)
                            .background(if (unlocked) colors.contentPrimary else colors.selection)
                            .border(
                                1.dp,
                                if (unlocked) colors.contentPrimary else colors.borderSubtle,
                                AuralisTheme.shapes.capsule,
                            )
                            .padding(vertical = spacing.xs + spacing.xxs, horizontal = spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        if (unlocked) {
                            Icon(
                                imageVector = AuralisIcons.Saved,
                                contentDescription = null,
                                tint = colors.background,
                                modifier = Modifier.size(12.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            text = "${goal}d",
                            style = AuralisTheme.typography.labelSmall,
                            color = if (unlocked) colors.background else colors.contentSecondary,
                        )
                    }
                }
            }
        }
    }

    if (open) {
        AchievementsSheet(streak = streak, current = current, best = best, onDismiss = { open = false })
    }
}

@Composable
private fun AchievementsSheet(
    streak: ListeningStreak,
    current: String,
    best: String,
    onDismiss: () -> Unit,
) {
    val spacing = AuralisTheme.spacing
    val colors = AuralisTheme.colors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BackHandler(onBack = onDismiss)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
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
                        .verticalScroll(rememberScrollState())
                        .padding(spacing.xl),
                    verticalArrangement = Arrangement.spacedBy(spacing.lg),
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                        ) {
                            Icon(
                                imageVector = AuralisIcons.Flame,
                                contentDescription = null,
                                tint = colors.contentPrimary,
                                modifier = Modifier.size(22.dp),
                            )
                            Text(
                                text = stringResource(R.string.feature_library_achievements),
                                style = AuralisTheme.typography.sectionTitle,
                                color = colors.contentPrimary,
                            )
                        }
                        GlassIconButton(
                            icon = AuralisIcons.Close,
                            contentDescription = stringResource(android.R.string.ok),
                            onClick = onDismiss,
                            size = 40.dp,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.md),
                    ) {
                        StreakStatTile(
                            value = current,
                            label = stringResource(R.string.feature_library_achievements),
                            modifier = Modifier.weight(1f),
                        )
                        StreakStatTile(
                            value = best,
                            label = "",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text(
                        text = stringResource(R.string.feature_library_streak_rule),
                        style = AuralisTheme.typography.bodySmall,
                        color = colors.contentSecondary,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        ListeningStreak.milestones.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                            ) {
                                pair.forEach { goal ->
                                    val unlocked = streak.best >= goal
                                    val label = pluralStringResource(R.plurals.feature_library_streak, goal, goal)
                                    val status = if (unlocked) {
                                        R.string.feature_library_badge_unlocked
                                    } else {
                                        R.string.feature_library_badge_locked
                                    }
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(AuralisTheme.shapes.large)
                                            .background(if (unlocked) colors.contentPrimary else colors.selection)
                                            .border(
                                                1.dp,
                                                if (unlocked) colors.contentPrimary else colors.borderSubtle,
                                                AuralisTheme.shapes.large,
                                            )
                                            .padding(spacing.md),
                                        verticalArrangement = Arrangement.spacedBy(spacing.xs),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                                        ) {
                                            if (unlocked) {
                                                Icon(
                                                    imageVector = AuralisIcons.Saved,
                                                    contentDescription = null,
                                                    tint = colors.background,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                            Text(
                                                text = label,
                                                style = AuralisTheme.typography.itemTitle,
                                                color = if (unlocked) colors.background else colors.contentPrimary,
                                            )
                                        }
                                        Text(
                                            text = stringResource(status, label),
                                            style = AuralisTheme.typography.labelSmall,
                                            color = if (unlocked) colors.background.copy(alpha = 0.78f) else colors.contentTertiary,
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

@Composable
private fun StreakStatTile(value: String, label: String, modifier: Modifier = Modifier) {
    val colors = AuralisTheme.colors
    Column(
        modifier = modifier
            .clip(AuralisTheme.shapes.large)
            .background(colors.selection)
            .border(1.dp, colors.borderSubtle, AuralisTheme.shapes.large)
            .padding(AuralisTheme.spacing.md),
        verticalArrangement = Arrangement.spacedBy(AuralisTheme.spacing.xxs),
    ) {
        Text(
            text = value,
            style = AuralisTheme.typography.itemTitle,
            color = colors.contentPrimary,
        )
        if (label.isNotBlank()) {
            Text(
                text = label,
                style = AuralisTheme.typography.labelSmall,
                color = colors.contentTertiary,
            )
        }
    }
}

private enum class LibraryFilter {
    All,
    Playlists,
    Albums,
    Artists,
}

@Composable
private fun LibraryContentList(content: LibraryContent, actions: CatalogActions, onOpenCollection: (LibraryCollection) -> Unit) {
    val spacing = AuralisTheme.spacing
    var filter by rememberSaveable { mutableStateOf(LibraryFilter.All) }
    val likedMusic = MusicPlaylist(
        id = LibraryRepository.LIKED_MUSIC_PLAYLIST_ID,
        sourceId = "youtube",
        title = stringResource(R.string.feature_library_liked_music),
        author = null,
        artworkUri = null,
    )
    val titles = LibraryCollection.entries.associateWith { stringResource(it.title) }
    val emptyHistory = stringResource(R.string.feature_library_history_empty)
    val visibleCollections = when (filter) {
        LibraryFilter.All -> LibraryCollection.entries
        LibraryFilter.Playlists -> listOf(LibraryCollection.PLAYLISTS)
        LibraryFilter.Albums -> listOf(LibraryCollection.ALBUMS)
        LibraryFilter.Artists -> listOf(LibraryCollection.ARTISTS)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        GlassSegmentedControl(
            options = LibraryFilter.entries,
            selected = filter,
            labelOf = { option ->
                when (option) {
                    LibraryFilter.All -> stringResource(R.string.feature_library_filter_all)
                    LibraryFilter.Playlists -> titles.getValue(LibraryCollection.PLAYLISTS)
                    LibraryFilter.Albums -> titles.getValue(LibraryCollection.ALBUMS)
                    LibraryFilter.Artists -> titles.getValue(LibraryCollection.ARTISTS)
                }
            },
            onSelect = { filter = it },
            modifier = Modifier
                .padding(horizontal = spacing.screenGutter)
                .padding(top = spacing.sm, bottom = spacing.xs),
        )
        LazyColumn(
            contentPadding = PaddingValues(top = spacing.md, bottom = LocalBottomChromePadding.current + spacing.xl),
        ) {
            if (filter == LibraryFilter.All) {
                item(key = "quick-tiles") {
                    LibraryQuickTileGrid(
                        likedTitle = likedMusic.title,
                        likedSubtitle = stringResource(R.string.feature_library_liked_music_subtitle),
                        playlistsTitle = titles.getValue(LibraryCollection.PLAYLISTS),
                        playlistsCount = content.items(LibraryCollection.PLAYLISTS).size,
                        albumsTitle = titles.getValue(LibraryCollection.ALBUMS),
                        albumsCount = content.items(LibraryCollection.ALBUMS).size,
                        artistsTitle = titles.getValue(LibraryCollection.ARTISTS),
                        artistsCount = content.items(LibraryCollection.ARTISTS).size,
                        onOpenLiked = { actions.onClick(likedMusic)?.invoke() },
                        onOpenCollection = onOpenCollection,
                    )
                }
            } else if (filter == LibraryFilter.Playlists) {
                item(key = "liked") {
                    CatalogRow(
                        item = likedMusic,
                        onClick = actions.onClick(likedMusic),
                        subtitle = stringResource(R.string.feature_library_liked_music_subtitle),
                        leadingIcon = AuralisIcons.Liked,
                    )
                }
            }
            visibleCollections.forEach { collection ->
                val items = content.items(collection)
                if (items.isNotEmpty()) {
                    item(key = collection.name) {
                        SectionCarousel(
                            section = CatalogSection(titles.getValue(collection), items),
                            actions = actions,
                            modifier = Modifier.padding(top = spacing.xl),
                            onSeeAll = { onOpenCollection(collection) },
                        )
                    }
                }
            }
            if (filter == LibraryFilter.All) {
                item(key = "history-heading") {
                    SectionTitle(
                        text = stringResource(R.string.feature_library_recently_played),
                        modifier = Modifier.padding(top = spacing.xl),
                    )
                }
                if (content.history.isEmpty) {
                    item(key = "history-empty") {
                        Text(
                            text = emptyHistory,
                            style = AuralisTheme.typography.body,
                            color = AuralisTheme.colors.contentSecondary,
                            modifier = Modifier.padding(horizontal = spacing.screenGutter, vertical = spacing.md),
                        )
                    }
                } else {
                    history(content.history, actions)
                }
            }
        }
    }
}

@Composable
private fun LibraryQuickTileGrid(
    likedTitle: String,
    likedSubtitle: String,
    playlistsTitle: String,
    playlistsCount: Int,
    albumsTitle: String,
    albumsCount: Int,
    artistsTitle: String,
    artistsCount: Int,
    onOpenLiked: () -> Unit,
    onOpenCollection: (LibraryCollection) -> Unit,
) {
    val spacing = AuralisTheme.spacing
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = spacing.screenGutter),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            LibraryGlassTile(
                icon = AuralisIcons.Liked,
                title = likedTitle,
                subtitle = likedSubtitle,
                onClick = onOpenLiked,
                modifier = Modifier.weight(1f),
            )
            LibraryGlassTile(
                icon = AuralisIcons.Library,
                title = playlistsTitle,
                subtitle = "$playlistsCount",
                onClick = { onOpenCollection(LibraryCollection.PLAYLISTS) },
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            LibraryGlassTile(
                icon = AuralisIcons.Album,
                title = albumsTitle,
                subtitle = "$albumsCount",
                onClick = { onOpenCollection(LibraryCollection.ALBUMS) },
                modifier = Modifier.weight(1f),
            )
            LibraryGlassTile(
                icon = AuralisIcons.Home,
                title = artistsTitle,
                subtitle = "$artistsCount",
                onClick = { onOpenCollection(LibraryCollection.ARTISTS) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun LibraryGlassTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = AuralisTheme.spacing
    val colors = AuralisTheme.colors
    val adaptive = AuralisTheme.adaptive
    GlassSurface(
        modifier = modifier
            .height(108.dp)
            .clickable(onClick = onClick),
        shape = AuralisTheme.shapes.extraLarge,
        style = GlassStyle.Adaptive,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(spacing.lg),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = adaptive.glassHighlight,
                modifier = Modifier.size(24.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = AuralisTheme.typography.itemTitle,
                    color = colors.contentPrimary,
                    maxLines = 1,
                )
                Text(
                    text = subtitle,
                    style = AuralisTheme.typography.labelSmall,
                    color = colors.contentSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun LazyListScope.history(history: ListeningHistory, actions: CatalogActions) {
    history.sections.forEachIndexed { sectionIndex, section ->
        section.title?.let { title ->
            // The period ("Today", "Last week") as a small label under the section heading.
            item(key = "title:$sectionIndex") {
                Text(
                    text = title,
                    style = AuralisTheme.typography.label,
                    color = AuralisTheme.colors.contentSecondary,
                    modifier = Modifier
                        .padding(horizontal = AuralisTheme.spacing.screenGutter)
                        .padding(top = AuralisTheme.spacing.lg, bottom = AuralisTheme.spacing.xs)
                        .semantics { heading() },
                )
            }
        }
        // The same track can appear in several periods, so keys include the position.
        itemsIndexed(section.tracks, key = { index, track -> "$sectionIndex:$index:${track.id}" }) { _, track ->
            // Tapping plays the rest of that period as the queue.
            CatalogRow(item = track, onClick = actions.onClick(track, section.tracks))
        }
    }
}

@Preview
@Composable
private fun LibraryScreenPreview() {
    val track = MusicTrack("1", "youtube", "Teh Hijau", listOf(ArtistRef(null, "Tulus")), AlbumRef(null, "Manusia"), 212_000, null)
    val album = MusicAlbum("MPRE1", "youtube", "Manusia", listOf(ArtistRef(null, "Tulus")), "2022", null)
    AuralisTheme {
        LibraryScreen(
            state = CatalogUiState.Content(
                LibraryContent(
                    mapOf(LibraryCollection.ALBUMS to listOf(album)),
                    ListeningHistory(listOf(HistorySection("Today", listOf(track)))),
                ),
            ),
            actions = CatalogActions.None,
            onSignIn = {},
            onRetry = {},
            onOpenCollection = {},
        )
    }
}
