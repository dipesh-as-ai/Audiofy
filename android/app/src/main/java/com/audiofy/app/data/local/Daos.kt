package com.audiofy.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.Upsert
import com.audiofy.app.data.model.DownloadStatus
import com.audiofy.app.data.model.PlaylistSource
import com.audiofy.app.data.model.TrackSource
import kotlinx.coroutines.flow.Flow

class AudiofyTypeConverters {
    @TypeConverter fun fromTrackSource(value: TrackSource): String = value.name
    @TypeConverter fun toTrackSource(value: String): TrackSource =
        runCatching { TrackSource.valueOf(value) }.getOrDefault(TrackSource.LOCAL_STORAGE)

    @TypeConverter fun fromPlaylistSource(value: PlaylistSource): String = value.name
    @TypeConverter fun toPlaylistSource(value: String): PlaylistSource =
        runCatching { PlaylistSource.valueOf(value) }.getOrDefault(PlaylistSource.USER_CREATED)

    @TypeConverter fun fromDownloadStatus(value: DownloadStatus): String = value.name
    @TypeConverter fun toDownloadStatus(value: String): DownloadStatus =
        runCatching { DownloadStatus.valueOf(value) }.getOrDefault(DownloadStatus.QUEUED)
}

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks WHERE source != 'STREAM' ORDER BY dateAdded DESC")
    fun observeAllTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE source IN ('SPOTIFY_IMPORT', 'YOUTUBE_IMPORT') ORDER BY dateAdded DESC")
    fun observeDownloadedTracks(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE source = 'LOCAL_STORAGE' ORDER BY title COLLATE NOCASE ASC")
    fun observeLocalTracks(): Flow<List<TrackEntity>>


    @Query("SELECT * FROM tracks WHERE lastPlayedAt > 0 AND source != 'STREAM' ORDER BY lastPlayedAt DESC LIMIT 20")
    fun observeRecentlyPlayed(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE playCount > 0 AND source != 'STREAM' ORDER BY playCount DESC LIMIT 25")
    fun observeMostPlayed(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks WHERE trackId = :trackId LIMIT 1")
    suspend fun getTrackById(trackId: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE spotifyTrackId = :spotifyTrackId AND source != 'STREAM' LIMIT 1")
    suspend fun getBySpotifyId(spotifyTrackId: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE LOWER(artist) = LOWER(:artist) AND LOWER(title) = LOWER(:title) AND source != 'STREAM' LIMIT 1")
    suspend fun findByArtistAndTitle(artist: String, title: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE (filePath = :filePath OR contentUri = :filePath) AND source != 'STREAM' LIMIT 1")
    suspend fun getByPath(filePath: String): TrackEntity?

    /** Every downloaded / on-device track (streams excluded). */
    @Query("SELECT * FROM tracks WHERE source != 'STREAM'")
    suspend fun getAllOnce(): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE source = 'STREAM'")
    suspend fun getStreamTracks(): List<TrackEntity>

    @Query("SELECT trackId FROM tracks WHERE source = 'STREAM' AND trackId NOT IN (SELECT trackId FROM playlist_track_cross_ref)")
    suspend fun orphanStreamIds(): List<String>

    @Upsert
    suspend fun upsertTrack(track: TrackEntity)

    @Upsert
    suspend fun upsertTracks(tracks: List<TrackEntity>)

    @Query("UPDATE tracks SET artworkUri = :artworkUri WHERE trackId = :trackId")
    suspend fun updateArtwork(trackId: String, artworkUri: String)


    @Query("UPDATE tracks SET playCount = playCount + 1, lastPlayedAt = :timestamp WHERE trackId = :trackId")
    suspend fun recordPlay(trackId: String, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM tracks WHERE trackId = :trackId")
    suspend fun deleteTrackById(trackId: String)

    @Query("DELETE FROM tracks WHERE trackId IN (:trackIds)")
    suspend fun deleteTracksByIds(trackIds: List<String>)
}

@Dao
interface PlaylistDao {
    @Query(
        """
        SELECT p.*,
               COUNT(pt.trackId) AS trackCount,
               COALESCE(SUM(t.durationMs), 0) AS totalDurationMs
        FROM playlists p
        LEFT JOIN playlist_track_cross_ref pt ON p.playlistId = pt.playlistId
        LEFT JOIN tracks t ON pt.trackId = t.trackId
        GROUP BY p.playlistId
        ORDER BY p.updatedAt DESC
        """
    )
    fun observePlaylistsWithCount(): Flow<List<PlaylistWithCount>>

    @Query(
        """
        SELECT p.*,
               COUNT(pt.trackId) AS trackCount,
               COALESCE(SUM(t.durationMs), 0) AS totalDurationMs
        FROM playlists p
        LEFT JOIN playlist_track_cross_ref pt ON p.playlistId = pt.playlistId
        LEFT JOIN tracks t ON pt.trackId = t.trackId
        WHERE p.source IN ('SPOTIFY_IMPORT', 'YOUTUBE_IMPORT')
        GROUP BY p.playlistId
        ORDER BY p.updatedAt DESC
        """
    )
    fun observeImportedPlaylists(): Flow<List<PlaylistWithCount>>

    /** Every playlist with when / how much its songs were played (Home ranks them with HomePlaylists). */
    @Query(
        """
        SELECT p.*,
               COUNT(pt.trackId) AS trackCount,
               COALESCE(SUM(t.durationMs), 0) AS totalDurationMs,
               COALESCE(MAX(t.lastPlayedAt), 0) AS lastPlayedAt,
               COALESCE(SUM(t.playCount), 0) AS playCount
        FROM playlists p
        LEFT JOIN playlist_track_cross_ref pt ON p.playlistId = pt.playlistId
        LEFT JOIN tracks t ON pt.trackId = t.trackId
        GROUP BY p.playlistId
        """
    )
    fun observePlaylistUsage(): Flow<List<PlaylistUsage>>

    @Query("SELECT * FROM playlists WHERE playlistId = :playlistId LIMIT 1")
    fun observePlaylist(playlistId: String): Flow<PlaylistEntity?>

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN playlist_track_cross_ref pt ON t.trackId = pt.trackId
        WHERE pt.playlistId = :playlistId
        ORDER BY pt.position ASC, pt.addedAt ASC
        """
    )
    fun observeTracksForPlaylist(playlistId: String): Flow<List<TrackEntity>>

    @Query("SELECT * FROM playlists WHERE spotifyPlaylistId = :spotifyId LIMIT 1")
    suspend fun getBySpotifyPlaylistId(spotifyId: String): PlaylistEntity?

    @Query("SELECT * FROM playlists WHERE playlistId = :playlistId LIMIT 1")
    suspend fun getPlaylistById(playlistId: String): PlaylistEntity?

    @Upsert
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCrossRef(crossRef: PlaylistTrackCrossRef)

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_track_cross_ref WHERE playlistId = :playlistId")
    suspend fun getNextPosition(playlistId: String): Int

    @Transaction
    suspend fun addTrackToPlaylist(playlistId: String, trackId: String, position: Int? = null) {
        val pos = position ?: getNextPosition(playlistId)
        insertCrossRef(PlaylistTrackCrossRef(playlistId = playlistId, trackId = trackId, position = pos))
        touchPlaylist(playlistId, System.currentTimeMillis())
    }

    /** Songs the user put in their own playlists (a strong "I like this" signal for recommendations). */
    @Query(
        """
        SELECT c.trackId FROM playlist_track_cross_ref c
        INNER JOIN playlists p ON p.playlistId = c.playlistId
        WHERE p.source = 'USER_CREATED'
        """
    )
    suspend fun userPlaylistTrackIds(): List<String>

    @Transaction
    suspend fun addTracksToPlaylist(playlistId: String, trackIds: List<String>) {
        if (trackIds.isEmpty()) return
        var nextPos = getNextPosition(playlistId)
        for (trackId in trackIds.distinct()) {
            insertCrossRef(PlaylistTrackCrossRef(playlistId = playlistId, trackId = trackId, position = nextPos++))
        }
        touchPlaylist(playlistId, System.currentTimeMillis())
    }

    @Query("UPDATE playlist_track_cross_ref SET position = :position WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun setTrackPosition(playlistId: String, trackId: String, position: Int)

    /** Saves a user-chosen order: position = index in [orderedTrackIds]. */
    @Transaction
    suspend fun reorder(playlistId: String, orderedTrackIds: List<String>) {
        orderedTrackIds.forEachIndexed { index, trackId -> setTrackPosition(playlistId, trackId, index) }
        touchPlaylist(playlistId, System.currentTimeMillis())
    }

    @Query("UPDATE playlists SET updatedAt = :updatedAt WHERE playlistId = :playlistId")
    suspend fun touchPlaylist(playlistId: String, updatedAt: Long)

    @Query("UPDATE playlists SET coverImagePath = :coverPath, updatedAt = :updatedAt WHERE playlistId = :playlistId")
    suspend fun updatePlaylistCover(playlistId: String, coverPath: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM playlist_track_cross_ref WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String)

    @Query("DELETE FROM playlist_track_cross_ref WHERE playlistId = :playlistId AND trackId IN (:trackIds)")
    suspend fun removeTracksFromPlaylist(playlistId: String, trackIds: List<String>)

    @Query("DELETE FROM playlists WHERE playlistId = :playlistId")
    suspend fun deletePlaylist(playlistId: String)

    @Query("SELECT * FROM playlist_track_cross_ref WHERE trackId = :trackId")
    suspend fun crossRefsForTrack(trackId: String): List<PlaylistTrackCrossRef>

    /** Moves a song's place in every playlist to another track id (a stream that got downloaded). */
    @Transaction
    suspend fun replaceTrackEverywhere(oldId: String, newId: String) {
        for (ref in crossRefsForTrack(oldId)) {
            insertCrossRef(ref.copy(trackId = newId))
            removeTrackFromPlaylist(ref.playlistId, oldId)
        }
    }

    /** The heart's playlist: "Liked Songs", imported one first. */
    @Query(
        """
        SELECT * FROM playlists WHERE LOWER(name) = LOWER(:name)
        ORDER BY CASE source WHEN 'USER_CREATED' THEN 1 ELSE 0 END, createdAt ASC LIMIT 1
        """
    )
    suspend fun findPlaylistByName(name: String): PlaylistEntity?

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN playlist_track_cross_ref c ON c.trackId = t.trackId
        INNER JOIN playlists p ON p.playlistId = c.playlistId
        WHERE LOWER(p.name) = LOWER(:name)
        """
    )
    fun observeTracksInPlaylistsNamed(name: String): Flow<List<TrackEntity>>
}

@Dao
interface DownloadDao {
    @Query("SELECT * FROM download_jobs ORDER BY createdAt DESC")
    fun observeAllJobs(): Flow<List<DownloadJobEntity>>

    @Query("SELECT * FROM download_jobs WHERE status IN ('QUEUED', 'RESOLVING', 'DOWNLOADING', 'TAGGING') ORDER BY createdAt ASC")
    fun observeActiveJobs(): Flow<List<DownloadJobEntity>>

    @Query("SELECT * FROM download_jobs WHERE batchId = :batchId ORDER BY trackNumber ASC")
    suspend fun getJobsByBatch(batchId: String): List<DownloadJobEntity>

    @Query("SELECT * FROM download_jobs WHERE status = 'QUEUED' ORDER BY createdAt ASC, trackNumber ASC")
    suspend fun getPendingQueuedJobs(): List<DownloadJobEntity>

    @Query("UPDATE download_jobs SET status = 'QUEUED', progressPercent = 0, errorMessage = NULL WHERE status IN ('RESOLVING', 'DOWNLOADING', 'TAGGING')")
    suspend fun resetInterruptedJobs()

    @Query("UPDATE download_jobs SET status = 'QUEUED', progressPercent = 0, errorMessage = NULL WHERE status = 'FAILED'")
    suspend fun markAllFailedAsQueued()

    @Query("SELECT * FROM download_jobs WHERE jobId = :jobId LIMIT 1")
    suspend fun getJobById(jobId: String): DownloadJobEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertJobs(jobs: List<DownloadJobEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertJob(job: DownloadJobEntity)

    @Query("UPDATE download_jobs SET status = :status, progressPercent = :progress, errorMessage = :error WHERE jobId = :jobId")
    suspend fun updateProgress(jobId: String, status: DownloadStatus, progress: Int, error: String? = null)

    /** Progress while downloading only: a late update can never overwrite a finished or failed job. */
    @Query("UPDATE download_jobs SET progressPercent = :progress WHERE jobId = :jobId AND status = 'DOWNLOADING'")
    suspend fun updateDownloadingProgress(jobId: String, progress: Int)

    @Query("UPDATE download_jobs SET status = :status, progressPercent = 100, outputFilePath = :outputPath, errorMessage = NULL WHERE jobId = :jobId")
    suspend fun markCompleted(jobId: String, status: DownloadStatus, outputPath: String)

    @Query("DELETE FROM download_jobs WHERE status IN ('COMPLETED', 'CACHED')")
    suspend fun clearCompleted()

    @Query("DELETE FROM download_jobs WHERE jobId = :jobId")
    suspend fun deleteJob(jobId: String)
}

@Dao
interface ListenDao {
    @Insert
    suspend fun insert(event: ListenEventEntity)

    /** Emits on every new listen; Explore re-ranks its recommendations on each change. */
    @Query("SELECT COUNT(*) FROM listen_events")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM listen_events WHERE startedAt >= :sinceMs ORDER BY startedAt DESC LIMIT :limit")
    suspend fun recent(sinceMs: Long, limit: Int = 2_000): List<ListenEventEntity>

    @Query("DELETE FROM listen_events WHERE startedAt < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long)
}
