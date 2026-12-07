/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.auralis.provider.youtube.parser

import com.ignitrondev.auralis.domain.model.AlbumDetail
import com.ignitrondev.auralis.domain.model.AlbumRef
import com.ignitrondev.auralis.domain.model.ArtistDetail
import com.ignitrondev.auralis.domain.model.CatalogItem
import com.ignitrondev.auralis.domain.model.CatalogSection
import com.ignitrondev.auralis.domain.model.HistorySection
import com.ignitrondev.auralis.domain.model.LibraryCollection
import com.ignitrondev.auralis.domain.model.LyricLine
import com.ignitrondev.auralis.domain.model.Lyrics
import com.ignitrondev.auralis.domain.model.ListeningHistory
import com.ignitrondev.auralis.domain.model.Mood
import com.ignitrondev.auralis.domain.model.MusicAlbum
import com.ignitrondev.auralis.domain.model.MusicArtist
import com.ignitrondev.auralis.domain.model.MusicPlaylist
import com.ignitrondev.auralis.domain.model.MusicTrack
import com.ignitrondev.auralis.domain.model.Page
import com.ignitrondev.auralis.domain.model.PlaylistDetail
import com.ignitrondev.auralis.domain.model.SearchResults
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** Thrown when a response does not have the shape a parser needs. */
internal class UnexpectedResponseException(message: String) : IllegalStateException(message)

private fun JsonObject.sectionListContents(vararg prefix: String): List<JsonObject> =
    path(*prefix).arr("tabs").objects().firstOrNull()
        .path("tabRenderer", "content", "sectionListRenderer").arr("contents").objects()

/** One shelf of a browse page to a titled section. Null for shelves with no usable items. */
private fun JsonObject.toSection(): CatalogSection? {
    renderer("musicCarouselShelfRenderer")?.let { shelf ->
        val title = shelf.path("header", "musicCarouselShelfBasicHeaderRenderer").obj("title").text()
        val items = shelf.arr("contents").objects().mapNotNull { it.shelfItem() }
        return items.takeIf { it.isNotEmpty() }?.let { CatalogSection(title, it) }
    }
    renderer("musicShelfRenderer")?.let { shelf ->
        val items = shelf.arr("contents").objects().mapNotNull { it.shelfItem() }
        return items.takeIf { it.isNotEmpty() }?.let { CatalogSection(shelf.obj("title").text(), it) }
    }
    return null
}

internal object SearchParser {
    fun parse(query: String, root: JsonObject): SearchResults {
        val contents = root.sectionListContents("contents", "tabbedSearchResultsRenderer")
        if (root.path("contents", "tabbedSearchResultsRenderer") == null) {
            throw UnexpectedResponseException("search: no tabbedSearchResultsRenderer")
        }
        var top: CatalogItem? = null
        val items = mutableListOf<CatalogItem>()
        for (section in contents) {
            section.renderer("musicCardShelfRenderer")?.let { card ->
                top = card.topResult()
                card.arr("contents").objects().mapNotNullTo(items) { it.shelfItem() }
            }
            section.renderer("musicShelfRenderer")?.arr("contents").objects().mapNotNullTo(items) { it.shelfItem() }
            section.renderer("itemSectionRenderer")?.arr("contents").objects().mapNotNullTo(items) { it.shelfItem() }
        }
        val best = top
        val unique = items.distinctBy { it::class to it.id }.filterNot { best != null && it::class == best::class && it.id == best.id }
        val tracks = unique.filterIsInstance<MusicTrack>()
        return SearchResults(
            query = query,
            topResult = best,
            tracks = tracks.filterNot { it.isVideo } + tracks.filter { it.isVideo },
            albums = unique.filterIsInstance<MusicAlbum>(),
            artists = unique.filterIsInstance<MusicArtist>(),
            playlists = unique.filterIsInstance<MusicPlaylist>(),
        )
    }

