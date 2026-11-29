package com.audiofy.app.data.storage

import android.content.Context
import android.net.Uri
import com.audiofy.app.data.importer.AudioTagger
import com.audiofy.app.data.importer.YouTubeAudioResolver
import com.audiofy.app.data.local.TrackDao
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.OnlineSearchItem
import com.audiofy.app.data.model.TrackSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

/**
 * Restores cover art for downloaded songs that have none, most often after a reinstall wiped the
 * app's private artwork cache and the file itself could not carry an embedded cover (WEBM/OPUS).
 * Looks the song up in the catalog and caches the best match's artwork.
 */
@Singleton
class ArtworkRepairer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val trackDao: TrackDao,
    private val youtubeResolver: YouTubeAudioResolver,
    private val audioTagger: AudioTagger,
    private val mediaStoreWriter: MediaStoreWriter
) {
    private val attempted = context.getSharedPreferences("artwork_repair", Context.MODE_PRIVATE)
    private val running = Mutex()

    suspend fun repairMissing() = withContext(Dispatchers.IO) {
        if (!running.tryLock()) return@withContext
        try {
            val now = System.currentTimeMillis()
            val candidates = trackDao.getAllOnce()
                .filter { it.artworkUri.isNullOrBlank() && it.source != TrackSource.LOCAL_STORAGE }
                .filter { now - attempted.getLong(it.trackId, 0L) > RETRY_AFTER_MS }
                .take(MAX_PER_RUN)
            if (candidates.isEmpty()) return@withContext

            val gate = Semaphore(PARALLELISM)
            coroutineScope {
                candidates.map { track ->
                    async { gate.withPermit { repairOne(track) } }
                }.awaitAll()
            }
        } finally {
            running.unlock()
        }
    }

    private suspend fun repairOne(track: TrackEntity) {
        val (artist, title) = TrackTextHeuristics.lookupCandidates(track.artist, track.title).first()
        val query = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" ")
        if (query.isBlank()) return

        val matches = runCatching { youtubeResolver.searchMusicCatalog(query).tracks }.getOrNull().orEmpty()
            .ifEmpty { runCatching { youtubeResolver.searchYouTube(query).tracks }.getOrNull().orEmpty() }
        val best = pickBestMatch(matches, track.durationMs)

        val cover = mediaStoreWriter.getArtworkCacheFile("rep_${track.trackId}")
        val saved = best?.coverUrl?.takeIf { it.isNotBlank() }?.let { audioTagger.downloadCoverImage(it, cover) } == true
        if (saved) {
            trackDao.updateArtwork(track.trackId, Uri.fromFile(cover).toString())
        }
        attempted.edit().putLong(track.trackId, System.currentTimeMillis()).apply()
    }

    private companion object {
        const val PARALLELISM = 2
        const val MAX_PER_RUN = 80
        const val RETRY_AFTER_MS = 3L * 24 * 60 * 60 * 1000 // retry misses after 3 days

        /** Among the first few results, prefer the one whose length matches the file (within 10 s). */
        fun pickBestMatch(results: List<OnlineSearchItem>, durationMs: Long): OnlineSearchItem? {
            val top = results.take(5).filter { it.coverUrl.isNotBlank() }
            if (durationMs <= 0L) return top.firstOrNull()
            return top.filter { it.durationMs > 0L && abs(it.durationMs - durationMs) <= 10_000L }
                .minByOrNull { abs(it.durationMs - durationMs) }
                ?: top.firstOrNull()
        }
    }
}
