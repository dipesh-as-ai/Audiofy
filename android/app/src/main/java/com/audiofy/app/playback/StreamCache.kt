package com.audiofy.app.playback

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.audiofy.app.data.stream.StreamTracks
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the audio of streamed songs on disk (least recently played evicted first), so replaying,
 * seeking back or repeating a song doesn't download it again, and recently played songs still play
 * offline. Keyed by the song's `audiofy-stream://` link, not the expiring YouTube URL.
 */
@OptIn(UnstableApi::class)
@Singleton
class StreamCache @Inject constructor(
    @ApplicationContext private val context: Context,
    private val streamResolver: StreamResolver
) {
    /** One instance per folder for the whole app (Media3 forbids two). */
    private val cache: SimpleCache by lazy {
        SimpleCache(
            File(context.cacheDir, "stream_audio"),
            LeastRecentlyUsedCacheEvictor(MAX_BYTES),
            StandaloneDatabaseProvider(context)
        )
    }

    /**
     * Streams: cache → resolve the `audiofy-stream://` link → network. Files on the phone are read
     * directly (caching them would only waste space).
     */
    fun dataSourceFactory(): DataSource.Factory {
        val direct = DefaultDataSource.Factory(context)
        val streams = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(ResolvingDataSource.Factory(direct, streamResolver.dataSourceResolver()))
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        return DataSource.Factory { RoutingDataSource(streams.createDataSource(), direct.createDataSource()) }
    }

    /** Bytes held now (for Settings). */
    fun sizeBytes(): Long = runCatching { cache.cacheSpace }.getOrDefault(0L)

    /** Settings → Clear stream cache. */
    fun clear() {
        runCatching { cache.keys.toList().forEach { cache.removeResource(it) } }
    }

    companion object {
        const val MAX_BYTES = 512L * 1024 * 1024
    }
}

/** Sends `audiofy-stream://` links to the cached source and everything else to the plain one. */
@OptIn(UnstableApi::class)
private class RoutingDataSource(
    private val stream: DataSource,
    private val local: DataSource
) : DataSource {
    private var active: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        stream.addTransferListener(transferListener)
        local.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val source = if (dataSpec.uri.scheme == StreamTracks.SCHEME) stream else local
        active = source
        return source.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        active?.read(buffer, offset, length) ?: throw IllegalStateException("Not opened")

    override fun getUri(): Uri? = active?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = active?.responseHeaders ?: emptyMap()

    override fun close() {
        try {
            active?.close()
        } finally {
            active = null
        }
    }
}
