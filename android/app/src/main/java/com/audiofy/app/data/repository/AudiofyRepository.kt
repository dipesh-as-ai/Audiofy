package com.audiofy.app.data.repository

import com.audiofy.app.data.local.DownloadDao
import com.audiofy.app.data.local.DownloadJobEntity
import com.audiofy.app.data.local.ListenDao
import com.audiofy.app.data.local.ListenEventEntity
import com.audiofy.app.data.local.PlaylistDao
import com.audiofy.app.data.local.PlaylistEntity
import com.audiofy.app.data.local.PlaylistWithCount
import com.audiofy.app.data.local.TrackDao
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.AlbumSummary
import com.audiofy.app.data.model.ArtistSummary
import com.audiofy.app.data.model.FolderSummary
import com.audiofy.app.data.model.PlaylistSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AudiofyRepository @Inject constructor(
    private val trackDao: TrackDao,
    private val playlistDao: PlaylistDao,
    private val downloadDao: DownloadDao,
    private val listenDao: ListenDao
) {
    val allTracks: Flow<List<TrackEntity>> = trackDao.observeAllTracks()
    val downloadedTracks: Flow<List<TrackEntity>> = trackDao.observeDownloadedTracks()
    val localTracks: Flow<List<TrackEntity>> = trackDao.observeLocalTracks()
    val recentlyPlayed: Flow<List<TrackEntity>> = trackDao.observeRecentlyPlayed()
    val mostPlayed: Flow<List<TrackEntity>> = trackDao.observeMostPlayed()

    val allPlaylists: Flow<List<PlaylistWithCount>> = playlistDao.observePlaylistsWithCount()
    val importedPlaylists: Flow<List<PlaylistWithCount>> = playlistDao.observeImportedPlaylists()

    val allDownloadJobs: Flow<List<DownloadJobEntity>> = downloadDao.observeAllJobs()
    val activeDownloadJobs: Flow<List<DownloadJobEntity>> = downloadDao.observeActiveJobs()

    val albums: Flow<List<AlbumSummary>> = allTracks.map { tracks ->
        tracks.groupBy { it.album.ifBlank { "Single / Unknown" } }
            .map { (albumName, list) ->
                AlbumSummary(
                    albumName = albumName,
                    artistName = list.firstOrNull()?.artist ?: "Unknown Artist",
                    artworkUri = list.firstNotNullOfOrNull { it.artworkUri },
                    trackCount = list.size,
                    totalDurationMs = list.sumOf { it.durationMs }
                )
            }
            .sortedBy { it.albumName.lowercase() }
    }

    val artists: Flow<List<ArtistSummary>> = allTracks.map { tracks ->
        tracks.groupBy { it.artist.ifBlank { "Unknown Artist" } }
            .map { (artistName, list) ->
                ArtistSummary(
                    artistName = artistName,
                    artworkUri = list.firstNotNullOfOrNull { it.artworkUri },
                    trackCount = list.size,
                    albumCount = list.map { it.album }.distinct().size
                )
            }
            .sortedBy { it.artistName.lowercase() }
    }

    val folders: Flow<List<FolderSummary>> = allTracks.map { tracks ->
        tracks.groupBy { it.folderPath.ifBlank { it.folderName } }
            .map { (path, list) ->
                FolderSummary(
                    folderPath = path,
                    folderName = list.firstOrNull()?.folderName ?: "Music",
                    trackCount = list.size,
                    artworkUri = list.firstNotNullOfOrNull { it.artworkUri }
                )
            }
            .sortedBy { it.folderName.lowercase() }
    }

    fun observePlaylist(playlistId: String): Flow<PlaylistEntity?> =
        playlistDao.observePlaylist(playlistId)

    fun observePlaylistTracks(playlistId: String): Flow<List<TrackEntity>> =
        playlistDao.observeTracksForPlaylist(playlistId)



    suspend fun recordTrackPlayed(trackId: String) {
        trackDao.recordPlay(trackId)
    }

    // ---- Listening history (on-device only; feeds Explore recommendations) ----
    suspend fun recordListen(event: ListenEventEntity) {
        listenDao.insert(event)
        // Keep about half a year of history: plenty for taste, bounded on disk
        listenDao.deleteOlderThan(System.currentTimeMillis() - LISTEN_HISTORY_MS)
    }

    val listenCount: Flow<Int> = listenDao.observeCount()

    suspend fun recentListens(sinceMs: Long): List<ListenEventEntity> = listenDao.recent(sinceMs)

    suspend fun userPlaylistTrackIds(): List<String> = playlistDao.userPlaylistTrackIds()

    suspend fun createPlaylist(name: String, description: String = ""): String {
        val id = "user_pl_${UUID.randomUUID()}"
        playlistDao.upsertPlaylist(
            PlaylistEntity(
                playlistId = id,
                name = name.trim().ifBlank { "My Playlist" },
                description = description.trim(),
                source = PlaylistSource.USER_CREATED
            )
        )
        return id
    }

    suspend fun addTrackToPlaylist(playlistId: String, trackId: String) {
        playlistDao.addTrackToPlaylist(playlistId, trackId)
        ensurePlaylistCover(playlistId, listOf(trackId))
    }

    suspend fun addTracksToPlaylist(playlistId: String, trackIds: List<String>) {
        if (trackIds.isEmpty()) return
        playlistDao.addTracksToPlaylist(playlistId, trackIds)
        ensurePlaylistCover(playlistId, trackIds)
    }

    private suspend fun ensurePlaylistCover(playlistId: String, addedTrackIds: List<String>) {
        val playlist = playlistDao.getPlaylistById(playlistId) ?: return
        if (!playlist.coverImagePath.isNullOrBlank()) return
        for (id in addedTrackIds) {
            val art = trackDao.getTrackById(id)?.artworkUri
            if (!art.isNullOrBlank()) {
                playlistDao.updatePlaylistCover(playlistId, art)
                break
            }
        }
    }

    suspend fun reorderPlaylist(playlistId: String, orderedTrackIds: List<String>) =
        playlistDao.reorder(playlistId, orderedTrackIds)

    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        playlistDao.removeTrackFromPlaylist(playlistId, trackId)
    }

    suspend fun removeTracksFromPlaylist(playlistId: String, trackIds: List<String>) {
        if (trackIds.isEmpty()) return
        playlistDao.removeTracksFromPlaylist(playlistId, trackIds)
    }

    suspend fun deleteTracksByIds(trackIds: List<String>) {
        if (trackIds.isEmpty()) return
        trackDao.deleteTracksByIds(trackIds)
    }

    suspend fun deletePlaylist(playlistId: String) {
        playlistDao.deletePlaylist(playlistId)
    }

    suspend fun clearCompletedDownloads() {
        downloadDao.clearCompleted()
    }
}

private const val LISTEN_HISTORY_MS = 180L * 24 * 60 * 60 * 1000
