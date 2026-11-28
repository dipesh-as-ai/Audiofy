package com.audiofy.app.data.importer

import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NpRequest
import org.schabi.newpipe.extractor.downloader.Response as NpResponse
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.VideoStream
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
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

@Singleton
class YouTubeAudioResolver @Inject constructor(
    private val httpClient: OkHttpClient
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

    fun resolveBestAudioOrMp4Stream(
        title: String,
        artist: String,
        expectedDurationMs: Long
    ): ResolvedStream {
        ensureInitialized()

        val primaryArtist = artist.split(",", "&", "feat.", "ft.")
            .firstOrNull()?.trim().orEmpty().ifBlank { artist }

        val searchSpecs = buildList {
            // 1. YouTube Music songs filter first (avoids age-restricted music video uploads)
            add("$primaryArtist $title" to listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS))
            add("$title $primaryArtist" to listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS))
            // 2. Standard YouTube searches (mirrors & extends spotify_extractor.py)
            add("$artist - $title audio" to listOf(YoutubeSearchQueryHandlerFactory.VIDEOS))
            add("$artist - $title" to listOf(YoutubeSearchQueryHandlerFactory.VIDEOS))
            add("$title $primaryArtist lyrics" to listOf(YoutubeSearchQueryHandlerFactory.VIDEOS))
            add("$title $primaryArtist" to emptyList<String>())
        }.distinctBy { "${it.first}|${it.second.joinToString(",")}" }

        val expectedSec = expectedDurationMs / 1000L
        var lastError: Throwable? = null

        for ((query, contentFilters) in searchSpecs) {
            val items: List<StreamInfoItem> = try {
                val extractor = if (contentFilters.isNotEmpty()) {
                    ServiceList.YouTube.getSearchExtractor(query, contentFilters, "")
                } else {
                    ServiceList.YouTube.getSearchExtractor(query)
                }
                extractor.fetchPage()
                extractor.initialPage.items
                    .filterIsInstance<StreamInfoItem>()
                    .take(8)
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

            for (candidate in ranked.take(6)) {
                if (expectedSec > 20 && candidate.duration > 0 && abs(candidate.duration - expectedSec) > 150) {
                    continue
                }

                // Isolate each candidate so one age-restricted/unavailable result doesn't abort the rest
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
        // Tier 1: Highest-bitrate M4A audio stream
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

        // Tier 2 (Fallback): Highest progressive MP4 stream (contains muxed audio + video)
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

        // Tier 3 (Safety net): Any other audio stream (e.g. WebM/Opus)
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

    fun downloadStreamToFile(
        streamUrl: String,
        destFile: File,
        onProgress: (Int) -> Unit
    ) {
        val request = okhttp3.Request.Builder()
            .url(streamUrl)
            .header("User-Agent", SpotifyEmbedClient.DEFAULT_USER_AGENT)
            .build()

        httpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Audio download HTTP ${resp.code}")
            }
            val body = resp.body ?: throw IOException("Empty audio response body")
            val totalBytes = body.contentLength()
            var downloadedBytes = 0L
            var lastReported = -1

            destFile.parentFile?.mkdirs()
            body.byteStream().use { input ->
                destFile.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        if (totalBytes > 0) {
                            val pct = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastReported) {
                                lastReported = pct
                                onProgress(pct)
                            }
                        }
                    }
                }
            }
        }
    }
}
