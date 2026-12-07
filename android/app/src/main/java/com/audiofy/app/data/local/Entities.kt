package com.audiofy.app.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.audiofy.app.data.model.DownloadStatus
import com.audiofy.app.data.model.PlaylistSource
import com.audiofy.app.data.model.TrackSource

@Entity(
    tableName = "tracks",
    indices = [
        Index(value = ["spotifyTrackId"]),
        Index(value = ["filePath"]),
        Index(value = ["source"]),
        Index(value = ["artist"]),
        Index(value = ["album"])
    ]
)
data class TrackEntity(
    @PrimaryKey val trackId: String,
    val spotifyTrackId: String? = null,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String = artist,
    val durationMs: Long = 0L,
    val trackNumber: Int = 0,
    val filePath: String,
    val contentUri: String = filePath,
    val folderPath: String = "",
    val folderName: String = "Music",
    val artworkUri: String? = null,
    val source: TrackSource = TrackSource.LOCAL_STORAGE,
    val isFavorite: Boolean = false,
    val playCount: Long = 0L,
    val lastPlayedAt: Long = 0L,
    val dateAdded: Long = System.currentTimeMillis(),
    val fileSizeBytes: Long = 0L,
    /** Video the audio was downloaded from (added in DB v3); used for exact share links. */
    val sourceUrl: String? = null
)

@Entity(
    tableName = "playlists",
    indices = [
        Index(value = ["spotifyPlaylistId"]),
        Index(value = ["source"])
    ]
)
data class PlaylistEntity(
    @PrimaryKey val playlistId: String,
    val spotifyPlaylistId: String? = null,
    val name: String,
    val description: String = "",
    val coverImagePath: String? = null,
    val source: PlaylistSource = PlaylistSource.USER_CREATED,
    val spotifyUrl: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_track_cross_ref",
    primaryKeys = ["playlistId", "trackId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["playlistId"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["trackId"],
            childColumns = ["trackId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("trackId"), Index("playlistId")]
)
data class PlaylistTrackCrossRef(
    val playlistId: String,
    val trackId: String,
    val position: Int = 0,
    val addedAt: Long = System.currentTimeMillis()
)

data class PlaylistWithCount(
    @Embedded val playlist: PlaylistEntity,
    val trackCount: Int,
    val totalDurationMs: Long
)

/** A playlist with how much its songs get played (Home's "Your playlists" order). */
data class PlaylistUsage(
    @Embedded val playlist: PlaylistEntity,
    val trackCount: Int,
    val totalDurationMs: Long,
    /** Most recent play of any of its songs (0 = never). */
    val lastPlayedAt: Long,
    /** Plays of its songs added up. */
    val playCount: Long
) {
    fun withCount() = PlaylistWithCount(playlist, trackCount, totalDurationMs)
}

data class PlaylistWithTracks(
    @Embedded val playlist: PlaylistEntity,
    @Relation(
        parentColumn = "playlistId",
        entityColumn = "trackId",
        associateBy = Junction(PlaylistTrackCrossRef::class)
    )
    val tracks: List<TrackEntity>
)

@Entity(
    tableName = "download_jobs",
    indices = [Index("batchId"), Index("playlistId"), Index("status")]
)
data class DownloadJobEntity(
    @PrimaryKey val jobId: String,
    val batchId: String,
    val playlistId: String?,
    val playlistName: String,
    val spotifyTrackId: String,
    val title: String,
    val artist: String,
    val durationMs: Long = 0L,
    val trackNumber: Int = 1,
    val coverUrl: String = "",
    val sourceUrl: String = "",
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progressPercent: Int = 0,
    val errorMessage: String? = null,
    val outputFilePath: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * One listen of one song (downloaded, on-device or a streamed preview). Feeds the on-device
 * taste profile behind Explore's recommendations; never leaves the phone.
 */
@Entity(
    tableName = "listen_events",
    indices = [Index(value = ["startedAt"]), Index(value = ["artist"])]
)
data class ListenEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trackId: String,
    /** YouTube video id when known (downloads from YouTube, previews), for "song radio" seeds. */
    val videoId: String? = null,
    val title: String,
    val artist: String,
    val startedAt: Long,
    /** Time actually spent playing, not the track position. */
    val listenedMs: Long,
    val durationMs: Long,
    val completed: Boolean,
    val skipped: Boolean,
    val wasPreview: Boolean
)