    /** The highlighted best match card at the top of search results. */
    private fun JsonObject.topResult(): CatalogItem? {
        val titleRun = obj("title").runs().firstOrNull() ?: return null
        val title = titleRun.str("text") ?: return null
        val subtitleRuns = obj("subtitle").runs()
        val artwork = obj("thumbnail").largestThumbnail()
        val endpoint = titleRun.obj("navigationEndpoint")
        endpoint.watchTarget()?.let { watch ->
            if (watch.musicVideoType == null) return null
            return MusicTrack(
                id = watch.videoId,
                sourceId = SOURCE_ID,
                title = title,
                artists = subtitleRuns.groupsBySeparator().getOrNull(1).orEmpty().artistRefs(),
                album = subtitleRuns.firstOrNull { it.obj("navigationEndpoint").browseTarget()?.pageType == PageType.ALBUM }
                    ?.let { AlbumRef(it.obj("navigationEndpoint").browseTarget()?.id, it.str("text").orEmpty()) },
                durationMs = subtitleRuns.lastOrNull()?.str("text")?.let(::parseDuration),
                artworkUri = artwork,
                isVideo = watch.musicVideoType != "MUSIC_VIDEO_TYPE_ATV",
            )
        }
        val target = endpoint.browseTarget() ?: return null
        // The card subtitle starts with a localized type label ("Artist • …"); the UI adds its own.
        val details = subtitleRuns.groupsBySeparator().drop(1)
            .joinToString(" • ") { group -> group.joinToString("") { it.str("text").orEmpty() } }
            .ifBlank { null }
        return when (target.pageType) {
            PageType.ARTIST -> MusicArtist(target.id, SOURCE_ID, title, artwork, details)
            PageType.ALBUM -> MusicAlbum(target.id, SOURCE_ID, title, subtitleRuns.groupsBySeparator().getOrNull(1).orEmpty().artistRefs(), null, artwork)
            PageType.PLAYLIST -> MusicPlaylist(target.id, SOURCE_ID, title, null, artwork, details)
            else -> null
        }
    }
}

/**
 * Parses a single-column browse page made of shelves: the home feed (`FEmusic_home`) and the
 * explore page (`FEmusic_explore`) share this shape.
 */
internal object FeedParser {
    fun parse(root: JsonObject): List<CatalogSection> {
        if (root.path("contents", "singleColumnBrowseResultsRenderer") == null) {
            throw UnexpectedResponseException("feed: no singleColumnBrowseResultsRenderer")
        }
        return root.sectionListContents("contents", "singleColumnBrowseResultsRenderer").mapNotNull { it.toSection() }
    }
}

internal object AlbumParser {
    fun parse(id: String, root: JsonObject): AlbumDetail {
        val columns = root.path("contents", "twoColumnBrowseResultsRenderer")
            ?: throw UnexpectedResponseException("album: no twoColumnBrowseResultsRenderer")
        val header = columns.path("tabs").let { (it as? JsonArray).objects().firstOrNull() }
            .path("tabRenderer", "content", "sectionListRenderer").arr("contents").objects()
            .firstNotNullOfOrNull { it.renderer("musicResponsiveHeaderRenderer") }
            ?: throw UnexpectedResponseException("album: no header")
        val title = header.obj("title").text() ?: throw UnexpectedResponseException("album: no title")
        val artists = header.obj("straplineTextOne").runs().artistRefs()
        val subtitleGroups = header.obj("subtitle").runs().groupsBySeparator()
        val year = subtitleGroups.lastOrNull()?.singleOrNull()?.str("text")?.takeIf { it.length == 4 && it.all(Char::isDigit) }
        val artwork = header.obj("thumbnail").largestThumbnail()
        val album = MusicAlbum(id, SOURCE_ID, title, artists, year, artwork)

        val tracks = shelves(root).flatMap { tracks(it, album) }

        val buttons = header.arr("buttons").objects()
        return AlbumDetail(
            album = album,
            tracks = tracks,
            description = header.path("description", "musicDescriptionShelfRenderer").obj("description").text(),
            trackCountText = header.obj("secondSubtitle").text(),
            libraryPlaylistId = buttons.firstNotNullOfOrNull {
                it.path("musicPlayButtonRenderer", "playNavigationEndpoint", "watchPlaylistEndpoint").str("playlistId")
            },
            // The save button: toggled when the signed-in account has the album in its library.
            isSavedToLibrary = buttons.any { it.renderer("toggleButtonRenderer")?.bool("isToggled") == true },
        )
    }

    fun shelves(root: JsonObject): List<JsonObject> =
        root.path("contents", "twoColumnBrowseResultsRenderer", "secondaryContents", "sectionListRenderer")
            .arr("contents").objects().mapNotNull { it.obj("musicShelfRenderer") ?: it.obj("musicPlaylistShelfRenderer") }

