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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

enum class MatchSource(val label: String) {
    YOUTUBE_CREDIT("Credited by YouTube"),
    INSTAGRAM_CREDIT("Credited by Instagram"),
    FINGERPRINT("Matched by audio fingerprint")
}

/** What Song finder ends with: a recognised song, or an honest "no released song" with suggestions. */
sealed interface FinderOutcome

data class FinderResult(
    val song: IdentifiedSong,
    val source: MatchSource,
    val badges: List<String>,
    val best: RankedCandidate?,
    val alternatives: List<RankedCandidate>,
    val isExact: Boolean,
    /** Extra context, e.g. "this clip is a sped-up edit; showing the original". */
    val note: String? = null
) : FinderOutcome

/**
 * No released recording matched (live performance, unreleased cover, the creator's own sound…).
 * [suggestions] come from the reel caption / Short title and are *not verified*.
 */
data class FinderNoMatch(
    val message: String,
    val suggestions: List<OnlineSearchItem>,
    val query: String?
) : FinderOutcome

sealed interface FinderState {
    data object Idle : FinderState
    data class Working(val stage: String) : FinderState
    data class Found(val result: FinderResult) : FinderState
    data class NoMatch(val result: FinderNoMatch) : FinderState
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
        YouTubeAudioResolver.isYouTubeUrl(text) || PlatformCredits.instagramShortcode(text) != null ||
            INSTAGRAM_SHARE.containsMatchIn(text)

    suspend fun findFromLink(raw: String, onStage: (String) -> Unit): FinderOutcome = withContext(Dispatchers.IO) {
        val url = Regex("""https?://\S+""").find(raw)?.value ?: raw.trim()
        val igCode = PlatformCredits.instagramShortcode(url)
            ?: if (INSTAGRAM_SHARE.containsMatchIn(url)) resolveInstagramShare(url) else null
        when {
            igCode != null -> fromInstagram(igCode, onStage)
            YouTubeAudioResolver.isYouTubeUrl(url) -> fromYouTube(url, onStage)
            INSTAGRAM_SHARE.containsMatchIn(url) -> throw FinderException(INSTAGRAM_BLOCKED)
            else -> throw FinderException("Paste a YouTube Shorts or Instagram reel link.")
        }
    }

    suspend fun findFromVideo(uri: Uri, onStage: (String) -> Unit): FinderOutcome = withContext(Dispatchers.IO) {
        onStage("Listening to the video…")
        val pcm = runCatching { AudioDecoder.decode16kMono(context, uri, maxSeconds = 60.0) }
            .getOrElse { throw FinderException("Couldn't read the sound from that video.") }
        val hit = fingerprint(pcm, onStage) ?: return@withContext FinderNoMatch(NO_MATCH, emptyList(), null)
        match(hit.song, MatchSource.FINGERPRINT, onStage, hit.note)
    }

