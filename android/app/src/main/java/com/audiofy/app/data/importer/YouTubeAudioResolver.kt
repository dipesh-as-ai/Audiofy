package com.audiofy.app.data.importer

import com.audiofy.app.data.model.OnlineSearchItem
import com.audiofy.app.data.model.OnlineSearchResults
import com.audiofy.app.data.model.OnlineSearchSource
import com.audiofy.app.data.model.SpotifyEntityType
import com.audiofy.app.data.model.SpotifyMetadata
import com.audiofy.app.data.model.SpotifyTrackMeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NpRequest
import org.schabi.newpipe.extractor.downloader.Response as NpResponse
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.VideoStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

class OkHttpNewPipeDownloader(
    private val client: OkHttpClient
) : Downloader() {
    @Throws(IOException::class, ReCaptchaException::class)
    override fun execute(request: NpRequest): NpResponse {
        val builder = okhttp3.Request.Builder()
            .url(request.url())
            .header("User-Agent", SpotifyEmbedClient.DEFAULT_USER_AGENT)
            .header("Accept-Language", "en-US,en;q=0.9")

        request.headers().forEach { (key, values) ->
            values.forEach { value ->
                builder.addHeader(key, value)
            }
        }

        val dataToSend = request.dataToSend()
        when (request.httpMethod().uppercase()) {
            "POST" -> builder.post((dataToSend ?: ByteArray(0)).toRequestBody(null))
            "HEAD" -> builder.head()
            else -> builder.get()
        }

        client.newCall(builder.build()).execute().use { resp ->
            if (resp.code == 429) {
                throw ReCaptchaException("reCaptcha Challenge requested", request.url())
            }
            val bodyStr = resp.body?.string().orEmpty()
            return NpResponse(
                resp.code,
                resp.message,
                resp.headers.toMultimap(),
                bodyStr,
                resp.request.url.toString()
            )
        }
    }
}

sealed interface YouTubeExtractResult {
    data class SingleSong(
        val trackId: String,
        val title: String,
        val artist: String,
        val thumbnailUrl: String,
        val durationMs: Long,
        val watchUrl: String,
        val formatSummary: String,
        val playlistId: String? = null,
        val playlistUrl: String? = null
    ) : YouTubeExtractResult

    data class Playlist(val metadata: SpotifyMetadata) : YouTubeExtractResult
}

