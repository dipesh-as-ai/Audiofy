package com.audiofy.app.data.repository

import com.audiofy.app.data.home.HomePlaylists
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
import com.audiofy.app.data.model.TrackSource
import com.audiofy.app.data.recs.RecKeys
import com.audiofy.app.data.stream.StreamTracks
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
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

    /** Home's "Your playlists": Liked Songs, then the ones you play most recently and most (max 6). */
    val homePlaylists: Flow<List<PlaylistWithCount>> = playlistDao.observePlaylistUsage()
        .map { HomePlaylists.top(it, LIKED_SONGS) }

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

    /**
     * Adds songs to a playlist; streamed songs (not downloaded) are saved as stream tracks first,
     * so a playlist can hold both.
     */
    suspend fun addTrackEntitiesToPlaylist(playlistId: String, tracks: List<TrackEntity>) {
        if (tracks.isEmpty()) return
        saveStreams(tracks)
        addTracksToPlaylist(playlistId, tracks.map { it.trackId })
    }

    private suspend fun saveStreams(tracks: List<TrackEntity>) {
        val streams = tracks.filter { StreamTracks.isStream(it) }.map { StreamTracks.upgradeLegacy(it) }
        if (streams.isNotEmpty()) trackDao.upsertTracks(streams)
    }

    // ---- Liked Songs (the heart) ----
    val likedTracks: Flow<List<TrackEntity>> = playlistDao.observeTracksInPlaylistsNamed(LIKED_SONGS)

    suspend fun likedSongsPlaylistId(): String =
        playlistDao.findPlaylistByName(LIKED_SONGS)?.playlistId ?: createPlaylist(LIKED_SONGS)

    /** Adds the song to Liked Songs, or removes it (and any copy of the same song) if it's there. */
    suspend fun toggleLiked(track: TrackEntity): Boolean {
        val playlistId = likedSongsPlaylistId()
        val liked = likedTracks.first()
        val matches = liked.filter { LikedMatch.sameSong(it, track) }.map { it.trackId }
        return if (matches.isNotEmpty()) {
            playlistDao.removeTracksFromPlaylist(playlistId, matches)
            pruneOrphanStreams()
            false
        } else {
            val toSave = if (StreamTracks.isStream(track)) StreamTracks.upgradeLegacy(track) else track
            addTrackEntitiesToPlaylist(playlistId, listOf(toSave))
            true
        }
    }

    /** Stream tracks that are in no playlist any more are forgotten. */
    suspend fun pruneOrphanStreams() {
        val ids = trackDao.orphanStreamIds()
        if (ids.isNotEmpty()) trackDao.deleteTracksByIds(ids)
    }

    /**
     * After a streamed song is downloaded, its playlist entries switch to the downloaded file
     * (same position) and the stream track is removed.
     */
    suspend fun reconcileDownloadedStreams() {
        for (stream in trackDao.getStreamTracks()) {
            val downloaded = trackDao.getTrackById(StreamTracks.downloadedIdFor(stream.trackId))
                ?.takeIf { it.source != TrackSource.STREAM }
                ?: trackDao.findByArtistAndTitle(stream.artist, stream.title)
                ?: continue
            playlistDao.replaceTrackEverywhere(stream.trackId, downloaded.trackId)
            trackDao.deleteTrackById(stream.trackId)
        }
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
        pruneOrphanStreams()
    }

    suspend fun removeTracksFromPlaylist(playlistId: String, trackIds: List<String>) {
        if (trackIds.isEmpty()) return
        playlistDao.removeTracksFromPlaylist(playlistId, trackIds)
        pruneOrphanStreams()
    }

    suspend fun deleteTracksByIds(trackIds: List<String>) {
        if (trackIds.isEmpty()) return
        trackDao.deleteTracksByIds(trackIds)
    }

    /** Deletes a playlist (its songs stay in the library). Liked Songs is never deleted: returns false. */
    suspend fun deletePlaylist(playlistId: String): Boolean {
        val playlist = playlistDao.getPlaylistById(playlistId)
        if (playlist != null && isLikedSongs(playlist.name)) return false
        playlistDao.deletePlaylist(playlistId)
        pruneOrphanStreams()
        return true
    }

    fun isLikedSongs(name: String): Boolean = name.equals(LIKED_SONGS, ignoreCase = true)

    suspend fun clearCompletedDownloads() {
        downloadDao.clearCompleted()
    }

    /** Cancels a queued or running download (a running one stops before its file is saved). */
    suspend fun cancelDownload(jobId: String) {
        downloadDao.deleteJob(jobId)
    }
}

/** The heart's playlist. It can't be deleted (that would wipe every like). */
const val LIKED_SONGS = "Liked Songs"
private const val LISTEN_HISTORY_MS = 180L * 24 * 60 * 60 * 1000

/** Two tracks are the same song if they share an id (ignoring stream/download prefixes) or title + artist. */
object LikedMatch {
    fun sameSong(a: TrackEntity, b: TrackEntity): Boolean {
        if (StreamTracks.downloadedIdFor(a.trackId).removePrefix("preview_") ==
            StreamTracks.downloadedIdFor(b.trackId).removePrefix("preview_")) return true
        return RecKeys.songKey(a.title, a.artist) == RecKeys.songKey(b.title, b.artist)
    }
}