    private suspend fun fromYouTube(url: String, onStage: (String) -> Unit): FinderOutcome {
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
            fingerprint(pcm, onStage)?.let { return match(it.song, MatchSource.FINGERPRINT, onStage, it.note) }
        } finally {
            audio.delete()
        }
        val title = runCatching { youtubeTitle(videoId) }.getOrNull()
        return noMatch(NO_MATCH, title, onStage)
    }

    private suspend fun fromInstagram(code: String, onStage: (String) -> Unit): FinderOutcome {
        onStage("Reading the reel…")
        val reel = fetchInstagramEmbed(code) ?: throw FinderException(INSTAGRAM_BLOCKED)
        reel.credit?.let { return match(it, MatchSource.INSTAGRAM_CREDIT, onStage) }
        val videoUrl = reel.videoUrl ?: throw FinderException(INSTAGRAM_BLOCKED)
        onStage("Downloading the reel…")
        val file = File(context.cacheDir, "finder_ig_$code.mp4")
        try {
            download(videoUrl, file)
            onStage("Listening to the audio…")
            val pcm = AudioDecoder.decode16kMono(file, maxSeconds = 60.0)
            fingerprint(pcm, onStage)?.let { return match(it.song, MatchSource.FINGERPRINT, onStage, it.note) }
        } finally {
            file.delete()
        }
        return noMatch(if (reel.originalAudio) NO_MATCH_ORIGINAL_AUDIO else NO_MATCH, reel.caption, onStage)
    }

    private data class Fingerprinted(val song: IdentifiedSong, val note: String?)

    /**
     * Tries ~12 s windows (middle, start, end, then every 6 s), then the middle window with sped-up /
     * slowed edits undone, never more than [MAX_RECOGNIZE_CALLS] requests in total. Stops at the first match.
     */
    private suspend fun fingerprint(pcm: ShortArray, onStage: (String) -> Unit): Fingerprinted? {
        if (pcm.size < ShazamSignature.SAMPLE_RATE * 3) throw FinderException("The video is too short to recognise.")
        onStage("Identifying the song…")
        // One request budget for the whole scan: plain windows first, keeping room for the speed fixes
        val speedRuns = if (pcm.size >= WINDOW_SAMPLES) SPEED_FIXES.size else 0
        for (start in windowStarts(pcm.size).take(MAX_RECOGNIZE_CALLS - speedRuns)) {
            val end = minOf(pcm.size, start + WINDOW_SAMPLES)
            recognize(pcm.copyOfRange(start, end))?.let { return Fingerprinted(it, null) }
        }
        if (pcm.size >= WINDOW_SAMPLES) {
            onStage("Checking for sped-up or slowed edits…")
            for ((rate, note) in SPEED_FIXES) {
                val fixed = changeSpeed(pcm, rate)
                val start = maxOf(0, (fixed.size - WINDOW_SAMPLES) / 2)
                recognize(fixed.copyOfRange(start, minOf(fixed.size, start + WINDOW_SAMPLES)))
                    ?.let { return Fingerprinted(it, note) }
            }
        }
        return null
    }

    private suspend fun recognize(window: ShortArray): IdentifiedSong? {
        val signature = ShazamSignature.fromPcm16kMono(window)
        if (signature.peakCount < 20) return null
        return try {
            shazam.recognize(signature)
        } catch (e: ShazamClient.ServiceBusyException) {
            throw FinderException("The song recognition service is busy right now. Try again in a minute.")
        } catch (e: IOException) {
            throw FinderException("Couldn't reach the song recognition service. Check your internet connection and try again.")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            throw FinderException("The song recognition service had a problem. Try again shortly.")
        }
    }

    /** No released match: explain why and suggest songs named in the caption / title (not verified). */
    private suspend fun noMatch(message: String, text: String?, onStage: (String) -> Unit): FinderNoMatch {
        val query = CaptionQuery.from(text) ?: return FinderNoMatch(message, emptyList(), null)
        onStage("Looking for songs named in the caption…")
        val suggestions = buildList {
            addAll(runCatching { youtube.searchMusicCatalog(query).tracks.take(5) }.getOrDefault(emptyList()))
            if (size < 5) addAll(runCatching { youtube.searchYouTube(query).tracks.take(5) }.getOrDefault(emptyList()))
        }.distinctBy { it.sourceUrl.ifBlank { it.id } }.take(5)
        return FinderNoMatch(message, suggestions, query)
    }

    private suspend fun match(song: IdentifiedSong, source: MatchSource, onStage: (String) -> Unit, note: String? = null): FinderResult {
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
            isExact = best != null && best.score >= VersionMatcher.EXACT_THRESHOLD,
            note = note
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

    /** The Short's title (oEmbed), used to suggest songs when nothing matches. */
    private fun youtubeTitle(videoId: String): String? {
        val url = "https://www.youtube.com/oembed".toHttpUrl().newBuilder()
            .addQueryParameter("url", "https://www.youtube.com/watch?v=$videoId")
            .addQueryParameter("format", "json")
            .build()
        val req = Request.Builder().url(url).header("User-Agent", BROWSER_UA).build()
        return httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val obj = json.parseToJsonElement(resp.body?.string().orEmpty()) as? JsonObject
            (obj?.get("title") as? JsonPrimitive)?.contentOrNull
        }
    }

    /** Reel embed page with the headers Instagram needs to include the video and music data. */
    private fun fetchInstagramEmbed(code: String): PlatformCredits.InstagramReel? {
        for (kind in listOf("reel", "p")) {
            val html = runCatching { fetchInstagramPage("https://www.instagram.com/$kind/$code/embed/captioned/") }
                .getOrNull() ?: continue
            val reel = PlatformCredits.parseInstagramEmbed(html)
            if (reel.videoUrl != null || reel.credit != null) return reel
        }
        return null
    }

    /** instagram.com/share/… short links redirect to the real /reel/<code>/ page. */
    private fun resolveInstagramShare(url: String): String? = runCatching {
        httpClient.newCall(instagramRequest(url)).execute().use { resp ->
            PlatformCredits.instagramShortcode(resp.request.url.toString())
                ?: PlatformCredits.instagramShortcode(resp.body?.string().orEmpty().take(200_000))
        }
    }.getOrNull()

    private fun fetchInstagramPage(url: String): String? =
        httpClient.newCall(instagramRequest(url)).execute().use { if (it.isSuccessful) it.body?.string() else null }

    private fun instagramRequest(url: String) = Request.Builder()
        .url(url)
        .header("User-Agent", MOBILE_UA)
        .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8")
        .header("Accept-Language", "en-US,en;q=0.9")
        // Without a browser-navigation Sec-Fetch-Mode, Instagram serves a page with no video or music data.
        .header("Sec-Fetch-Mode", "navigate")
        .header("Sec-Fetch-Dest", "iframe")
        .header("Sec-Fetch-Site", "cross-site")
        .header("Upgrade-Insecure-Requests", "1")
        .build()

    private fun download(url: String, target: File) {
        val req = Request.Builder().url(url).header("User-Agent", MOBILE_UA).header("Referer", "https://www.instagram.com/").build()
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
        private const val WINDOW_SAMPLES = ShazamSignature.SAMPLE_RATE * 12
        private const val STEP_SAMPLES = ShazamSignature.SAMPLE_RATE * 6
        private const val SCAN_LIMIT_SAMPLES = ShazamSignature.SAMPLE_RATE * 60
        const val MAX_WINDOWS = 6
        /** Upper bound on recognition requests per scan (windows + speed fixes), to stay clear of 429s. */
        const val MAX_RECOGNIZE_CALLS = 6
        private const val MAX_MEDIA_BYTES = 25L * 1024 * 1024
        private val INSTAGRAM_SHARE = Regex("""instagram\.com/share/""")

        /** Playback-rate fixes: < 1 slows a sped-up edit back down, > 1 speeds a slowed edit back up. */
        private val SPEED_FIXES = listOf(
            0.85 to "This clip is a sped-up edit. Showing the original song.",
            1.18 to "This clip is a slowed edit. Showing the original song."
        )
        private const val BROWSER_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"
        private const val MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
        const val NO_MATCH =
            "No released song matches this clip. It's probably a live performance, a cover that hasn't been released, " +
                "or the creator's own audio."
        const val NO_MATCH_ORIGINAL_AUDIO =
            "Instagram marks this reel as the creator's original audio, and no released song matches it. " +
                "It's probably a live performance or an unreleased cover."
        const val INSTAGRAM_BLOCKED =
            "Instagram didn't share this reel (it may be private or removed). Save the reel to your phone and use Saved video."

        /** Window start offsets (in samples): middle, start, end, then every 6 s within the first minute. */
        fun windowStarts(total: Int): List<Int> {
            if (total <= WINDOW_SAMPLES) return listOf(0)
            val last = total - WINDOW_SAMPLES
            val starts = linkedSetOf(last / 2, 0, last)
            val limit = minOf(last, SCAN_LIMIT_SAMPLES - WINDOW_SAMPLES)
            var s = STEP_SAMPLES
            while (s <= limit && starts.size < MAX_WINDOWS) {
                starts += s
                s += STEP_SAMPLES
            }
            return starts.take(MAX_WINDOWS)
        }

        /**
         * Plays [pcm] at [rate]× speed (pitch moves with it, like reel edits do) using linear interpolation.
         * The result has `size / rate` samples.
         */
        fun changeSpeed(pcm: ShortArray, rate: Double): ShortArray {
            require(rate > 0)
            val outSize = (pcm.size / rate).toInt()
            if (pcm.isEmpty() || outSize <= 0) return ShortArray(0)
            return ShortArray(outSize) { i ->
                val pos = i * rate
                val a = pos.toInt().coerceAtMost(pcm.size - 1)
                val b = (a + 1).coerceAtMost(pcm.size - 1)
                val frac = pos - a
                (pcm[a] + (pcm[b] - pcm[a]) * frac).toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
        }
    }
}
