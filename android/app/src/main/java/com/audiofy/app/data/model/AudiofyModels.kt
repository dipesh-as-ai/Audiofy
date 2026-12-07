package com.audiofy.app.data.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

enum class TrackSource {
    LOCAL_STORAGE,
    SPOTIFY_IMPORT,
    YOUTUBE_IMPORT,
    /** Plays from the internet, not downloaded (lives only in playlists / the queue). */
    STREAM
}

enum class PlaylistSource {
    USER_CREATED,
    SPOTIFY_IMPORT,
    YOUTUBE_IMPORT,
    SMART_AUTO
}

enum class DownloadStatus {
    QUEUED,
    RESOLVING,
    DOWNLOADING,
    TAGGING,
    COMPLETED,
    FAILED,
    CACHED
}

enum class SpotifyEntityType {
    TRACK,
    PLAYLIST,
    ALBUM,
    ARTIST
}

@Serializable
data class SpotifyTrackMeta(
    val index: Int,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val durationStr: String,
    val uri: String,
    val trackId: String,
    val trackUrl: String,
    val previewUrl: String = "",
    val coverUrl: String = ""
)

@Serializable
data class SpotifyMetadata(
    val type: SpotifyEntityType,
    val id: String,
    val title: String,
    val subtitle: String,
    val coverUrl: String,
    val tracks: List<SpotifyTrackMeta>,
    val originalUrl: String,
    val mayBeCappedAt100: Boolean = false
)

data class AlbumSummary(
    val albumName: String,
    val artistName: String,
    val artworkUri: String?,
    val trackCount: Int,
    val totalDurationMs: Long
)

data class ArtistSummary(
    val artistName: String,
    val artworkUri: String?,
    val trackCount: Int,
    val albumCount: Int
)

data class FolderSummary(
    val folderPath: String,
    val folderName: String,
    val trackCount: Int,
    val artworkUri: String?
)

enum class SortOrder(val label: String) {
    RECENTLY_ADDED("Recently Added"),
    TITLE_ASC("Title (A-Z)"),
    ARTIST_ASC("Artist (A-Z)"),
    MOST_PLAYED("Most Played"),
    DURATION_DESC("Duration")
}

@Immutable
data class ChartTrackItem(
    val rank: Int,
    val trackId: String,
    val title: String,
    val artist: String,
    val spotifyUri: String,
    val spotifyUrl: String,
    val coverUrl: String
)

@Immutable
data class ChartAlbumItem(
    val rank: Int,
    val albumId: String,
    val title: String,
    val artist: String,
    val spotifyUri: String,
    val spotifyUrl: String,
    val coverUrl: String
)

@Immutable
data class ChartArtistItem(
    val rank: Int,
    val artistId: String,
    val name: String,
    val spotifyUri: String,
    val spotifyUrl: String,
    val coverUrl: String
)

@Immutable
data class SpotifyChartsSnapshot(
    val chartDate: String = "",
    val topTracks: List<ChartTrackItem> = emptyList(),
    val topAlbums: List<ChartAlbumItem> = emptyList(),
    val topArtists: List<ChartArtistItem> = emptyList()
)

@Immutable
data class CuratedPlaylistCard(
    val id: String,
    val title: String,
    val subtitle: String,
    val spotifyUrl: String,
    val coverUrl: String = "",
    val trackCount: Int = 0
)

enum class OnlineSearchSource {
    SPOTIFY_API,
    CATALOG_FALLBACK
}

@Immutable
data class OnlineSearchItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val coverUrl: String,
    val entityType: SpotifyEntityType,
    val durationMs: Long = 0L,
    val sourceUrl: String,
    val isSpotifyNative: Boolean = true,
    val source: OnlineSearchSource = OnlineSearchSource.SPOTIFY_API,
    // Quality signals (recommendations and search use them to keep junk out); unknown by default
    /** Views on YouTube, -1 when unknown. */
    val viewCount: Long = -1L,
    /** The channel has YouTube's verified badge. */
    val verified: Boolean = false,
    /** A YouTube Short. */
    val isShort: Boolean = false,
    /** Upload time (epoch ms), 0 when unknown. */
    val uploadedAt: Long = 0L,
    /** From YouTube Music's song catalog (official audio), not a user upload. */
    val official: Boolean = false
)

@Immutable
data class OnlineSearchResults(
    val tracks: List<OnlineSearchItem> = emptyList(),
    val playlists: List<OnlineSearchItem> = emptyList(),
    val albums: List<OnlineSearchItem> = emptyList(),
    val source: OnlineSearchSource = OnlineSearchSource.SPOTIFY_API
)

@Serializable
@Immutable
data class PreviewTrackRequest(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "Preview",
    val coverUrl: String = "",
    val durationMs: Long = 0L,
    val sourceUrl: String = "",
    val spotifyPreviewUrl: String = ""
)

@Immutable
data class ExploreTrackHighlight(
    val id: String,
    val title: String,
    val artist: String,
    val badgeLabel: String,
    val subtitle: String,
    val coverUrl: String = "",
    val durationMs: Long = 0L,
    val sourceUrl: String = "",
    val rank: Int = 0
)