    fun continuation(root: JsonObject): JsonObject =
        root.path("continuationContents").obj("musicShelfContinuation")
            ?: root.path("continuationContents").obj("musicPlaylistShelfContinuation")
            ?: root.findObjects("appendContinuationItemsAction").firstOrNull()
            ?: throw UnexpectedResponseException("album: missing track continuation")

    fun tracks(shelf: JsonObject, album: MusicAlbum): List<MusicTrack> =
        (shelf.arr("contents") ?: shelf.arr("continuationItems")).objects().mapNotNull { row ->
            row.obj("musicResponsiveListItemRenderer")?.responsiveListItem(
                defaultArtwork = album.artworkUri,
                defaultAlbum = AlbumRef(album.id, album.title),
                defaultArtists = album.artists,
            ) as? MusicTrack
        }

    fun nextToken(shelf: JsonObject): String? =
        shelf.arr("continuations").objects().firstNotNullOfOrNull { it.obj("nextContinuationData").str("continuation") }
            ?: (shelf.arr("contents") ?: shelf.arr("continuationItems")).objects().firstNotNullOfOrNull {
                it.path("continuationItemRenderer", "continuationEndpoint", "continuationCommand").str("token")
            }

}

internal object ArtistParser {
    fun parse(id: String, root: JsonObject): ArtistDetail {
        val header = root.path("header", "musicImmersiveHeaderRenderer")
            ?: root.path("header", "musicVisualHeaderRenderer")
            ?: throw UnexpectedResponseException("artist: no header")
        val name = header.obj("title").text() ?: throw UnexpectedResponseException("artist: no name")
        val artist = MusicArtist(
            id = id,
            sourceId = SOURCE_ID,
            name = name,
            artworkUri = header.obj("thumbnail").largestThumbnail(),
            subtitle = header.obj("monthlyListenerCount").text(),
        )
        val shelves = root.sectionListContents("contents", "singleColumnBrowseResultsRenderer")
        val topTracks = shelves.firstNotNullOfOrNull { it.renderer("musicShelfRenderer") }
            ?.arr("contents").objects()
            .mapNotNull { it.renderer("musicResponsiveListItemRenderer")?.responsiveListItem() as? MusicTrack }
            .orEmpty()
        // Untitled carousels on artist pages have nothing to label them with in the UI.
        val sections = shelves.filter { it.renderer("musicCarouselShelfRenderer") != null }
            .mapNotNull { it.toSection() }
            .filter { it.title != null }
        return ArtistDetail(
            artist = artist,
            description = header.obj("description").text()
                ?: shelves.firstNotNullOfOrNull { it.renderer("musicDescriptionShelfRenderer") }?.obj("description").text(),
            topTracks = topTracks,
            sections = sections,
        )
    }
}

internal object PlaylistParser {
    fun parse(id: String, root: JsonObject): PlaylistDetail {
        val columns = root.path("contents", "twoColumnBrowseResultsRenderer")
            ?: throw UnexpectedResponseException("playlist: no twoColumnBrowseResultsRenderer")
        val header = (columns.path("tabs") as? JsonArray).objects().firstOrNull()
            .path("tabRenderer", "content", "sectionListRenderer").arr("contents").objects()
            .firstNotNullOfOrNull { it.renderer("musicResponsiveHeaderRenderer") ?: it.renderer("musicEditablePlaylistDetailHeaderRenderer")?.path("header", "musicResponsiveHeaderRenderer") as? JsonObject }
            ?: throw UnexpectedResponseException("playlist: no header")
        val title = header.obj("title").text() ?: throw UnexpectedResponseException("playlist: no title")
        val shelf = columns.path("secondaryContents", "sectionListRenderer").arr("contents").objects()
            .firstNotNullOfOrNull { it.renderer("musicPlaylistShelfRenderer") }
        val items = shelf?.arr("contents").objects()
        // Playlist rows have no type prefix: an uploader without a link is the first group.
        val tracks = items.mapNotNull { it.renderer("musicResponsiveListItemRenderer")?.responsiveListItem(unlinkedArtistGroup = 0) as? MusicTrack }
        val playlist = MusicPlaylist(
            id = id,
            sourceId = SOURCE_ID,
            title = title,
            author = header.obj("straplineTextOne").text(),
            artworkUri = header.obj("thumbnail").largestThumbnail(),
            subtitle = header.obj("subtitle").text(),
        )
        return PlaylistDetail(
            playlist = playlist,
            tracks = tracks,
            description = header.path("description", "musicDescriptionShelfRenderer").obj("description").text(),
            trackCountText = header.obj("secondSubtitle").text(),
            hasMore = items.any { it.renderer("continuationItemRenderer") != null },
        )
    }
}

