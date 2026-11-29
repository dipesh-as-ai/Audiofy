package com.audiofy.app.data.lyrics

import android.content.Context
import com.audiofy.app.data.importer.YouTubeAudioResolver
import com.audiofy.app.data.storage.MediaStoreWriter
import com.audiofy.app.data.storage.TrackTextHeuristics
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Serializable
data class LrcLine(
    val timeMs: Long,
    val text: String
)

@Serializable
data class LyricsPayload(
    val trackKey: String,
    val syncedLines: List<LrcLine> = emptyList(),
    val plainLines: List<String> = emptyList(),
    val source: String = "",
    val fetchedAt: Long = 0L,
    /** Matching logic version; misses from older logic are retried. */
    val algo: Int = 0
) {
    val isSynced: Boolean get() = syncedLines.isNotEmpty()
    val isEmpty: Boolean get() = syncedLines.isEmpty() && plainLines.isEmpty()
}

/**
 * Lyrics from sources that need no account, tried in order until one has text:
 * 1. LRCLIB (synced when available), with titles cleaned of video noise and timings
 *    stretched to fit sped-up / slowed versions.
 * 2. YouTube Music's lyrics tab (plain text).
 * 3. The video's timed captions (synced; manual captions preferred over auto-generated).
 */
@Singleton
class LyricsClient @Inject constructor(
    @ApplicationContext private val context: Context,
    private val httpClient: OkHttpClient,
    private val json: Json,
    private val youtubeResolver: YouTubeAudioResolver
) {
    suspend fun fetchLyrics(
        trackKey: String,
        title: String,
        artist: String,
        durationMs: Long,
        videoIdHint: String? = null
    ): LyricsPayload = withContext(Dispatchers.IO) {
        val cacheFile = getCacheFile(trackKey.ifBlank { "${artist}_$title" })
        if (cacheFile.exists()) {
            runCatching { json.decodeFromString<LyricsPayload>(cacheFile.readText()) }.getOrNull()?.let { cached ->
                val freshMiss = cached.isEmpty && cached.algo >= ALGO_VERSION &&
                    System.currentTimeMillis() - cached.fetchedAt < MISS_TTL_MS
                if (!cached.isEmpty || freshMiss) return@withContext cached
            }
        }

        val candidates = TrackTextHeuristics.lookupCandidates(artist, title).map { (a, t) ->
            a.split(",", "&", " feat.", " ft.", " x ").first().trim() to t
        }.distinct()

        // Try each (artist, title) guess until LRCLIB has synced lyrics; keep the first plain hit
        var lrc: LyricsPayload? = null
        for ((a, t) in candidates.take(3)) {
            val hit = queryLrcLib(t, a, durationMs) ?: continue
            if (hit.isSynced) {
                lrc = hit
                break
            }
            if (lrc == null) lrc = hit
        }
        val (bestArtist, bestTitle) = candidates.first()
        val resolved = if (lrc != null && lrc.isSynced) {
            lrc
        } else {
            val videoId = videoIdHint
                ?: runCatching { youtubeResolver.findVideoId(bestArtist, bestTitle, durationMs) }.getOrNull()
            val ytMusic = videoId?.let { runCatching { queryYouTubeMusicLyrics(it) }.getOrNull() }
            val captions = videoId?.let { runCatching { queryCaptions(it) }.getOrNull() }
            // Prefer anything that scrolls in time; otherwise the fullest plain text
            listOfNotNull(captions, lrc, ytMusic).firstOrNull { it.isSynced }
                ?: listOfNotNull(ytMusic, lrc).firstOrNull { !it.isEmpty }
                ?: LyricsPayload(trackKey = trackKey)
        }

        val finalPayload = resolved.copy(trackKey = trackKey, fetchedAt = System.currentTimeMillis(), algo = ALGO_VERSION)
        runCatching {
            cacheFile.parentFile?.mkdirs()
            cacheFile.writeText(json.encodeToString(finalPayload))
        }
        finalPayload
    }

    // ---- LRCLIB -------------------------------------------------------------------------------

    private fun queryLrcLib(title: String, artist: String, durationMs: Long): LyricsPayload? {
        val candidates = mutableListOf<JsonObject>()
        if (artist.isNotBlank()) {
            lrcLibGet(title, artist, durationMs)?.let { candidates += it }
        }
        if (candidates.none { !it.str("syncedLyrics").isNullOrBlank() }) {
            candidates += lrcLibSearch(listOf(title, artist).filter { it.isNotBlank() }.joinToString(" "))
            if (artist.isNotBlank() && candidates.isEmpty()) candidates += lrcLibSearch(title)
        }
        val best = pickLrcCandidate(candidates, durationMs) ?: return null
        val synced = scaleToDuration(parseLrc(best.str("syncedLyrics").orEmpty()), durationOf(best), durationMs)
        val plain = best.str("plainLyrics").orEmpty().lines().map { it.trim() }.filter { it.isNotBlank() }
        return LyricsPayload(trackKey = "", syncedLines = synced, plainLines = plain, source = "LRCLIB")
            .takeUnless { it.isEmpty }
    }

    private fun lrcLibGet(title: String, artist: String, durationMs: Long): JsonObject? = runCatching {
        val url = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", title)
            .addQueryParameter("artist_name", artist)
            .apply { if (durationMs > 1000L) addQueryParameter("duration", (durationMs / 1000L).toString()) }
            .build().toString()
        fetchString(url)?.let { json.parseToJsonElement(it).jsonObject }
    }.getOrNull()

    private fun lrcLibSearch(query: String): List<JsonObject> = runCatching {
        if (query.isBlank()) return emptyList()
        val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .build().toString()
        val body = fetchString(url) ?: return emptyList()
        json.parseToJsonElement(body).jsonArray.mapNotNull { it as? JsonObject }.take(15)
    }.getOrDefault(emptyList())

    // ---- YouTube Music lyrics tab -------------------------------------------------------------

    private fun queryYouTubeMusicLyrics(videoId: String): LyricsPayload? {
        val next = innertube("next", buildJsonObject { put("videoId", videoId) }) ?: return null
        val browseId = findLyricsBrowseId(next) ?: return null
        val browse = innertube("browse", buildJsonObject { put("browseId", browseId) }) ?: return null
        val text = parseYtMusicLyricsText(browse) ?: return null
        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        return LyricsPayload(trackKey = "", plainLines = lines, source = "YouTube Music").takeUnless { it.isEmpty }
    }

    private fun innertube(endpoint: String, extra: JsonObject): JsonElement? = runCatching {
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", YTM_CLIENT_VERSION)
                    put("hl", "en")
                }
            }
            extra.forEach { (k, v) -> put(k, v) }
        }
        val req = Request.Builder()
            .url("https://music.youtube.com/youtubei/v1/$endpoint?prettyPrint=false")
            .header("User-Agent", BROWSER_UA)
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string()?.let { json.parseToJsonElement(it) }
        }
    }.getOrNull()

    // ---- Video captions -----------------------------------------------------------------------

    private suspend fun queryCaptions(videoId: String): LyricsPayload? {
        val tracks = youtubeResolver.fetchCaptionTracks(videoId)
        val chosen = tracks.firstOrNull { !it.isAutoGenerated }
            ?: tracks.firstOrNull { it.isAutoGenerated && it.languageTag.startsWith("en") }
            ?: tracks.firstOrNull()
            ?: return null
        val vtt = fetchString(chosen.url) ?: return null
        val lines = parseVtt(vtt)
        // A handful of caption cues is usually a "[Music]" placeholder, not lyrics
        if (lines.size < 4) return null
        return LyricsPayload(trackKey = "", syncedLines = lines, source = "Captions")
    }

    private fun fetchString(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Audiofy/1.0 (https://github.com/dipesh-as-ai/Audiofy)")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            return resp.body?.string()
        }
    }

    private fun getCacheFile(key: String): File {
        val dir = File(context.filesDir, "lyrics").apply { mkdirs() }
        return File(dir, "${MediaStoreWriter.cleanFilename(key)}.json")
    }

    companion object {
        private const val MISS_TTL_MS = 7L * 24 * 60 * 60 * 1000
        private const val ALGO_VERSION = 2
        private const val YTM_CLIENT_VERSION = "1.20241127.01.00"
        private const val BROWSER_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"

        private val LRC_TAG_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:\.(\d{1,3}))?]""")
        private val VTT_CUE_REGEX = Regex("""^(?:(\d+):)?(\d{2}):(\d{2})\.(\d{3})\s+-->""")
        private val VTT_INLINE_TAG = Regex("""<[^>]+>""")
        private val CAPTION_NOISE = Regex("""^[\[(]?(?:music|applause|instrumental|laughter)[\])]?$""", RegexOption.IGNORE_CASE)

        fun cleanQueryText(raw: String): String = TrackTextHeuristics.cleanTitle(raw)

        fun parseLrc(lrcText: String): List<LrcLine> {
            if (lrcText.isBlank()) return emptyList()
            val result = mutableListOf<LrcLine>()
            for (rawLine in lrcText.lines()) {
                val matches = LRC_TAG_REGEX.findAll(rawLine).toList()
                if (matches.isEmpty()) continue
                val text = rawLine.replace(LRC_TAG_REGEX, "").trim()
                if (text.isBlank()) continue

                for (m in matches) {
                    val min = m.groupValues[1].toLongOrNull() ?: 0L
                    val sec = m.groupValues[2].toLongOrNull() ?: 0L
                    val fracStr = m.groupValues[3]
                    val msPart = when (fracStr.length) {
                        0 -> 0L
                        1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                        2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                        else -> fracStr.take(3).toLongOrNull() ?: 0L
                    }
                    result += LrcLine(timeMs = min * 60_000L + sec * 1000L + msPart, text = text)
                }
            }
            return result.sortedBy { it.timeMs }
        }

        /**
         * Sped-up (Nightcore) or slowed versions keep the words but not the timing. When the
         * lyric's reference length differs from ours by 5–45%, stretch every timestamp to fit.
         */
        fun scaleToDuration(lines: List<LrcLine>, sourceDurationMs: Long, targetDurationMs: Long): List<LrcLine> {
            if (lines.isEmpty() || sourceDurationMs <= 0L || targetDurationMs <= 0L) return lines
            val ratio = targetDurationMs.toDouble() / sourceDurationMs.toDouble()
            val drift = abs(1.0 - ratio)
            if (drift < 0.05 || drift > 0.45) return lines
            return lines.map { it.copy(timeMs = (it.timeMs * ratio).toLong()) }
        }

        internal fun durationOf(o: JsonObject): Long =
            ((o.str("duration")?.toDoubleOrNull() ?: 0.0) * 1000).toLong()

        /** Synced beats plain; among those, the closest reference duration wins. */
        internal fun pickLrcCandidate(candidates: List<JsonObject>, durationMs: Long): JsonObject? {
            val withText = candidates.filter {
                !it.str("syncedLyrics").isNullOrBlank() || !it.str("plainLyrics").isNullOrBlank()
            }
            val pool = withText.filter { !it.str("syncedLyrics").isNullOrBlank() }.ifEmpty { withText }
            if (durationMs <= 0L) return pool.firstOrNull()
            return pool.minByOrNull { abs(durationOf(it) - durationMs) }
        }

        /** WebVTT captions → timed lines, dropping markup and YouTube's rolling duplicate lines. */
        fun parseVtt(vtt: String): List<LrcLine> {
            val out = mutableListOf<LrcLine>()
            val rows = vtt.replace("\r", "").lines()
            var i = 0
            while (i < rows.size) {
                val m = VTT_CUE_REGEX.find(rows[i].trim())
                if (m == null) {
                    i++
                    continue
                }
                val h = m.groupValues[1].toLongOrNull() ?: 0L
                val start = h * 3_600_000L + m.groupValues[2].toLong() * 60_000L +
                    m.groupValues[3].toLong() * 1000L + m.groupValues[4].toLong()
                i++
                val cueRows = mutableListOf<String>()
                while (i < rows.size && rows[i].isNotBlank()) {
                    cueRows += rows[i]
                    i++
                }
                val text = cueRows
                    .map { it.replace(VTT_INLINE_TAG, "").replace("&amp;", "&").replace("&#39;", "'").trim() }
                    .lastOrNull { it.isNotBlank() }
                    ?.trim('♪', ' ')
                if (!text.isNullOrBlank() && !CAPTION_NOISE.matches(text) && out.lastOrNull()?.text != text) {
                    out += LrcLine(start, text)
                }
            }
            return out
        }

        internal fun findLyricsBrowseId(root: JsonElement): String? {
            var found: String? = null
            fun walk(e: JsonElement) {
                if (found != null) return
                when (e) {
                    is JsonObject -> {
                        val id = (e["browseId"] as? JsonPrimitive)?.contentOrNull
                        if (id != null && id.startsWith("MPLYt")) {
                            found = id
                            return
                        }
                        e.values.forEach(::walk)
                    }
                    is JsonArray -> e.forEach(::walk)
                    else -> Unit
                }
            }
            walk(root)
            return found
        }

        internal fun parseYtMusicLyricsText(root: JsonElement): String? {
            var found: String? = null
            fun walk(e: JsonElement) {
                if (found != null) return
                when (e) {
                    is JsonObject -> {
                        val shelf = e["musicDescriptionShelfRenderer"] as? JsonObject
                        val runs = (shelf?.get("description") as? JsonObject)?.get("runs") as? JsonArray
                        if (runs != null) {
                            found = runs.joinToString("") { (it as? JsonObject)?.str("text").orEmpty() }
                            return
                        }
                        e.values.forEach(::walk)
                    }
                    is JsonArray -> e.forEach(::walk)
                    else -> Unit
                }
            }
            walk(root)
            return found?.takeIf { it.isNotBlank() }
        }

        fun findActiveLineIndex(lines: List<LrcLine>, positionMs: Long): Int {
            if (lines.isEmpty()) return -1
            val target = positionMs + 150L
            return lines.indexOfLast { it.timeMs <= target }
        }
    }
}

private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