@Singleton
class YouTubeAudioResolver @Inject constructor(
    private val httpClient: OkHttpClient,
    private val streamUrlCache: StreamUrlCache
) {
    private val initialized = AtomicBoolean(false)

    fun ensureInitialized() {
        if (initialized.compareAndSet(false, true)) {
            NewPipe.init(OkHttpNewPipeDownloader(httpClient))
        }
    }

    data class ResolvedStream(
        val streamUrl: String,
        val averageBitrate: Int,
        val formatSuffix: String,
        val matchedTitle: String,
        val isMp4Fallback: Boolean = false
    )

    /**
     * Ported from Scrapper/youtube.py: extracts only song audio info + high-res thumbnail
     * for single videos, or scrapes the full playlist when given a playlist URL.
     */
    fun extractYouTubeSongOrPlaylist(rawInput: String): YouTubeExtractResult {
        ensureInitialized()
        val url = extractFirstYouTubeUrl(rawInput)
            ?: throw IllegalArgumentException("Please enter a valid YouTube song or playlist URL.")

        if (isYouTubePlaylistUrl(url)) {
            return YouTubeExtractResult.Playlist(extractCatalogPlaylistMetadata(url))
        }

        val watchUrl = normalizeVideoUrl(url)
        val playlistId = extractPlaylistId(url)
        val playlistUrl = playlistId?.let { "https://www.youtube.com/playlist?list=$it" }

        val info = StreamInfo.getInfo(ServiceList.YouTube, watchUrl)
        val selected = selectPreferredStream(info, info.name ?: "YouTube Song")
            ?: throw IllegalStateException("No downloadable M4A/MP4 audio stream found for this video.")

        val videoId = info.id?.takeIf { it.isNotBlank() } ?: extractVideoId(watchUrl).orEmpty()
        val bestThumb = info.thumbnails.maxByOrNull { it.width }?.url?.takeIf { it.isNotBlank() }
            ?: if (videoId.isNotBlank()) "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" else ""

        val formatSummary = if (selected.isMp4Fallback) {
            "MP4 Fallback"
        } else {
            val kbps = if (selected.averageBitrate > 0) "${selected.averageBitrate} kbps " else ""
            "${selected.formatSuffix.uppercase()} ($kbps Audio)".trim()
        }

        return YouTubeExtractResult.SingleSong(
            trackId = if (videoId.isNotBlank()) "yt_$videoId" else "yt_${watchUrl.hashCode()}",
            title = info.name.ifBlank { "YouTube Song" },
            artist = info.uploaderName.orEmpty().ifBlank { "YouTube" },
            thumbnailUrl = bestThumb,
            durationMs = info.duration.coerceAtLeast(0L) * 1000L,
            watchUrl = watchUrl,
            formatSummary = formatSummary,
            playlistId = playlistId,
            playlistUrl = playlistUrl
        )
    }

    /**
     * Resolves an audio stream for online previewing (checking StreamUrlCache first)
     * and caches it for instant subsequent downloading.
     */
    fun resolvePreviewStream(
        trackId: String?,
        title: String,
        artist: String,
        expectedDurationMs: Long,
        directSourceUrl: String?
    ): ResolvedStream {
        val keys = StreamUrlCache.buildKeys(trackId, directSourceUrl, artist, title)
        streamUrlCache.get(keys)?.let { return it }

        val resolved = if (!directSourceUrl.isNullOrBlank() &&
            isYouTubeUrl(directSourceUrl) &&
            !isYouTubePlaylistUrl(directSourceUrl)
        ) {
            runCatching { resolveDirectVideoStream(directSourceUrl, title) }
                .getOrElse { resolveBestAudioOrMp4Stream(title, artist, expectedDurationMs) }
        } else {
            resolveBestAudioOrMp4Stream(title, artist, expectedDurationMs)
        }
        streamUrlCache.put(keys, resolved)
        return resolved
    }

    /**
     * Fast path when we already know the exact YouTube video URL (skips search completely).
     */
    fun resolveDirectVideoStream(videoUrl: String, fallbackTitle: String): ResolvedStream {
        ensureInitialized()
        val normalized = normalizeVideoUrl(videoUrl)
        val info = StreamInfo.getInfo(ServiceList.YouTube, normalized)
        return selectPreferredStream(info, fallbackTitle)
            ?: throw IllegalStateException("No M4A or MP4 audio stream available for $normalized")
    }

    fun resolveBestAudioOrMp4Stream(
        title: String,
        artist: String,
        expectedDurationMs: Long
    ): ResolvedStream {
        ensureInitialized()

        val primaryArtist = artist.split(",", "&", "feat.", "ft.")
            .firstOrNull()?.trim().orEmpty().ifBlank { artist }

        // Tuned compact search sequence for speed + high accuracy
        val searchSpecs = listOf(
            "$primaryArtist $title" to listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
            "$artist - $title audio" to listOf(YoutubeSearchQueryHandlerFactory.VIDEOS),
            "$title $primaryArtist lyrics" to listOf(YoutubeSearchQueryHandlerFactory.VIDEOS)
        ).distinctBy { "${it.first}|${it.second.joinToString(",")}" }

        val expectedSec = expectedDurationMs / 1000L
        var lastError: Throwable? = null

        for ((query, contentFilters) in searchSpecs) {
            val items: List<StreamInfoItem> = try {
                val extractor = ServiceList.YouTube.getSearchExtractor(query, contentFilters, "")
                extractor.fetchPage()
                extractor.initialPage.items
                    .filterIsInstance<StreamInfoItem>()
                    .take(5)
            } catch (t: Throwable) {
                lastError = t
                emptyList()
            }

            if (items.isEmpty()) continue

            val ranked = items.sortedBy { item ->
                if (expectedSec > 0 && item.duration > 0) {
                    abs(item.duration - expectedSec)
                } else 0L
            }

            for (candidate in ranked.take(3)) {
                if (expectedSec > 20 && candidate.duration > 0 && abs(candidate.duration - expectedSec) > 150) {
                    continue
                }

                val resolved = runCatching {
                    val info = StreamInfo.getInfo(ServiceList.YouTube, candidate.url)
                    selectPreferredStream(info, title)
                }.onFailure { err ->
                    lastError = err
                }.getOrNull()

                if (resolved != null) {
                    return resolved
                }
            }
        }

        throw IllegalStateException(
            "No matching M4A or MP4 stream found for \"$artist - $title\". ${lastError?.message.orEmpty()}".trim()
        )
    }

    /**
     * Dedicated YouTube Search (used by the YouTube tab):
     * Queries standard YouTube VIDEOS and PLAYLISTS in parallel so remixes, Nightcore,
     * slowed+reverb, and covers match YouTube directly without MUSIC_SONGS filtering.
     */
    suspend fun searchYouTube(query: String): OnlineSearchResults = coroutineScope {
        ensureInitialized()
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@coroutineScope OnlineSearchResults(source = OnlineSearchSource.CATALOG_FALLBACK)

        val tracksDeferred = async(Dispatchers.IO) {
            runCatching {
                val vidExt = ServiceList.YouTube.getSearchExtractor(
                    trimmed,
                    listOf(YoutubeSearchQueryHandlerFactory.VIDEOS),
                    ""
                )
                vidExt.fetchPage()
                vidExt.initialPage.items
                    .filterIsInstance<StreamInfoItem>()
                    .take(20)
                    .map { item -> mapStreamItemToSearchResult(item) }
            }.getOrDefault(emptyList())
        }

        val playlistsDeferred = async(Dispatchers.IO) {
            runCatching {
                val ytPlExt = ServiceList.YouTube.getSearchExtractor(
                    trimmed,
                    listOf(YoutubeSearchQueryHandlerFactory.PLAYLISTS),
                    ""
                )
                ytPlExt.fetchPage()
                ytPlExt.initialPage.items
                    .filterIsInstance<PlaylistInfoItem>()
                    .take(12)
                    .map { item -> mapPlaylistItemToSearchResult(item, SpotifyEntityType.PLAYLIST) }
            }.getOrDefault(emptyList())
        }

        OnlineSearchResults(
            tracks = tracksDeferred.await(),
            playlists = playlistsDeferred.await(),
            albums = emptyList(),
            source = OnlineSearchSource.CATALOG_FALLBACK
        )
    }

    /**
     * Music Catalog Search (used as Spotify tab fallback when no Spotify Web API keys are set):
     * Queries YouTube Music songs, playlists, and albums in parallel.
     */
    suspend fun searchMusicCatalog(query: String): OnlineSearchResults = coroutineScope {
        ensureInitialized()
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@coroutineScope OnlineSearchResults(source = OnlineSearchSource.CATALOG_FALLBACK)

        val tracksDeferred = async(Dispatchers.IO) {
            runCatching {
                val ext = ServiceList.YouTube.getSearchExtractor(
                    trimmed,
                    listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
                    ""
                )
                ext.fetchPage()
                ext.initialPage.items
                    .filterIsInstance<StreamInfoItem>()
                    .take(15)
                    .map { item -> mapStreamItemToSearchResult(item) }
            }.getOrDefault(emptyList())
        }

        val playlistsDeferred = async(Dispatchers.IO) {
            runCatching {
                val plExt = ServiceList.YouTube.getSearchExtractor(
                    trimmed,
                    listOf(YoutubeSearchQueryHandlerFactory.MUSIC_PLAYLISTS),
                    ""
                )
                plExt.fetchPage()
                plExt.initialPage.items
                    .filterIsInstance<PlaylistInfoItem>()
                    .take(10)
                    .map { item -> mapPlaylistItemToSearchResult(item, SpotifyEntityType.PLAYLIST) }
            }.getOrDefault(emptyList())
        }

        val albumsDeferred = async(Dispatchers.IO) {
            runCatching {
                val albExt = ServiceList.YouTube.getSearchExtractor(
                    trimmed,
                    listOf(YoutubeSearchQueryHandlerFactory.MUSIC_ALBUMS),
                    ""
                )
                albExt.fetchPage()
                albExt.initialPage.items
                    .filterIsInstance<PlaylistInfoItem>()
                    .take(10)
                    .map { item -> mapPlaylistItemToSearchResult(item, SpotifyEntityType.ALBUM) }
            }.getOrDefault(emptyList())
        }

        OnlineSearchResults(
            tracks = tracksDeferred.await(),
            playlists = playlistsDeferred.await(),
            albums = albumsDeferred.await(),
            source = OnlineSearchSource.CATALOG_FALLBACK
        )
    }

    internal fun mapStreamItemToSearchResult(item: StreamInfoItem): OnlineSearchItem {
        val vidId = extractVideoId(item.url)
        val thumb = item.thumbnails.maxByOrNull { it.width }?.url
            ?: vidId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }
            .orEmpty()
        return OnlineSearchItem(
            id = vidId?.let { "yt_$it" } ?: "yt_${item.url.hashCode()}",
            title = item.name,
            subtitle = item.uploaderName.orEmpty().ifBlank { "YouTube" },
            coverUrl = thumb,
            entityType = SpotifyEntityType.TRACK,
            durationMs = (item.duration.coerceAtLeast(0L)) * 1000L,
            sourceUrl = normalizeVideoUrl(item.url),
            isSpotifyNative = false,
            source = OnlineSearchSource.CATALOG_FALLBACK
        )
    }

    internal fun mapPlaylistItemToSearchResult(
        item: PlaylistInfoItem,
        type: SpotifyEntityType
    ): OnlineSearchItem {
        val thumb = item.thumbnails.maxByOrNull { it.width }?.url.orEmpty()
        val countLabel = if (item.streamCount > 0) " • ${item.streamCount} tracks" else ""
        val fallbackLabel = if (type == SpotifyEntityType.ALBUM) "Album" else "YouTube Playlist"
        return OnlineSearchItem(
            id = extractPlaylistId(item.url) ?: item.url.hashCode().toString(),
            title = item.name,
            subtitle = "${item.uploaderName.orEmpty().ifBlank { fallbackLabel }}$countLabel",
            coverUrl = thumb,
            entityType = type,
            sourceUrl = item.url,
            isSpotifyNative = false,
            source = OnlineSearchSource.CATALOG_FALLBACK
        )
    }

    fun extractCatalogPlaylistMetadata(playlistUrl: String): SpotifyMetadata {
        ensureInitialized()
        val cleanUrl = if (playlistUrl.contains("list=") && !playlistUrl.contains("/playlist")) {
            val plId = extractPlaylistId(playlistUrl)
            if (!plId.isNullOrBlank()) "https://www.youtube.com/playlist?list=$plId" else playlistUrl
        } else {
            playlistUrl
        }

        val info = PlaylistInfo.getInfo(ServiceList.YouTube, cleanUrl)
        val cover = info.thumbnails.maxByOrNull { it.width }?.url.orEmpty()
        val id = extractPlaylistId(cleanUrl) ?: cleanUrl.hashCode().toString()
        val tracks = info.relatedItems.filterIsInstance<StreamInfoItem>().mapIndexed { idx, item ->
            val durMs = item.duration.coerceAtLeast(0L) * 1000L
            val vidId = extractVideoId(item.url)
            val thumb = item.thumbnails.maxByOrNull { it.width }?.url
                ?: vidId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }
                ?: cover
            SpotifyTrackMeta(
                index = idx + 1,
                title = item.name,
                artist = item.uploaderName.orEmpty().ifBlank { info.uploaderName.orEmpty().ifBlank { "YouTube" } },
                durationMs = durMs,
                durationStr = SpotifyEmbedClient.formatDuration(durMs),
                uri = item.url,
                trackId = vidId?.let { "yt_$it" } ?: "yt_$idx",
                trackUrl = item.url,
                coverUrl = thumb
            )
        }
        return SpotifyMetadata(
            type = SpotifyEntityType.PLAYLIST,
            id = "ytpl_$id",
            title = info.name.ifBlank { "YouTube Playlist" },
            subtitle = info.uploaderName.orEmpty(),
            coverUrl = cover.ifBlank { tracks.firstOrNull()?.coverUrl.orEmpty() },
            tracks = tracks,
            originalUrl = cleanUrl,
            mayBeCappedAt100 = false
        )
    }

    internal fun selectPreferredStream(info: StreamInfo, fallbackTitle: String): ResolvedStream? =
        selectPreferredFromLists(
            audioStreams = info.audioStreams,
            videoStreams = info.videoStreams,
            title = info.name.ifBlank { fallbackTitle }
        )

    internal fun selectPreferredFromLists(
        audioStreams: List<AudioStream>,
        videoStreams: List<VideoStream>,
        title: String
    ): ResolvedStream? {
        val bestM4a = selectBestM4aAudioStream(audioStreams)
        if (bestM4a != null) {
            return ResolvedStream(
                streamUrl = bestM4a.content,
                averageBitrate = bestM4a.averageBitrate,
                formatSuffix = "m4a",
                matchedTitle = title,
                isMp4Fallback = false
            )
        }

        val bestMp4 = selectHighestProgressiveMp4(videoStreams)
        if (bestMp4 != null) {
            return ResolvedStream(
                streamUrl = bestMp4.content,
                averageBitrate = bestMp4.bitrate,
                formatSuffix = "mp4",
                matchedTitle = title,
                isMp4Fallback = true
            )
        }

        val anyAudio = audioStreams
            .filter { !it.content.isNullOrBlank() }
            .maxByOrNull { it.averageBitrate }
        if (anyAudio != null) {
            return ResolvedStream(
                streamUrl = anyAudio.content,
                averageBitrate = anyAudio.averageBitrate,
                formatSuffix = anyAudio.format?.suffix ?: "webm",
                matchedTitle = title,
                isMp4Fallback = false
            )
        }

        return null
    }

    private fun selectBestM4aAudioStream(streams: List<AudioStream>): AudioStream? =
        streams
            .filter { it.format == MediaFormat.M4A && !it.content.isNullOrBlank() }
            .maxByOrNull { it.averageBitrate }

    private fun selectHighestProgressiveMp4(streams: List<VideoStream>): VideoStream? =
        streams
            .filter { !it.isVideoOnly && it.format == MediaFormat.MPEG_4 && !it.content.isNullOrBlank() }
            .maxWithOrNull(
                compareBy<VideoStream> { it.bitrate }
                    .thenBy { it.height }
                    .thenBy { it.resolution?.filter(Char::isDigit)?.toIntOrNull() ?: 0 }
            )

    /**
     * High-speed downloader: probes Range 0..512KB first; if the server supports 206 Partial Content
     * (like googlevideo.com), downloads remaining 1MB chunks across 4 parallel connections to bypass
     * per-socket throttling, otherwise streams directly from the initial response with a 64KB buffer.
     */
    fun downloadStreamToFile(
        streamUrl: String,
        destFile: File,
        onProgress: (Int) -> Unit
    ) {
        destFile.parentFile?.mkdirs()
        val firstChunkSize = 512L * 1024L
        val probeReq = okhttp3.Request.Builder()
            .url(streamUrl)
            .header("User-Agent", SpotifyEmbedClient.DEFAULT_USER_AGENT)
            .header("Range", "bytes=0-${firstChunkSize - 1}")
            .build()

        httpClient.newCall(probeReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Audio download HTTP ${resp.code}")
            }
            val body = resp.body ?: throw IOException("Empty audio response body")

            val contentRange = resp.header("Content-Range")
            val totalSize = parseTotalBytesFromContentRange(contentRange) ?: -1L

            // If server returned 206 and file is larger than initial chunk, parallelize remaining ranges
            if (resp.code == 206 && totalSize > firstChunkSize) {
                val firstBytes = body.bytes()
                val downloaded = AtomicLong(firstBytes.size.toLong())
                val lastReported = AtomicInteger(-1)

                RandomAccessFile(destFile, "rw").use { raf ->
                    raf.setLength(totalSize)
                    raf.seek(0L)
                    raf.write(firstBytes)
                }

                reportPct(downloaded.get(), totalSize, lastReported, onProgress)

                val chunkSize = 1024L * 1024L // 1 MB chunks
                val ranges = mutableListOf<Pair<Long, Long>>()
                var cursor = firstBytes.size.toLong()
                while (cursor < totalSize) {
                    val end = minOf(cursor + chunkSize - 1L, totalSize - 1L)
                    ranges += cursor to end
                    cursor = end + 1L
                }

                val pool = Executors.newFixedThreadPool(minOf(4, ranges.size.coerceAtLeast(1)))
                try {
                    val tasks = ranges.map { (start, end) ->
                        Callable {
                            val chunkReq = okhttp3.Request.Builder()
                                .url(streamUrl)
                                .header("User-Agent", SpotifyEmbedClient.DEFAULT_USER_AGENT)
                                .header("Range", "bytes=$start-$end")
                                .build()
                            httpClient.newCall(chunkReq).execute().use { chunkResp ->
                                if (!chunkResp.isSuccessful) {
                                    throw IOException("Chunk download HTTP ${chunkResp.code}")
                                }
                                val chunkBytes = chunkResp.body?.bytes()
                                    ?: throw IOException("Empty chunk body")
                                synchronized(destFile) {
                                    RandomAccessFile(destFile, "rw").use { raf ->
                                        raf.seek(start)
                                        raf.write(chunkBytes)
                                    }
                                }
                                val totalNow = downloaded.addAndGet(chunkBytes.size.toLong())
                                reportPct(totalNow, totalSize, lastReported, onProgress)
                            }
                        }
                    }
                    pool.invokeAll(tasks).forEach { it.get() }
                } finally {
                    pool.shutdownNow()
                }
                return
            }

            // Fallback: single-stream copy with 64 KB buffer (server returned 200 or full small file)
            val totalBytes = body.contentLength()
            var downloadedBytes = 0L
            var lastReportedPct = -1
            body.byteStream().use { input ->
                destFile.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        if (totalBytes > 0) {
                            val pct = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastReportedPct) {
                                lastReportedPct = pct
                                onProgress(pct)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun reportPct(
        downloaded: Long,
        total: Long,
        lastReported: AtomicInteger,
        onProgress: (Int) -> Unit
    ) {
        if (total <= 0L) return
        val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
        val prev = lastReported.get()
        if (pct != prev && lastReported.compareAndSet(prev, pct)) {
            onProgress(pct)
        }
    }

    private fun parseTotalBytesFromContentRange(header: String?): Long? {
        if (header.isNullOrBlank()) return null
        val slash = header.substringAfterLast("/", "")
        return slash.trim().toLongOrNull()
    }

    companion object {
        private val YOUTUBE_URL_REGEX = Regex(
            """https?://(?:www\.|m\.|music\.)?(?:youtube\.com|youtu\.be)/[^\s]+""",
            RegexOption.IGNORE_CASE
        )
        private val SHORT_ID_REGEX = Regex("""youtu\.be/([a-zA-Z0-9_-]{11})""")
        private val SHORTS_ID_REGEX = Regex("""/shorts/([a-zA-Z0-9_-]{11})""")
        private val WATCH_ID_REGEX = Regex("""[?&]v=([a-zA-Z0-9_-]{11})""")
        private val LIST_ID_REGEX = Regex("""[?&]list=([a-zA-Z0-9_-]+)""")

        fun extractFirstYouTubeUrl(rawText: String?): String? {
            if (rawText.isNullOrBlank()) return null
            return YOUTUBE_URL_REGEX.find(rawText.trim())?.value
        }

        fun isYouTubeUrl(rawText: String?): Boolean {
            if (rawText.isNullOrBlank()) return false
            val u = rawText.lowercase()
            return u.contains("youtube.com/") || u.contains("youtu.be/")
        }

        fun isYouTubePlaylistUrl(url: String): Boolean {
            val u = url.lowercase()
            if (!isYouTubeUrl(u)) return false
            if (WATCH_ID_REGEX.containsMatchIn(url) || SHORTS_ID_REGEX.containsMatchIn(url) || SHORT_ID_REGEX.containsMatchIn(url)) {
                return false
            }
            return u.contains("/playlist") || u.contains("list=")
        }

        fun extractPlaylistId(url: String?): String? =
            url?.let { LIST_ID_REGEX.find(it)?.groupValues?.getOrNull(1) }

        fun extractVideoId(url: String?): String? {
            if (url.isNullOrBlank()) return null
            return SHORT_ID_REGEX.find(url)?.groupValues?.getOrNull(1)
                ?: SHORTS_ID_REGEX.find(url)?.groupValues?.getOrNull(1)
                ?: WATCH_ID_REGEX.find(url)?.groupValues?.getOrNull(1)
        }

        fun normalizeVideoUrl(url: String): String {
            val trimmed = url.trim()
            val id = extractVideoId(trimmed)
            return if (!id.isNullOrBlank()) "https://www.youtube.com/watch?v=$id" else trimmed
        }
    }
}