/**
 * The account's listening history (`FEmusic_history`): one `musicShelfRenderer` per period, each
 * with track rows. Rows that are not tracks (podcast episodes) are left out.
 */
internal object HistoryParser {
    fun parse(root: JsonObject): ListeningHistory {
        if (root.path("contents", "singleColumnBrowseResultsRenderer") == null) {
            throw UnexpectedResponseException("history: no singleColumnBrowseResultsRenderer")
        }
        val shelves = root.sectionListContents("contents", "singleColumnBrowseResultsRenderer")
            .mapNotNull { it.renderer("musicShelfRenderer") }
        val sections = shelves.mapNotNull { shelf ->
            val tracks = shelf.arr("contents").objects()
                .mapNotNull { it.renderer("musicResponsiveListItemRenderer")?.responsiveListItem(unlinkedArtistGroup = 0) as? MusicTrack }
            tracks.takeIf { it.isNotEmpty() }?.let { HistorySection(shelf.obj("title").text(), it) }
        }
        return ListeningHistory(sections)
    }
}

/**
 * One kind of item in the account's library, one page at a time:
 * `FEmusic_liked_playlists`, `FEmusic_liked_albums` or `FEmusic_library_corpus_artists`.
 * - First page: a `gridRenderer` of cards or a `musicShelfRenderer` of rows, directly in the
 *   section list or inside an `itemSectionRenderer`.
 * - Next pages: `continuationContents` (`gridContinuation`, `musicShelfContinuation`), or
 *   (newer responses) `onResponseReceivedActions[].appendContinuationItemsAction`.
 * The token for the next page is a `nextContinuationData.continuation` or a
 * `continuationItemRenderer`'s `continuationCommand.token`. Only items of the [LibraryCollection]
 * asked for are kept; the Liked music playlist is listed apart, so it is left out of playlists.
 */
internal object LibraryCollectionParser {
    fun parse(root: JsonObject, collection: LibraryCollection): Page<CatalogItem> {
        val containers: List<JsonObject> = when {
            root.path("contents", "singleColumnBrowseResultsRenderer") != null ->
                root.sectionListContents("contents", "singleColumnBrowseResultsRenderer").flatMap { section ->
                    val inner = section.renderer("itemSectionRenderer")?.arr("contents").objects()
                    (listOf(section) + inner).flatMap { listOfNotNull(it.renderer("gridRenderer"), it.renderer("musicShelfRenderer")) }
                }
            root.obj("continuationContents") != null -> listOfNotNull(root.obj("continuationContents"))
            root.arr("onResponseReceivedActions") != null -> root.arr("onResponseReceivedActions").objects()
            else -> throw UnexpectedResponseException("library: no grid, shelf or continuation")
        }
        val items = containers.flatMap { container ->
            container.findObjects("musicTwoRowItemRenderer").mapNotNull { it.twoRowItem() } +
                container.findObjects("musicResponsiveListItemRenderer").mapNotNull { it.responsiveListItem() }
        }
        val kept = items
            .filter { item ->
                when (collection) {
                    LibraryCollection.PLAYLISTS -> item is MusicPlaylist && item.id.removePrefix("VL") != LIKED_MUSIC_ID
                    LibraryCollection.ALBUMS -> item is MusicAlbum
                    LibraryCollection.ARTISTS -> item is MusicArtist
                }
            }
            .distinctBy { it.id }
        val token = containers.firstNotNullOfOrNull { container ->
            container.findObjects("nextContinuationData").firstNotNullOfOrNull { it.str("continuation") }
                ?: container.findObjects("continuationCommand").firstNotNullOfOrNull { it.str("token") }
        }
        return Page(kept, token)
    }

    private const val LIKED_MUSIC_ID = "LM"
}

/**
 * The like status of a track in a `next` response. Shapes, in the order tried:
 * - a `likeButtonRenderer` whose target is the track (older responses, and list rows);
 * - the `likeButtonViewModel` in `playerOverlays` (current YouTube Music web): it names a
 *   `likeStatusEntityKey`, whose entity in `frameworkUpdates` holds the newest status, and carries
 *   its own `likeStatusEntity` as well. Its `likeEndpoint` targets the track; a view model that
 *   targets another track is skipped.
 */
