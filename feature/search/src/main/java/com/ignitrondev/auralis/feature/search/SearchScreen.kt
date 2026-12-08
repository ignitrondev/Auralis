/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.auralis.feature.search

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ignitrondev.auralis.core.designsystem.component.GlassChip
import com.ignitrondev.auralis.core.designsystem.component.GlassLayers
import com.ignitrondev.auralis.core.designsystem.component.GlassSearchBar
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
import com.ignitrondev.auralis.core.ui.SectionTitle
import com.ignitrondev.auralis.domain.model.CatalogItem
import com.ignitrondev.auralis.domain.model.SearchResults

@Composable
fun SearchDestination(
    actions: CatalogActions,
    onClose: () -> Unit,
    pillModifier: Modifier,
    iconModifier: Modifier,
    modifier: Modifier = Modifier,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Opening a result also remembers the query.
    val trackingActions = actions.copy(
        openAlbum = { viewModel.onResultOpened(); actions.openAlbum(it) },
        openArtist = { viewModel.onResultOpened(); actions.openArtist(it) },
        openPlaylist = { viewModel.onResultOpened(); actions.openPlaylist(it) },
    )
    SearchScreen(
        state = state,
        actions = trackingActions,
        onClose = onClose,
        pillModifier = pillModifier,
        iconModifier = iconModifier,
        onQueryChange = viewModel::onQueryChange,
        onSearch = viewModel::onSearch,
        onRemoveRecent = viewModel::onRemoveRecent,
        onRetry = viewModel::retry,
        modifier = modifier,
    )
}

@Composable
fun SearchScreen(
    state: SearchUiState,
    actions: CatalogActions,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onRemoveRecent: (String) -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    pillModifier: Modifier,
    iconModifier: Modifier,
    modifier: Modifier = Modifier,
) {
    val spacing = AuralisTheme.spacing
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val requester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var focusOnEntry by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(lifecycle) {
        if (focusOnEntry) {
            lifecycle.withResumed {
                focusOnEntry = false
                requester.requestFocus()
                keyboard?.show()
            }
        }
    }
    val contentTopPadding = top + spacing.md + 64.dp + spacing.md
    GlassLayers(
        modifier = modifier.fillMaxSize().imePadding(),
        overlay = {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(start = spacing.screenGutter, end = spacing.screenGutter, top = top + spacing.md),
            ) {
                GlassSearchBar(
                    query = state.query,
                    onQueryChange = onQueryChange,
                    onSearch = {
                        keyboard?.hide()
                        onSearch(it)
                    },
                    placeholder = stringResource(R.string.feature_search_placeholder),
                    modifier = pillModifier.height(64.dp),
                    iconModifier = iconModifier,
                    style = GlassStyle.Floating,
                    focusRequester = requester,
                    onClose = {
                        keyboard?.hide()
                        onClose()
                    },
                )
            }
        },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (val results = state.results) {
                SearchResultsState.Idle -> RecentSearches(state.recentSearches, contentTopPadding, onSearch, onRemoveRecent)
                is SearchResultsState.Query -> when (val catalog = results.state) {
                    CatalogUiState.Loading -> LoadingState(Modifier.padding(top = contentTopPadding))
                    is CatalogUiState.Error -> ErrorState(catalog.reason, onRetry, Modifier.padding(top = contentTopPadding))
                    is CatalogUiState.Content -> if (catalog.data.isEmpty) {
                        MessageState(
                            stringResource(R.string.feature_search_no_results, results.query),
                            Modifier.padding(top = contentTopPadding),
                        )
                    } else {
                        Results(catalog.data, contentTopPadding, actions)
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentSearches(
    recent: List<String>,
    topPadding: androidx.compose.ui.unit.Dp,
    onSearch: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    if (recent.isEmpty()) {
        MessageState(stringResource(R.string.feature_search_hint), Modifier.padding(top = topPadding))
        return
    }
    val spacing = AuralisTheme.spacing
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topPadding, bottom = LocalBottomChromePadding.current + spacing.lg),
        verticalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        item { SectionTitle(stringResource(R.string.feature_search_recent)) }
        items(recent, key = { it }) { query ->
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.screenGutter),
                shape = AuralisTheme.shapes.large,
                style = GlassStyle.Thin,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSearch(query) }
                        .padding(start = spacing.md, end = spacing.xs, top = spacing.xs, bottom = spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    Icon(
                        imageVector = AuralisIcons.Search,
                        contentDescription = null,
                        tint = AuralisTheme.colors.contentSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = query,
                        style = AuralisTheme.typography.body,
                        color = AuralisTheme.colors.contentPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { onRemove(query) }) {
                        Icon(
                            imageVector = AuralisIcons.Close,
                            contentDescription = stringResource(R.string.feature_search_remove_recent, query),
                            tint = AuralisTheme.colors.contentTertiary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

private enum class SearchFilter {
    All,
    Songs,
    Artists,
    Albums,
    Playlists,
}

@Composable
private fun Results(
    results: SearchResults,
    topPadding: androidx.compose.ui.unit.Dp,
    actions: CatalogActions,
) {
    val spacing = AuralisTheme.spacing
    val songs = stringResource(R.string.feature_search_songs)
    val albums = stringResource(R.string.feature_search_albums)
    val artists = stringResource(R.string.feature_search_artists)
    val playlists = stringResource(R.string.feature_search_playlists)
    val top = stringResource(R.string.feature_search_top_result)
    var filter by rememberSaveable { mutableStateOf(SearchFilter.All) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topPadding, bottom = LocalBottomChromePadding.current + spacing.lg),
    ) {
        item(key = "filter-chips") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = spacing.screenGutter),
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                modifier = Modifier.padding(bottom = spacing.sm),
            ) {
                items(SearchFilter.entries) { entry ->
                    val label = when (entry) {
                        SearchFilter.All -> top
                        SearchFilter.Songs -> songs
                        SearchFilter.Artists -> artists
                        SearchFilter.Albums -> albums
                        SearchFilter.Playlists -> playlists
                    }
                    GlassChip(
                        label = label,
                        selected = filter == entry,
                        onClick = { filter = entry },
                    )
                }
            }
        }
        if (filter == SearchFilter.All) {
            results.topResult?.let { best ->
                group(top, "top", listOf(best), actions, results)
            }
        }
        if (filter == SearchFilter.All || filter == SearchFilter.Songs) {
            group(songs, "songs", results.tracks, actions, results)
        }
        if (filter == SearchFilter.All || filter == SearchFilter.Artists) {
            group(artists, "artists", results.artists, actions, results)
        }
        if (filter == SearchFilter.All || filter == SearchFilter.Albums) {
            group(albums, "albums", results.albums, actions, results)
        }
        if (filter == SearchFilter.All || filter == SearchFilter.Playlists) {
            group(playlists, "playlists", results.playlists, actions, results)
        }
    }
}

private fun LazyListScope.group(
    title: String,
    key: String,
    items: List<CatalogItem>,
    actions: CatalogActions,
    results: SearchResults,
) {
    if (items.isEmpty()) return
    item(key = "title-$key") {
        SectionTitle(title, Modifier.padding(top = AuralisTheme.spacing.lg, bottom = AuralisTheme.spacing.xs))
    }
    items(items, key = { "$key-${it::class.simpleName}-${it.id}" }) { item ->
        CatalogRow(item = item, onClick = actions.onClick(item, results.tracks))
    }
}
