package com.audiofy.app.data.importer

import android.content.Context
import android.net.Uri
import com.audiofy.app.data.local.DownloadDao
import com.audiofy.app.data.local.DownloadJobEntity
import com.audiofy.app.data.local.PlaylistDao
import com.audiofy.app.data.local.TrackDao
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.DownloadStatus
import com.audiofy.app.data.model.TrackSource
import com.audiofy.app.data.storage.MediaStoreWriter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloadProcessor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val downloadDao: DownloadDao,
    private val trackDao: TrackDao,
    private val playlistDao: PlaylistDao,
    private val youtubeResolver: YouTubeAudioResolver,
    private val streamUrlCache: StreamUrlCache,
    private val audioTagger: AudioTagger,
    private val mediaStoreWriter: MediaStoreWriter
) {
    suspend fun processJob(job: DownloadJobEntity, ioScope: CoroutineScope) {
        var tempFile: File? = null
        try {
            // 1. Check cache/dedup first
            val existing = (job.spotifyTrackId.takeIf { it.isNotBlank() }?.let { id ->
                trackDao.getBySpotifyId(id) ?: trackDao.getTrackById(id)
            }) ?: trackDao.findByArtistAndTitle(job.artist, job.title)
            if (existing != null) {
                job.playlistId?.let { plId ->
                    playlistDao.addTrackToPlaylist(plId, existing.trackId, job.trackNumber - 1)
                }
                downloadDao.markCompleted(job.jobId, DownloadStatus.CACHED, existing.filePath)
                return
            }

            // 2. Check cached preview stream first, else resolve directly or search M4A -> MP4
            downloadDao.updateProgress(job.jobId, DownloadStatus.RESOLVING, 5)
            val cacheKeys = StreamUrlCache.buildKeys(job.spotifyTrackId, job.sourceUrl, job.artist, job.title)
            val resolved = streamUrlCache.get(cacheKeys) ?: run {
                val fresh = if (YouTubeAudioResolver.isYouTubeUrl(job.sourceUrl) &&
                    !YouTubeAudioResolver.isYouTubePlaylistUrl(job.sourceUrl)
                ) {
                    youtubeResolver.resolveDirectVideoStream(job.sourceUrl, job.title)
                } else {
                    youtubeResolver.resolveBestAudioOrMp4Stream(
                        title = job.title,
                        artist = job.artist,
                        expectedDurationMs = job.durationMs
                    )
                }
                streamUrlCache.put(cacheKeys, fresh)
                fresh
            }

            val ext = resolved.formatSuffix.ifBlank { "m4a" }
            val currentTemp = File(context.cacheDir, "dl_${job.jobId}.$ext")
            tempFile = currentTemp

            // 3. Download stream to cache with throttled Room progress updates
            downloadDao.updateProgress(job.jobId, DownloadStatus.DOWNLOADING, 10)
            var lastSavedPct = 10
            var lastUpdateMs = 0L

            youtubeResolver.downloadStreamToFile(resolved.streamUrl, currentTemp) { pct ->
                val mappedPct = 10 + (pct * 0.78f).toInt()
                val now = System.currentTimeMillis()
                if (mappedPct - lastSavedPct >= 5 || now - lastUpdateMs >= 450L || pct >= 99) {
                    lastSavedPct = mappedPct
                    lastUpdateMs = now
                    ioScope.launch(Dispatchers.IO) {
                        downloadDao.updateProgress(job.jobId, DownloadStatus.DOWNLOADING, mappedPct)
                    }
                }
            }

            if (!currentTemp.exists() || currentTemp.length() < 10_000L) {
                throw IllegalStateException("Downloaded audio file is empty or corrupt.")
            }

            // 4. Download cover artwork & embed tags
            downloadDao.updateProgress(job.jobId, DownloadStatus.TAGGING, 92)
            val artworkFile = mediaStoreWriter.getArtworkCacheFile("track_${job.spotifyTrackId.ifBlank { job.jobId }}")
            val hasCover = if (artworkFile.exists() && artworkFile.length() > 256L) {
                true
            } else {
                audioTagger.downloadCoverImage(job.coverUrl, artworkFile)
            }

            audioTagger.embedMetadata(
                audioFile = currentTemp,
                title = job.title,
                artist = job.artist,
                album = job.playlistName,
                trackNumber = job.trackNumber,
                coverFile = if (hasCover) artworkFile else null
            )

            // 5. Save M4A (Music/Audiofy) or MP4 fallback (Download/Audiofy) via Scoped Storage
            val safeFileBase = "${job.artist} - ${job.title}"
            val saved = mediaStoreWriter.saveTrackToAudiofyLibrary(
                sourceTempFile = currentTemp,
                playlistFolderName = job.playlistName,
                fileNameWithoutExt = safeFileBase,
                extension = ext,
                title = job.title,
                artist = job.artist,
                album = job.playlistName,
                durationMs = job.durationMs
            )

            // 6. Insert TrackEntity into Room & link to Playlist
            val isYouTubeImport = YouTubeAudioResolver.isYouTubeUrl(job.sourceUrl) ||
                job.spotifyTrackId.startsWith("yt_") ||
                job.playlistName.equals("YouTube Singles", ignoreCase = true) // legacy folder name (<= 1.0.0)
            val trackId = if (isYouTubeImport) {
                val base = job.spotifyTrackId.ifBlank { job.jobId }
                if (base.startsWith("yt_")) base else "yt_$base"
            } else {
                "sp_${job.spotifyTrackId.ifBlank { job.jobId }}"
            }
            val trackEntity = TrackEntity(
                trackId = trackId,
                spotifyTrackId = job.spotifyTrackId.ifBlank { null },
                title = job.title,
                artist = job.artist,
                album = job.playlistName,
                albumArtist = job.artist,
                durationMs = job.durationMs,
                trackNumber = job.trackNumber,
                filePath = saved.filePath,
                contentUri = saved.contentUri,
                folderPath = saved.folderPath,
                folderName = saved.folderName,
                artworkUri = if (hasCover) Uri.fromFile(artworkFile).toString() else null,
                source = if (isYouTubeImport) TrackSource.YOUTUBE_IMPORT else TrackSource.SPOTIFY_IMPORT,
                dateAdded = System.currentTimeMillis(),
                fileSizeBytes = saved.sizeBytes,
                sourceUrl = resolved.sourceUrl.ifBlank {
                    job.sourceUrl.takeIf { YouTubeAudioResolver.isYouTubeUrl(it) }?.let(YouTubeAudioResolver::normalizeVideoUrl)
                }
            )
            trackDao.upsertTrack(trackEntity)

            job.playlistId?.let { plId ->
                playlistDao.addTrackToPlaylist(plId, trackId, job.trackNumber - 1)
                if (hasCover) {
                    val pl = playlistDao.getPlaylistById(plId)
                    if (pl != null && pl.coverImagePath.isNullOrBlank()) {
                        playlistDao.updatePlaylistCover(plId, Uri.fromFile(artworkFile).toString())
                    }
                }
            }

            downloadDao.markCompleted(job.jobId, DownloadStatus.COMPLETED, saved.filePath)
        } catch (ce: CancellationException) {
            // Service stopped mid-download: leave the job in its in-flight state so
            // resetInterruptedJobs() re-queues it on the next start instead of marking it FAILED.
            throw ce
        } catch (t: Throwable) {
            downloadDao.updateProgress(
                jobId = job.jobId,
                status = DownloadStatus.FAILED,
                progress = 0,
                error = t.message ?: "Download failed"
            )
        } finally {
            tempFile?.let { f ->
                if (f.exists()) f.delete()
            }
        }
    }
}