internal object LikeStatusParser {
    fun isLiked(trackId: String, root: JsonObject): Boolean {
        val buttons = root.findObjects("likeButtonRenderer")
        buttons.firstNotNullOfOrNull { button ->
            button.str("likeStatus")?.takeIf { button.path("target").str("videoId") == trackId }
        }?.let { return it == LIKE }

        val updates = root.obj("frameworkUpdates")?.findObjects("likeStatusEntity").orEmpty()
        val viewModels = root.obj("playerOverlays")?.findObjects("likeButtonViewModel").orEmpty()
            .filter { it.str("likeStatusEntityKey") != null || it.obj("likeStatusEntity") != null }
        for (viewModel in viewModels) {
            val targets = viewModel.findObjects("likeEndpoint").mapNotNull { it.path("target").str("videoId") }
            if (targets.isNotEmpty() && trackId !in targets) continue
            val key = viewModel.str("likeStatusEntityKey") ?: viewModel.obj("likeStatusEntity").str("key")
            val status = updates.firstOrNull { key != null && it.str("key") == key }?.str("likeStatus")
                ?: viewModel.obj("likeStatusEntity").str("likeStatus")
            if (status != null) return status == LIKE
        }

        // Shape only, for diagnostics: field names, never account data.
        val overlayFields = root.obj("playerOverlays")?.let { fieldNames(it) }.orEmpty().filter { "like" in it.lowercase() }.distinct()
        throw UnexpectedResponseException(
            "like status: none for the track (${buttons.size} buttons, ${viewModels.size} view models, " +
                "${updates.size} entities; overlay fields $overlayFields; keys ${root.keys.sorted()})",
        )
    }

    private fun fieldNames(element: kotlinx.serialization.json.JsonElement): List<String> = when (element) {
        is JsonObject -> element.flatMap { (name, value) -> listOf(name) + fieldNames(value) }
        is JsonArray -> element.flatMap(::fieldNames)
        else -> emptyList()
    }

    private const val LIKE = "LIKE"
}

/**
 * Lyrics (issue #34). The lyrics page ID (`MPLYt…`) is a browse target in the track's `next`
 * response (the "Lyrics" tab). The page itself comes in two shapes:
 * - `timedLyricsModel.lyricsData.timedLyricsData[]` (mobile music clients): one entry per line,
 *   with `cueRange.startTimeMilliseconds` when the lyrics are timed;
 * - `musicDescriptionShelfRenderer` (web): the whole text, plus a footer naming the source.
 * Null when the page has neither, which is how the service says "no lyrics".
 */
internal object LyricsParser {
    fun lyricsBrowseId(next: JsonObject): String? =
        next.findObjects("browseEndpoint").firstNotNullOfOrNull { it.str("browseId")?.takeIf { id -> id.startsWith("MPLYt") } }

    fun parse(root: JsonObject): Lyrics? {
        root.findObjects("timedLyricsModel").firstOrNull()?.obj("lyricsData")?.let { data ->
            val lines = data.arr("timedLyricsData").objects().map { line ->
                LyricLine(
                    text = line.str("lyricLine").orEmpty(),
                    startMs = line.obj("cueRange")?.str("startTimeMilliseconds")?.toLongOrNull(),
                )
            }
            if (lines.any { it.text.isNotBlank() }) return Lyrics(lines, data.str("sourceMessage"))
        }
        root.findObjects("musicDescriptionShelfRenderer").firstOrNull()?.let { shelf ->
            val text = shelf.obj("description").text() ?: return null
            return Lyrics(text.lines().map { LyricLine(it.trimEnd(), startMs = null) }, shelf.obj("footer").text())
        }
        return null
    }
}

/**
 * The mood chips at the top of the home page (`chipCloudRenderer`: "Relax", "Energize", …). Each
 * chip's `navigationEndpoint.browseEndpoint.params` is the filter, asked for with the home browse
 * ID. Chips without text or params are skipped.
 */
internal object MoodParser {
    fun parse(root: JsonObject): List<Mood> =
        root.findObjects("chipCloudRenderer").firstOrNull()?.arr("chips").objects().mapNotNull { chip ->
            val renderer = chip.renderer("chipCloudChipRenderer") ?: return@mapNotNull null
            val label = renderer.obj("text").text() ?: return@mapNotNull null
            val params = renderer.obj("navigationEndpoint").obj("browseEndpoint").str("params") ?: return@mapNotNull null
            Mood(id = params, label = label)
        }.orEmpty()
}
