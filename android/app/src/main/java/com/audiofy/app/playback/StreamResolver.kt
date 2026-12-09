package com.audiofy.app.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ResolvingDataSource
import com.audiofy.app.data.importer.StreamUrlCache
import com.audiofy.app.data.importer.YouTubeAudioResolver
import com.audiofy.app.data.stream.StreamTracks
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns `audiofy-stream://` links into real audio URLs at the moment the player opens them
 * (on ExoPlayer's loading thread), so streamed songs can sit in any queue or playlist.
 */
@Singleton
class StreamResolver @Inject constructor(
    private val youtube: YouTubeAudioResolver,
    private val cache: StreamUrlCache
) {
    fun resolve(info: StreamTracks.StreamInfo): String =
        youtube.resolvePreviewStream(
            trackId = info.id,
            title = info.title,
            artist = info.artist,
            expectedDurationMs = info.durationMs,
            directSourceUrl = info.sourceUrl.ifBlank { null }
        ).streamUrl

    private val prefetchScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO)
    private val inFlight = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /**
     * Finds the audio link of a streamed song ahead of time (the next song in the queue), so it starts
     * at once instead of after a few seconds of looking it up. Errors are ignored: playback looks again.
     */
    fun prefetch(contentUri: String?) {
        if (contentUri == null || !StreamTracks.isStreamUri(contentUri)) return
        val info = StreamTracks.parse(contentUri) ?: return
        if (!inFlight.add(contentUri)) return
        prefetchScope.launch {
            try {
                runCatching { resolve(info) }
            } finally {
                inFlight.remove(contentUri)
            }
        }
    }

    /** Drops the cached link of a stream that failed, so a retry fetches a fresh one. */
    fun invalidate(contentUri: String) {
        val info = StreamTracks.parse(contentUri) ?: return
        cache.remove(StreamUrlCache.buildKeys(info.id, info.sourceUrl.ifBlank { null }, info.artist, info.title))
    }

    @OptIn(UnstableApi::class)
    fun dataSourceResolver(): ResolvingDataSource.Resolver = ResolvingDataSource.Resolver { spec ->
        if (spec.uri.scheme != StreamTracks.SCHEME) return@Resolver spec
        val info = StreamTracks.parse(spec.uri.toString()) ?: throw IOException("Bad stream link")
        val url = try {
            resolve(info)
        } catch (e: Exception) {
            throw IOException("Couldn't stream \"${info.title}\": ${e.message ?: "no audio found"}", e)
        }
        spec.withUri(Uri.parse(url))
    }
}
