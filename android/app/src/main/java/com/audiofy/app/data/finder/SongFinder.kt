package com.audiofy.app.data.finder

import android.content.Context
import android.net.Uri
import com.audiofy.app.data.importer.YouTubeAudioResolver
import com.audiofy.app.data.model.OnlineSearchItem
import com.audiofy.app.data.model.OnlineSearchSource
import com.audiofy.app.data.model.SpotifyEntityType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

enum class MatchSource(val label: String) {
    YOUTUBE_CREDIT("Credited by YouTube"),
    INSTAGRAM_CREDIT("Credited by Instagram"),
    FINGERPRINT("Matched by audio fingerprint")
}

data class FinderResult(
    val song: IdentifiedSong,
    val source: MatchSource,
    val badges: List<String>,
    val best: RankedCandidate?,
    val alternatives: List<RankedCandidate>,
    val isExact: Boolean
)

sealed interface FinderState {
    data object Idle : FinderState
    data class Working(val stage: String) : FinderState
    data class Found(val result: FinderResult) : FinderState
    data class Failed(val message: String) : FinderState
}

/**
 * Song finder: works out which exact recording a reel / Short / saved video uses and finds that
 * same recording on YouTube. Platform credits are used first (exact), then an audio fingerprint.
 */
@Singleton
class SongFinder @Inject constructor(
    @ApplicationContext private val context: Context,
    private val httpClient: OkHttpClient,
    private val json: Json,
    private val youtube: YouTubeAudioResolver,
    private val shazam: ShazamClient
) {
    fun isSupportedLink(text: String): Boolean =
        YouTubeAudioResolver.isYouTubeUrl(text) || PlatformCredits.instagramShortcode(text) != null

    suspend fun findFromLink(raw: String, onStage: (String) -> Unit): FinderResult = withContext(Dispatchers.IO) {
        val url = Regex("""https?://\S+""").find(raw)?.value ?: raw.trim()
        val igCode = PlatformCredits.instagramShortcode(url)
        when {
            igCode != null -> fromInstagram(igCode, onStage)
            YouTubeAudioResolver.isYouTubeUrl(url) -> fromYouTube(url, onStage)
            else -> throw FinderException("Paste a YouTube Shorts or Instagram reel link.")
        }
    }

    suspend fun findFromVideo(uri: Uri, onStage: (String) -> Unit): FinderResult = withContext(Dispatchers.IO) {
        onStage("Listening to the video…")
        val pcm = runCatching { AudioDecoder.decode16kMono(context, uri, maxSeconds = 60.0) }
            .getOrElse { throw FinderException("Couldn't read the sound from that video.") }
        val song = fingerprint(pcm, onStage) ?: throw FinderException(NO_MATCH)
        match(song, MatchSource.FINGERPRINT, onStage)
    }

    private suspend fun fromYouTube(url: String, onStage: (String) -> Unit): FinderResult {
        val videoId = YouTubeAudioResolver.extractVideoId(url) ?: throw FinderException("That YouTube link looks incomplete.")
        onStage("Reading the Short…")
        runCatching { youtubeMusicCredit(videoId) }.getOrNull()?.let { credit ->
            return match(credit, MatchSource.YOUTUBE_CREDIT, onStage)
        }
        onStage("Listening to the audio…")
        val audio = File(context.cacheDir, "finder_$videoId.audio")
        try {
            val stream = youtube.resolveDirectVideoStream(YouTubeAudioResolver.normalizeVideoUrl(url), "Short")
            youtube.downloadStreamToFile(stream.streamUrl, audio) { }
            if (audio.length() > MAX_MEDIA_BYTES) throw FinderException("That video is too long to scan.")
            val pcm = AudioDecoder.decode16kMono(audio, maxSeconds = 60.0)
            val song = fingerprint(pcm, onStage) ?: throw FinderException(NO_MATCH)
            return match(song, MatchSource.FINGERPRINT, onStage)
        } finally {
            audio.delete()
        }
    }

    private suspend fun fromInstagram(code: String, onStage: (String) -> Unit): FinderResult {
        onStage("Reading the reel…")
        val html = runCatching { fetchText("https://www.instagram.com/reel/$code/embed/captioned/") }.getOrNull()
            ?: throw FinderException(INSTAGRAM_BLOCKED)
        val reel = PlatformCredits.parseInstagramEmbed(html)
        reel.credit?.let { return match(it, MatchSource.INSTAGRAM_CREDIT, onStage) }
        val videoUrl = reel.videoUrl ?: throw FinderException(INSTAGRAM_BLOCKED)
        onStage("Listening to the audio…")
        val file = File(context.cacheDir, "finder_ig_$code.mp4")
        try {
            download(videoUrl, file)
            val pcm = AudioDecoder.decode16kMono(file, maxSeconds = 60.0)
            val song = fingerprint(pcm, onStage) ?: throw FinderException(NO_MATCH)
            return match(song, MatchSource.FINGERPRINT, onStage)
        } finally {
            file.delete()
        }
    }

    /** Tries a few ~10 s windows (start, middle, end) until the recognition service finds a match. */
    private suspend fun fingerprint(pcm: ShortArray, onStage: (String) -> Unit): IdentifiedSong? {
        if (pcm.size < ShazamSignature.SAMPLE_RATE * 3) throw FinderException("The video is too short to recognise.")
        onStage("Identifying the song…")
        for (start in windowStarts(pcm.size)) {
            val end = minOf(pcm.size, start + WINDOW_SAMPLES)
            val signature = ShazamSignature.fromPcm16kMono(pcm.copyOfRange(start, end))
            if (signature.peakCount < 20) continue
            val song = runCatching { shazam.recognize(signature) }.getOrElse {
                throw FinderException("The song recognition service didn't respond. Check your connection and try again.")
            }
            if (song != null) return song
        }
        return null
    }

    private suspend fun match(song: IdentifiedSong, source: MatchSource, onStage: (String) -> Unit): FinderResult {
        onStage("Finding the exact version…")
        val query = listOf(song.title, song.artist).filter { it.isNotBlank() }.joinToString(" ")
        val candidates = buildList {
            addAll(runCatching { youtube.searchMusicCatalog(query).tracks.take(8) }.getOrDefault(emptyList()))
            addAll(runCatching { youtube.searchYouTube(query).tracks.take(8) }.getOrDefault(emptyList()))
            YouTubeAudioResolver.extractVideoId(song.youtubeUrl)?.let { id ->
                add(
                    OnlineSearchItem(
                        id = "yt_$id",
                        title = song.title,
                        subtitle = song.artist,
                        coverUrl = song.coverUrl.ifBlank { "https://i.ytimg.com/vi/$id/hqdefault.jpg" },
                        entityType = SpotifyEntityType.TRACK,
                        sourceUrl = "https://www.youtube.com/watch?v=$id",
                        isSpotifyNative = false,
                        source = OnlineSearchSource.CATALOG_FALLBACK
                    )
                )
            }
        }
        val ranked = VersionMatcher.rank(song, candidates)
        val best = ranked.firstOrNull()
        return FinderResult(
            song = song,
            source = source,
            badges = VersionMatcher.badges(song),
            best = best,
            alternatives = ranked.drop(1).take(5),
            isExact = best != null && best.score >= VersionMatcher.EXACT_THRESHOLD
        )
    }

    private fun youtubeMusicCredit(videoId: String): IdentifiedSong? {
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB")
                    put("clientVersion", "2.20241126.01.00")
                    put("hl", "en")
                }
            }
            put("videoId", videoId)
        }
        val req = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/next?prettyPrint=false")
            .header("User-Agent", BROWSER_UA)
            .header("Origin", "https://www.youtube.com")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        val root: JsonElement = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            json.parseToJsonElement(resp.body?.string().orEmpty())
        }
        return PlatformCredits.parseYouTubeMusicCredit(root)
    }

    private fun fetchText(url: String): String? {
        val req = Request.Builder().url(url).header("User-Agent", BROWSER_UA).header("Accept-Language", "en-US").build()
        return httpClient.newCall(req).execute().use { if (it.isSuccessful) it.body?.string() else null }
    }

    private fun download(url: String, target: File) {
        val req = Request.Builder().url(url).header("User-Agent", BROWSER_UA).build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw FinderException(INSTAGRAM_BLOCKED)
            val body = resp.body ?: throw FinderException(INSTAGRAM_BLOCKED)
            if (body.contentLength() > MAX_MEDIA_BYTES) throw FinderException("That video is too long to scan.")
            body.byteStream().use { input ->
                target.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_MEDIA_BYTES) throw FinderException("That video is too long to scan.")
                        out.write(buf, 0, n)
                    }
                }
            }
        }
    }

    class FinderException(message: String) : Exception(message)

    companion object {
        private const val WINDOW_SAMPLES = ShazamSignature.SAMPLE_RATE * 10
        private const val MAX_MEDIA_BYTES = 25L * 1024 * 1024
        private const val BROWSER_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"
        const val NO_MATCH = "Couldn't recognise a song in this video. It may be original audio or speech."
        const val INSTAGRAM_BLOCKED =
            "Instagram didn't share this reel. Save the reel to your phone and use Pick a saved video."

        /** Window start offsets: beginning, middle, end (deduplicated, in samples). */
        fun windowStarts(total: Int): List<Int> {
            if (total <= WINDOW_SAMPLES) return listOf(0)
            return listOf(0, (total - WINDOW_SAMPLES) / 2, total - WINDOW_SAMPLES).distinct()
        }
    }
}
