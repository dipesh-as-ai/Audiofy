package com.audiofy.app.data.importer

import android.content.Context
import android.net.Uri
import com.audiofy.app.data.local.DownloadDao
import com.audiofy.app.data.local.DownloadJobEntity
import com.audiofy.app.data.local.PlaylistDao
import com.audiofy.app.data.local.PlaylistEntity
import com.audiofy.app.data.local.TrackDao
import com.audiofy.app.data.model.DownloadStatus
import com.audiofy.app.data.model.PlaylistSource
import com.audiofy.app.data.model.SpotifyEntityType
import com.audiofy.app.data.model.SpotifyMetadata
import com.audiofy.app.data.model.SpotifyTrackMeta
import com.audiofy.app.data.storage.MediaStoreWriter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ImportManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playlistDao: PlaylistDao,
    private val trackDao: TrackDao,
    private val downloadDao: DownloadDao,
    private val audioTagger: AudioTagger,
    private val mediaStoreWriter: MediaStoreWriter
) {
    /**
     * Persists the Spotify playlist (for playlists/albums/artists), downloads cover art,
     * creates DownloadJob rows, and starts the foreground AudiofyDownloadService.
     */
    suspend fun enqueueSpotifyImport(metadata: SpotifyMetadata): String = withContext(Dispatchers.IO) {
        val batchId = UUID.randomUUID().toString()
        val isCollection = metadata.type != SpotifyEntityType.TRACK || metadata.tracks.size > 1
        val isYouTubeSource = YouTubeAudioResolver.isYouTubeUrl(metadata.originalUrl) ||
            metadata.id.startsWith("ytpl_") ||
            metadata.id.startsWith("yt_")
        val folderName = when {
            isCollection -> metadata.title
            isYouTubeSource -> "YouTube Singles"
            else -> "Spotify Singles"
        }

        var targetPlaylistId: String? = null
        if (isCollection) {
            val existingPlaylist = playlistDao.getBySpotifyPlaylistId(metadata.id)
            val playlistId = existingPlaylist?.playlistId
                ?: if (isYouTubeSource) "yt_pl_${metadata.id}" else "sp_pl_${metadata.id}"
            targetPlaylistId = playlistId

            val coverFile = mediaStoreWriter.getArtworkCacheFile("pl_${metadata.id}")
            val hasCover = if (coverFile.exists() && coverFile.length() > 256L) {
                true
            } else {
                audioTagger.downloadCoverImage(metadata.coverUrl, coverFile)
            }

            val coverUri = (if (hasCover) Uri.fromFile(coverFile).toString() else metadata.coverUrl.ifBlank { null })
                ?: existingPlaylist?.coverImagePath

            playlistDao.upsertPlaylist(
                PlaylistEntity(
                    playlistId = playlistId,
                    spotifyPlaylistId = metadata.id,
                    name = metadata.title,
                    description = metadata.subtitle.ifBlank {
                        existingPlaylist?.description?.takeIf { it.isNotBlank() }
                            ?: if (isYouTubeSource) "Imported from YouTube" else "Imported from Spotify"
                    },
                    coverImagePath = coverUri,
                    source = if (isYouTubeSource) PlaylistSource.YOUTUBE_IMPORT else PlaylistSource.SPOTIFY_IMPORT,
                    spotifyUrl = metadata.originalUrl.ifBlank { existingPlaylist?.spotifyUrl.orEmpty() },
                    createdAt = existingPlaylist?.createdAt ?: System.currentTimeMillis(),
                    updatedAt = System.currentTimeMillis()
                )
            )
        }

        val jobsToQueue = mutableListOf<DownloadJobEntity>()
        val existingJobs = mutableListOf<DownloadJobEntity>()

        for (track in metadata.tracks) {
            val existingTrack = (track.trackId.takeIf { it.isNotBlank() }?.let { id ->
                trackDao.getBySpotifyId(id) ?: trackDao.getTrackById(id)
            }) ?: trackDao.findByArtistAndTitle(track.artist, track.title)

            val jobId = "${batchId}_${track.index}_${track.trackId.ifBlank { UUID.randomUUID().toString() }}"

            if (existingTrack != null) {
                targetPlaylistId?.let { plId ->
                    playlistDao.addTrackToPlaylist(plId, existingTrack.trackId, track.index - 1)
                }
                existingJobs += DownloadJobEntity(
                    jobId = jobId,
                    batchId = batchId,
                    playlistId = targetPlaylistId,
                    playlistName = folderName,
                    spotifyTrackId = track.trackId,
                    title = track.title,
                    artist = track.artist,
                    durationMs = track.durationMs,
                    trackNumber = track.index,
                    coverUrl = track.coverUrl.ifBlank { metadata.coverUrl },
                    sourceUrl = track.trackUrl.ifBlank { track.uri },
                    status = DownloadStatus.CACHED,
                    progressPercent = 100,
                    outputFilePath = existingTrack.filePath
                )
            } else {
                jobsToQueue += DownloadJobEntity(
                    jobId = jobId,
                    batchId = batchId,
                    playlistId = targetPlaylistId,
                    playlistName = folderName,
                    spotifyTrackId = track.trackId,
                    title = track.title,
                    artist = track.artist,
                    durationMs = track.durationMs,
                    trackNumber = track.index,
                    coverUrl = track.coverUrl.ifBlank { metadata.coverUrl },
                    sourceUrl = track.trackUrl.ifBlank { track.uri },
                    status = DownloadStatus.QUEUED,
                    progressPercent = 0
                )
            }
        }

        downloadDao.upsertJobs(existingJobs + jobsToQueue)

        if (jobsToQueue.isNotEmpty()) {
            AudiofyDownloadService.start(context)
        }

        batchId
    }

    suspend fun enqueueSingleTrack(
        title: String,
        artist: String,
        trackId: String,
        durationMs: Long,
        coverUrl: String,
        sourceUrl: String
    ): String {
        val meta = SpotifyMetadata(
            type = SpotifyEntityType.TRACK,
            id = trackId.ifBlank { UUID.randomUUID().toString() },
            title = title,
            subtitle = artist,
            coverUrl = coverUrl,
            tracks = listOf(
                SpotifyTrackMeta(
                    index = 1,
                    title = title,
                    artist = artist,
                    durationMs = durationMs,
                    durationStr = SpotifyEmbedClient.formatDuration(durationMs),
                    uri = sourceUrl,
                    trackId = trackId,
                    trackUrl = sourceUrl,
                    coverUrl = coverUrl
                )
            ),
            originalUrl = sourceUrl
        )
        return enqueueSpotifyImport(meta)
    }

    suspend fun retryJob(jobId: String) = withContext(Dispatchers.IO) {
        downloadDao.getJobById(jobId) ?: return@withContext
        downloadDao.updateProgress(jobId, DownloadStatus.QUEUED, 0, null)
        AudiofyDownloadService.start(context)
    }

    suspend fun retryAllFailed() = withContext(Dispatchers.IO) {
        downloadDao.markAllFailedAsQueued()
        if (downloadDao.getPendingQueuedJobs().isNotEmpty()) {
            AudiofyDownloadService.start(context)
        }
    }
}
