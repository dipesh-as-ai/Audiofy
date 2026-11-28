package com.audiofy.app.data.model

import kotlinx.serialization.Serializable

enum class TrackSource {
    LOCAL_STORAGE,
    SPOTIFY_IMPORT
}

enum class PlaylistSource {
    USER_CREATED,
    SPOTIFY_IMPORT,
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

enum class LibraryFilter {
    ALL,
    DOWNLOADED,
    PLAYLISTS,
    LOCAL_SONGS,
    ARTISTS,
    ALBUMS,
    FOLDERS
}

enum class SortOrder(val label: String) {
    RECENTLY_ADDED("Recently Added"),
    TITLE_ASC("Title (A-Z)"),
    ARTIST_ASC("Artist (A-Z)"),
    MOST_PLAYED("Most Played"),
    DURATION_DESC("Duration")
}
