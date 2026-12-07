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
import kotlinx.coroutines.withContext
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
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.VideoStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.Locale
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
        val isMp4Fallback: Boolean = false,
        /** Watch URL of the video the audio came from (lets shared songs fetch the exact same audio). */
        val sourceUrl: String = ""
    )

    /**
     * Ported from Scrapper/youtube.py: extracts only song audio info + high-res thumbnail
     * for single videos, or scrapes the full playlist when given a playlist URL.
     */
    fun extractYouTubeSongOrPlaylist(rawInput: String): YouTubeExtractResult {
        ensureInitialized()
        val url = extractFirstYouTubeUrl(rawInput)
            ?: throw IllegalArgumentException("Please enter a valid song or playlist link.")

        if (isYouTubePlaylistUrl(url)) {
            return YouTubeExtractResult.Playlist(extractCatalogPlaylistMetadata(url))
        }

        val watchUrl = normalizeVideoUrl(url)
        val playlistId = extractPlaylistId(url)
        val playlistUrl = playlistId?.let { "https://www.youtube.com/playlist?list=$it" }

        val info = StreamInfo.getInfo(ServiceList.YouTube, watchUrl)
        val selected = selectPreferredStream(info, info.name ?: "Unknown song")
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
            title = info.name.ifBlank { "Unknown song" },
            artist = info.uploaderName.orEmpty().ifBlank { "Unknown artist" },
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
            resolveDirectVideoStream(directSourceUrl, title)
        } else {
            resolveBestAudioOrMp4Stream(title, artist, expectedDurationMs)
        }
        streamUrlCache.put(keys, resolved)
        return resolved
    }

    /**
     * Resolves an exact YouTube video URL directly without substituting another search result.
     * Retries once cleanly on transient extraction failures.
     */
    fun resolveDirectVideoStream(videoUrl: String, fallbackTitle: String): ResolvedStream {
        ensureInitialized()
        val normalized = normalizeVideoUrl(videoUrl)
        var lastError: Throwable? = null
        repeat(2) { attempt ->
            val attemptResult = runCatching {
                val info = StreamInfo.getInfo(ServiceList.YouTube, normalized)
                selectPreferredStream(info, fallbackTitle)
                    ?: throw IllegalStateException("No original audio stream available for $normalized")
            }
            attemptResult.onSuccess { return it }
            lastError = attemptResult.exceptionOrNull()
            if (attempt == 0) {
                Thread.sleep(250L)
            }
        }
        throw IllegalStateException(
            "Couldn't load audio for this song ($normalized): ${lastError?.message.orEmpty()}".trim(),
            lastError
        )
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
                    .take(8)
            } catch (t: Throwable) {
                lastError = t
                emptyList()
            }

            if (items.isEmpty()) continue

            val ranked = rankSearchCandidates(
                items = items,
                expectedTitle = title,
                expectedArtist = artist,
                expectedDurationMs = expectedDurationMs
            )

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

    data class CaptionTrack(val url: String, val isAutoGenerated: Boolean, val languageTag: String)

    /** WebVTT caption tracks for a video, used as a last-resort timed lyrics source. */
    suspend fun fetchCaptionTracks(videoId: String): List<CaptionTrack> = withContext(Dispatchers.IO) {
        ensureInitialized()
        val info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$videoId")
        info.subtitles
            .filter { it.format == MediaFormat.VTT && !it.content.isNullOrBlank() }
            .map { CaptionTrack(it.content, it.isAutoGenerated, it.languageTag.orEmpty()) }
    }

    /** "Related" videos YouTube lists next to a video; fallback source for song recommendations. */
    suspend fun relatedSongs(videoId: String, limit: Int = 20): List<OnlineSearchItem> = withContext(Dispatchers.IO) {
        ensureInitialized()
        runCatching {
            StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$videoId")
                .relatedItems
                .filterIsInstance<StreamInfoItem>()
                .filter { it.duration in 60..900 } // songs, not shorts or hour-long mixes
                .take(limit)
                .map(::mapStreamItemToSearchResult)
        }.getOrDefault(emptyList())
    }

    /** Video id of the closest catalog match for a song, preferring a similar length. */
    suspend fun findVideoId(artist: String, title: String, durationMs: Long): String? {
        val query = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" ")
        if (query.isBlank()) return null
        val tracks = runCatching { searchMusicCatalog(query).tracks }.getOrNull().orEmpty()
            .ifEmpty { runCatching { searchYouTube(query).tracks }.getOrNull().orEmpty() }
            .take(5)
        val best = if (durationMs > 0L) {
            tracks.filter { it.durationMs > 0L && kotlin.math.abs(it.durationMs - durationMs) <= 15_000L }
                .minByOrNull { kotlin.math.abs(it.durationMs - durationMs) } ?: tracks.firstOrNull()
        } else tracks.firstOrNull()
        return best?.let { extractVideoId(it.sourceUrl) ?: it.id.removePrefix("yt_").takeIf { id -> id.length == 11 } }
    }

    /**
     * Type-ahead suggestions for a partial query (YouTube's own autocomplete through NewPipe).
     * Best effort: any failure just means no chips. At most [limit] entries, never the query itself.
     */
    suspend fun suggest(query: String, limit: Int = 8): List<String> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        ensureInitialized()
        runCatching { ServiceList.YouTube.suggestionExtractor.suggestionList(trimmed) }
            .getOrDefault(emptyList())
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.equals(trimmed, ignoreCase = true) }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .take(limit)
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
     * Songs only (no playlists / albums): YouTube Music's "Songs" filter, or plain YouTube videos
     * when [videos] is true (fan uploads such as slowed / sped-up versions live there). Empty on failure.
     */
    suspend fun searchSongs(query: String, limit: Int = 15, videos: Boolean = false): List<OnlineSearchItem> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isBlank()) return@withContext emptyList()
            ensureInitialized()
            runCatching {
                val filter = if (videos) YoutubeSearchQueryHandlerFactory.VIDEOS else YoutubeSearchQueryHandlerFactory.MUSIC_SONGS
                val ext = ServiceList.YouTube.getSearchExtractor(trimmed, listOf(filter), "")
                ext.fetchPage()
                ext.initialPage.items
                    .filterIsInstance<StreamInfoItem>()
                    .filter { !videos || it.duration in 60..900 }
                    .take(limit)
                    .map { mapStreamItemToSearchResult(it).copy(official = !videos) }
            }.getOrDefault(emptyList())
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
                    // YouTube Music's "Songs" are catalog tracks, not user uploads
                    .map { item -> mapStreamItemToSearchResult(item).copy(official = true) }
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
            subtitle = item.uploaderName.orEmpty().ifBlank { "Unknown artist" },
            coverUrl = thumb,
            entityType = SpotifyEntityType.TRACK,
            durationMs = (item.duration.coerceAtLeast(0L)) * 1000L,
            sourceUrl = normalizeVideoUrl(item.url),
            isSpotifyNative = false,
            source = OnlineSearchSource.CATALOG_FALLBACK,
            viewCount = runCatching { item.viewCount }.getOrDefault(-1L),
            verified = runCatching { item.isUploaderVerified }.getOrDefault(false),
            isShort = runCatching { item.isShortFormContent }.getOrDefault(false),
            uploadedAt = runCatching { item.uploadDate?.offsetDateTime()?.toInstant()?.toEpochMilli() }.getOrNull() ?: 0L
        )
    }

    internal fun mapPlaylistItemToSearchResult(
        item: PlaylistInfoItem,
        type: SpotifyEntityType
    ): OnlineSearchItem {
        val thumb = item.thumbnails.maxByOrNull { it.width }?.url.orEmpty()
        val countLabel = if (item.streamCount > 0) " • ${item.streamCount} tracks" else ""
        val fallbackLabel = if (type == SpotifyEntityType.ALBUM) "Album" else "Playlist"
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
        val rawItems = info.relatedItems.filterIsInstance<StreamInfoItem>().toMutableList()
        var nextPage = if (info.hasNextPage()) info.nextPage else null
        var pageCount = 0
        while (nextPage != null && rawItems.size < MAX_PLAYLIST_ITEMS && pageCount < MAX_PLAYLIST_PAGES) {
            val page = runCatching {
                PlaylistInfo.getMoreItems(ServiceList.YouTube, cleanUrl, nextPage)
            }.getOrNull() ?: break
            val moreItems = page.items.orEmpty().filterIsInstance<StreamInfoItem>()
            if (moreItems.isEmpty()) break
            rawItems.addAll(moreItems)
            pageCount++
            nextPage = if (page.hasNextPage()) page.nextPage else null
        }

        val tracks = mapPlaylistStreamItems(
            items = rawItems.take(MAX_PLAYLIST_ITEMS),
            fallbackArtist = info.uploaderName.orEmpty().ifBlank { "Unknown artist" },
            fallbackCover = cover
        )
        return SpotifyMetadata(
            type = SpotifyEntityType.PLAYLIST,
            id = "ytpl_$id",
            title = info.name.ifBlank { "Playlist" },
            subtitle = info.uploaderName.orEmpty(),
            coverUrl = cover.ifBlank { tracks.firstOrNull()?.coverUrl.orEmpty() },
            tracks = tracks,
            originalUrl = cleanUrl,
            mayBeCappedAt100 = false
        )
    }

    internal fun mapPlaylistStreamItems(
        items: List<StreamInfoItem>,
        fallbackArtist: String,
        fallbackCover: String
    ): List<SpotifyTrackMeta> {
        val seenIds = LinkedHashSet<String>(items.size)
        val mapped = ArrayList<SpotifyTrackMeta>(items.size)
        for (item in items) {
            val normalizedUrl = normalizeVideoUrl(item.url)
            val vidId = extractVideoId(normalizedUrl)
            val trackId = vidId?.let { "yt_$it" } ?: "yt_${normalizedUrl.hashCode()}"
            if (!seenIds.add(trackId)) continue

            val durMs = item.duration.coerceAtLeast(0L) * 1000L
            val thumb = item.thumbnails.maxByOrNull { it.width }?.url
                ?: vidId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }
                ?: fallbackCover
            mapped += SpotifyTrackMeta(
                index = mapped.size + 1,
                title = item.name,
                artist = item.uploaderName.orEmpty().ifBlank { fallbackArtist },
                durationMs = durMs,
                durationStr = SpotifyEmbedClient.formatDuration(durMs),
                uri = normalizedUrl,
                trackId = trackId,
                trackUrl = normalizedUrl,
                coverUrl = thumb
            )
        }
        return mapped
    }

    internal fun selectPreferredStream(info: StreamInfo, fallbackTitle: String): ResolvedStream? =
        selectPreferredFromLists(
            audioStreams = info.audioStreams,
            videoStreams = info.videoStreams,
            title = info.name.ifBlank { fallbackTitle },
            videoDefaultLocale = info.languageInfo
        )?.copy(sourceUrl = runCatching { normalizeVideoUrl(info.url) }.getOrDefault(""))

    internal fun selectPreferredFromLists(
        audioStreams: List<AudioStream>,
        videoStreams: List<VideoStream>,
        title: String,
        videoDefaultLocale: Locale? = null
    ): ResolvedStream? {
        val comparator = audioStreamComparator(videoDefaultLocale)
        val validAudio = audioStreams.filter { !it.content.isNullOrBlank() }

        // 1. Original / non-dubbed M4A
        val bestOriginalM4a = validAudio
            .filter { it.format == MediaFormat.M4A && !isDubbedOrDescriptive(it) }
            .maxWithOrNull(comparator)
        if (bestOriginalM4a != null) {
            return bestOriginalM4a.toResolvedStream(title, defaultSuffix = "m4a")
        }

        // 2. Original / non-dubbed WEBMA / OPUS audio (preferred over progressive MP4 so multi-lang videos stay in native voice)
        val bestOriginalWebm = validAudio
            .filter { it.format in WEBMA_OR_OPUS_FORMATS && !isDubbedOrDescriptive(it) }
            .maxWithOrNull(comparator)
        if (bestOriginalWebm != null) {
            val suffix = if (bestOriginalWebm.format == MediaFormat.OPUS) {
                "opus"
            } else {
                bestOriginalWebm.format?.suffix?.ifBlank { "webm" } ?: "webm"
            }
            return bestOriginalWebm.toResolvedStream(title, defaultSuffix = suffix)
        }

        // 3. Progressive MP4 fallback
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

        // 4. Last-resort fallback: highest-ranked available audio stream (preferring any non-dubbed format first)
        val anyAudio = validAudio.maxWithOrNull(comparator)
        if (anyAudio != null) {
            return anyAudio.toResolvedStream(
                title = title,
                defaultSuffix = anyAudio.format?.suffix?.ifBlank { "webm" } ?: "webm"
            )
        }

        return null
    }

    internal fun rankSearchCandidates(
        items: List<StreamInfoItem>,
        expectedTitle: String,
        expectedArtist: String,
        expectedDurationMs: Long
    ): List<StreamInfoItem> = items.sortedByDescending { item ->
        scoreSearchCandidate(
            candidateTitle = item.name.orEmpty(),
            candidateUploader = item.uploaderName,
            candidateDurationSec = item.duration,
            expectedTitle = expectedTitle,
            expectedArtist = expectedArtist,
            expectedDurationMs = expectedDurationMs
        )
    }

    internal fun scoreSearchCandidate(
        candidateTitle: String,
        candidateUploader: String?,
        candidateDurationSec: Long,
        expectedTitle: String,
        expectedArtist: String,
        expectedDurationMs: Long
    ): Int {
        val titleLower = candidateTitle.lowercase(Locale.US)
        val uploaderLower = candidateUploader.orEmpty().lowercase(Locale.US)
        val expectedTitleLower = expectedTitle.trim().lowercase(Locale.US)
        val expectedArtistLower = expectedArtist.trim().lowercase(Locale.US)
        val queryCombined = "$expectedTitleLower $expectedArtistLower"

        var score = 0

        if (expectedTitleLower.isNotBlank() && titleLower.contains(expectedTitleLower)) {
            score += 70
        }

        val titleTokens = tokenizeForMatch(expectedTitleLower)
        if (titleTokens.isNotEmpty()) {
            val matchedTokens = titleTokens.count { token -> titleLower.contains(token) }
            score += (matchedTokens * 90) / titleTokens.size
        }

        val primaryArtist = expectedArtistLower
            .split(",", "&", "feat.", "ft.")
            .firstOrNull()?.trim().orEmpty()
        if (primaryArtist.length >= 2 &&
            (titleLower.contains(primaryArtist) || uploaderLower.contains(primaryArtist))
        ) {
            score += 55
        }

        val penalizedTerms = listOf(
            "dubbed",
            "auto-dubbed",
            "hindi version",
            "english ver",
            "english cover",
            "cover",
            "karaoke",
            "reaction",
            "tutorial"
        )
        for (term in penalizedTerms) {
            if (!queryCombined.contains(term) && titleLower.contains(term)) {
                score -= 120
            }
        }

        val expectedSec = expectedDurationMs / 1000L
        if (expectedSec > 0 && candidateDurationSec > 0) {
            val delta = abs(candidateDurationSec - expectedSec)
            score += when {
                delta <= 3L -> 50
                delta <= 10L -> 35
                delta <= 25L -> 15
                delta <= 60L -> 0
                else -> -minOf(90, delta.toInt())
            }
        }

        return score
    }

    private fun tokenizeForMatch(text: String): List<String> =
        text.split(Regex("[^\\p{L}\\p{N}]+"))
            .map { it.trim() }
            .filter { it.length >= 2 }
            .distinct()

    private fun AudioStream.toResolvedStream(title: String, defaultSuffix: String): ResolvedStream =
        ResolvedStream(
            streamUrl = content,
            averageBitrate = averageBitrate,
            formatSuffix = format?.suffix?.ifBlank { defaultSuffix } ?: defaultSuffix,
            matchedTitle = title,
            isMp4Fallback = false
        )

    private fun audioStreamComparator(videoDefaultLocale: Locale?): Comparator<AudioStream> =
        compareBy<AudioStream> { audioOriginTier(it) }
            .thenBy { if (!isDubbedOrDescriptive(it) && localeMatchesDefault(it.audioLocale, videoDefaultLocale)) 1 else 0 }
            .thenBy { if (it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP || it.isUrl) 1 else 0 }
            .thenBy { it.averageBitrate }

    private fun audioOriginTier(stream: AudioStream): Int {
        if (isDubbedOrDescriptive(stream)) return 0
        return when (stream.audioTrackType) {
            AudioTrackType.ORIGINAL -> 3
            null -> 2
            else -> 1
        }
    }

    private fun isDubbedOrDescriptive(stream: AudioStream): Boolean {
        val type = stream.audioTrackType
        if (type == AudioTrackType.DUBBED || type == AudioTrackType.DESCRIPTIVE) {
            return true
        }
        val trackName = stream.audioTrackName.orEmpty().lowercase(Locale.US)
        if (trackName.isBlank()) return false
        return trackName.contains("dubbed") ||
            trackName.contains("auto-dub") ||
            trackName.contains("descriptive") ||
            trackName.contains("audio description")
    }

    private fun localeMatchesDefault(audioLocale: Locale?, defaultLocale: Locale?): Boolean {
        if (audioLocale == null || defaultLocale == null) return false
        val audioLang = audioLocale.language
        val defaultLang = defaultLocale.language
        return audioLang.isNotBlank() && audioLang.equals(defaultLang, ignoreCase = true)
    }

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
            if (totalSize > MAX_DOWNLOAD_BYTES || body.contentLength() > MAX_DOWNLOAD_BYTES) {
                throw IOException("Audio stream too large (${totalSize.coerceAtLeast(body.contentLength())} bytes)")
            }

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
                        if (downloadedBytes > MAX_DOWNLOAD_BYTES) {
                            throw IOException("Audio stream exceeded ${MAX_DOWNLOAD_BYTES} bytes")
                        }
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
        /** Hard cap per track (a 3h lossless-ish stream is well under this). */
        private const val MAX_DOWNLOAD_BYTES = 1024L * 1024L * 1024L
        private const val MAX_PLAYLIST_ITEMS = 500
        private const val MAX_PLAYLIST_PAGES = 10
        private val WEBMA_OR_OPUS_FORMATS = setOf(
            MediaFormat.WEBMA,
            MediaFormat.WEBMA_OPUS,
            MediaFormat.OPUS
        )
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
