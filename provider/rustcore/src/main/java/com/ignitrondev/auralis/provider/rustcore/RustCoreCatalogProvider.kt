package com.ignitrondev.auralis.provider.rustcore

import com.ignitrondev.auralis.domain.model.AlbumDetail
import com.ignitrondev.auralis.domain.model.AlbumRef
import com.ignitrondev.auralis.domain.model.ArtistDetail
import com.ignitrondev.auralis.domain.model.ArtistRef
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
import com.ignitrondev.auralis.provider.api.CatalogProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class RustCoreCatalogProvider(
    private val fallback: CatalogProvider,
) : CatalogProvider {

    override val sourceId: String = fallback.sourceId

    private val client: OrbitersCoreClient? by lazy {
        try {
            OrbitersCoreClient()
        } catch (_: Throwable) {
            null
        }
    }

    override suspend fun home(mood: String?): HomeFeed = runWithFallback(
        rustCall = { core ->
            val feed = if (mood.isNullOrBlank()) core.home() else core.mood(mood)
            feed.toDomain(sourceId)
        },
        fallbackCall = { fallback.home(mood) },
    )

    override suspend fun search(query: String): SearchResults = runWithFallback(
        rustCall = { core -> core.search(query).toDomain(sourceId) },
        fallbackCall = { fallback.search(query) },
    )

    override suspend fun album(id: String): AlbumDetail = runWithFallback(
        rustCall = { core -> core.album(id).toDomain(sourceId) },
        fallbackCall = { fallback.album(id) },
    )

    override suspend fun artist(id: String): ArtistDetail = runWithFallback(
        rustCall = { core -> core.artist(id).toDomain(sourceId) },
        fallbackCall = { fallback.artist(id) },
    )

    override suspend fun playlist(id: String): PlaylistDetail = runWithFallback(
        rustCall = { core -> core.playlist(id).toDomain(sourceId) },
        fallbackCall = { fallback.playlist(id) },
    )

    private suspend fun <T> runWithFallback(
        rustCall: suspend (OrbitersCoreClient) -> T,
        fallbackCall: suspend () -> T,
    ): T {
        val core = client ?: return fallbackCall()
        return try {
            withContext(Dispatchers.IO) { rustCall(core) }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            fallbackCall()
        }
    }
}

private fun CoreHomeFeed.toDomain(sourceId: String): HomeFeed = HomeFeed(
    sections = sections.map { it.toDomain(sourceId) },
    moods = moods.map { Mood(id = it.id, label = it.label) },
)

private fun CoreCatalogSection.toDomain(sourceId: String): CatalogSection = CatalogSection(
    title = title.ifBlank { null },
    items = items.map { it.toDomain(sourceId) },
)

private fun CoreCatalogItem.toDomain(sourceId: String): CatalogItem = when (this) {
    is CoreCatalogItem.Track -> item.toDomain(sourceId)
    is CoreCatalogItem.Album -> item.toDomain(sourceId)
    is CoreCatalogItem.Playlist -> item.toDomain(sourceId)
    is CoreCatalogItem.Artist -> item.toDomain(sourceId)
}

private fun CoreTrack.toDomain(sourceId: String): MusicTrack = MusicTrack(
    id = id,
    sourceId = sourceId,
    title = title,
    artists = parseArtistRefs(artists),
    album = album?.takeIf { it.isNotBlank() }?.let { AlbumRef(id = null, title = it) },
    durationMs = durationMs?.toLong(),
    artworkUri = artworkUrl,
)

private fun CoreAlbum.toDomain(sourceId: String): MusicAlbum = MusicAlbum(
    id = id,
    sourceId = sourceId,
    title = title,
    artists = parseArtistRefs(artists),
    year = year,
    artworkUri = artworkUrl,
)

private fun CorePlaylist.toDomain(sourceId: String): MusicPlaylist = MusicPlaylist(
    id = id,
    sourceId = sourceId,
    title = title,
    author = author,
    artworkUri = artworkUrl,
    subtitle = subtitle,
)

private fun CoreArtist.toDomain(sourceId: String): MusicArtist = MusicArtist(
    id = id,
    sourceId = sourceId,
    name = name,
    artworkUri = artworkUrl,
    subtitle = subtitle,
)

private fun CoreSearchResults.toDomain(sourceId: String): SearchResults {
    val domainTracks = tracks.map { it.toDomain(sourceId) }
    val domainAlbums = albums.map { it.toDomain(sourceId) }
    val domainArtists = artists.map { it.toDomain(sourceId) }
    val domainPlaylists = playlists.map { it.toDomain(sourceId) }
    val top = domainTracks.firstOrNull()
        ?: domainArtists.firstOrNull()
        ?: domainAlbums.firstOrNull()
        ?: domainPlaylists.firstOrNull()
    return SearchResults(
        query = query,
        topResult = top,
        tracks = domainTracks,
        albums = domainAlbums,
        artists = domainArtists,
        playlists = domainPlaylists,
    )
}

private fun CoreAlbumDetail.toDomain(sourceId: String): AlbumDetail = AlbumDetail(
    album = album.toDomain(sourceId),
    tracks = tracks.map { it.toDomain(sourceId) },
    description = description,
    trackCountText = trackCountText,
)

private fun CorePlaylistDetail.toDomain(sourceId: String): PlaylistDetail = PlaylistDetail(
    playlist = playlist.toDomain(sourceId),
    tracks = tracks.map { it.toDomain(sourceId) },
    description = description,
    trackCountText = trackCountText,
    hasMore = false,
)

private fun CoreArtistDetail.toDomain(sourceId: String): ArtistDetail = ArtistDetail(
    artist = artist.toDomain(sourceId),
    description = description,
    topTracks = topTracks.map { it.toDomain(sourceId) },
    sections = sections.map { it.toDomain(sourceId) },
)

private fun parseArtistRefs(joined: String): List<ArtistRef> = joined
    .split(",")
    .map { it.trim() }
    .filter { it.isNotEmpty() }
    .map { ArtistRef(id = null, name = it) }
