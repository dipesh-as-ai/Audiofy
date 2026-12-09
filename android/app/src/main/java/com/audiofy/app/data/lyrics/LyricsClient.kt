package com.audiofy.app.data.lyrics

import com.audiofy.app.data.search.TextMatch
import com.audiofy.app.data.recs.SongCategory
import com.audiofy.app.data.recs.SongCategories
import com.audiofy.app.data.recs.RecKeys
import com.audiofy.app.data.finder.SongVariants
import android.content.Context
import com.audiofy.app.data.importer.YouTubeAudioResolver
import com.audiofy.app.data.storage.MediaStoreWriter
import com.audiofy.app.data.storage.TrackTextHeuristics
import com.audiofy.app.data.youtube.YouTubeMusicInnerTube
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
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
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
    private val youtubeResolver: YouTubeAudioResolver,
    private val innerTube: YouTubeMusicInnerTube
) {
    suspend fun fetchLyrics(
        trackKey: String,
        title: String,
        artist: String,
        durationMs: Long,
        videoIdHint: String? = null,
        /** "Wrong lyrics?": ignore the saved copy and look again. */
        forceRefresh: Boolean = false
    ): LyricsPayload = withContext(Dispatchers.IO) {
        val cacheFile = getCacheFile(trackKey.ifBlank { "${artist}_$title" })
        if (cacheFile.exists() && !forceRefresh) {
            runCatching { json.decodeFromString<LyricsPayload>(cacheFile.readText()) }.getOrNull()?.let { cached ->
                // Lyrics found by an older, looser matcher are looked up again once
                val current = cached.algo >= ALGO_VERSION
                val freshMiss = cached.isEmpty && current && System.currentTimeMillis() - cached.fetchedAt < MISS_TTL_MS
                if ((current && !cached.isEmpty) || freshMiss) return@withContext cached
            }
        }
        // Sped-up / slowed uploads keep the words but not the timing: only those get stretched
        val speedVariant = SongVariants.isSpeedVariant(title)

        val candidates = TrackTextHeuristics.lookupCandidates(artist, title).map { (a, t) ->
            a.split(",", "&", " feat.", " ft.", " x ").first().trim() to t
        }.distinct()

        // Try each (artist, title) guess until LRCLIB has synced lyrics; keep the first plain hit
        var lrc: LyricsPayload? = null
        for ((a, t) in candidates.take(3)) {
            val hit = queryLrcLib(t, a, durationMs, speedVariant) ?: continue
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
            val captions = videoId?.let { runCatching { queryCaptions(it, title, artist) }.getOrNull() }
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

    private fun queryLrcLib(title: String, artist: String, durationMs: Long, speedVariant: Boolean): LyricsPayload? {
        val candidates = mutableListOf<JsonObject>()
        if (artist.isNotBlank()) {
            lrcLibGet(title, artist, durationMs)?.let { candidates += it }
        }
        if (candidates.none { !it.str("syncedLyrics").isNullOrBlank() }) {
            candidates += lrcLibSearch(listOf(title, artist).filter { it.isNotBlank() }.joinToString(" "))
            if (artist.isNotBlank() && candidates.isEmpty()) candidates += lrcLibSearch(title)
        }
        // Only lyrics of this song (title and artist agree, length close), never another song's
        val best = pickLrcCandidate(candidates, durationMs, title, artist, speedVariant) ?: return null
        val synced = scaleToDuration(parseLrc(best.str("syncedLyrics").orEmpty()), durationOf(best), durationMs, speedVariant)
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

    private fun innertube(endpoint: String, extra: JsonObject): JsonElement? = innerTube.call(endpoint, extra)

    // ---- Video captions -----------------------------------------------------------------------

    private suspend fun queryCaptions(videoId: String, title: String, artist: String): LyricsPayload? {
        val tracks = youtubeResolver.fetchCaptionTracks(videoId)
        // Captions in the song's own language (a K-pop or Hindi video often has an English translation first)
        val category = SongCategories.classify(title, artist).category
        val wanted = captionLanguages(category)
        fun inWanted(tag: String) = wanted.any { tag.lowercase().startsWith(it) }
        // Romanized Hindi / Punjabi captions are often tagged "en"; for K-pop and Japanese another
        // language is almost always a translation, so those never fall back
        val translationRisk = category == SongCategory.KPOP || category == SongCategory.JAPANESE
        val chosen = tracks.firstOrNull { !it.isAutoGenerated && inWanted(it.languageTag) }
            ?: tracks.firstOrNull { it.isAutoGenerated && inWanted(it.languageTag) }
            ?: tracks.firstOrNull { !it.isAutoGenerated && !translationRisk }
            ?: tracks.firstOrNull { it.isAutoGenerated && it.languageTag.startsWith("en") && wanted.isEmpty() }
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
        /** 3 (2.4.3): lyrics must match title and artist; older saved lyrics are looked up again once. */
        private const val ALGO_VERSION = 3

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
         * Sped-up (Nightcore) or slowed versions keep the words but not the timing. For those only
         * ([speedVariant]), when the lyric's reference length differs from ours by 5–45%, stretch every
         * timestamp to fit. A video with an intro or a radio edit isn't faster: its timings stay.
         */
        fun scaleToDuration(lines: List<LrcLine>, sourceDurationMs: Long, targetDurationMs: Long, speedVariant: Boolean = false): List<LrcLine> {
            if (!speedVariant || lines.isEmpty() || sourceDurationMs <= 0L || targetDurationMs <= 0L) return lines
            val ratio = targetDurationMs.toDouble() / sourceDurationMs.toDouble()
            val drift = abs(1.0 - ratio)
            if (drift < 0.05 || drift > 0.45) return lines
            return lines.map { it.copy(timeMs = (it.timeMs * ratio).toLong()) }
        }

        private fun closeLength(candidateMs: Long, ourMs: Long, speedVariant: Boolean): Boolean {
            if (candidateMs <= 0L || ourMs <= 0L) return true
            val gap = abs(candidateMs - ourMs)
            return if (speedVariant) gap <= ourMs * 0.45 else gap <= MAX_DURATION_GAP_MS
        }

        /** Same song name: same cleaned title, or most of our title's words in theirs. */
        internal fun sameTitle(ours: String, theirs: String): Boolean {
            if (theirs.isBlank()) return false
            if (SongVariants.sameSong(ours, theirs)) return true
            val a = TextMatch.tokens(SongVariants.baseTitleKey(ours)).toSet()
            val b = TextMatch.tokens(SongVariants.baseTitleKey(theirs)).toSet()
            if (a.isEmpty() || b.isEmpty()) return false
            return a.count { it in b }.toDouble() / a.size >= 0.6
        }

        /** Same artist: one of our artists named in theirs, or the other way round. */
        internal fun sameArtist(ours: String, theirs: String): Boolean {
            if (theirs.isBlank()) return false
            val t = TextMatch.normalize(theirs)
            val o = TextMatch.normalize(ours)
            return RecKeys.artistKeys(ours).any { it.isNotEmpty() && it in t } ||
                RecKeys.artistKeys(theirs).any { it.isNotEmpty() && it in o }
        }

        /** Caption language codes for a song of this kind (empty = no preference). */
        internal fun captionLanguages(category: SongCategory): List<String> = when (category) {
            SongCategory.HINDI -> listOf("hi")
            SongCategory.PUNJABI -> listOf("pa", "hi")
            SongCategory.SOUTH -> listOf("ta", "te", "ml", "kn")
            SongCategory.KPOP -> listOf("ko")
            SongCategory.JAPANESE -> listOf("ja")
            SongCategory.ENGLISH -> listOf("en")
            else -> emptyList()
        }

        internal fun durationOf(o: JsonObject): Long =
            ((o.str("duration")?.toDoubleOrNull() ?: 0.0) * 1000).toLong()

        /** Two lengths further apart than this are different recordings (unless one is sped up / slowed). */
        const val MAX_DURATION_GAP_MS = 10_000L

        /**
         * Only lyrics of this song: the title and artist must agree (when given), and the length must be
         * within [MAX_DURATION_GAP_MS] (45% for a sped-up / slowed upload). Then synced beats plain, and the
         * closest length wins.
         */
        internal fun pickLrcCandidate(
            candidates: List<JsonObject>,
            durationMs: Long,
            title: String = "",
            artist: String = "",
            speedVariant: Boolean = false
        ): JsonObject? {
            val withText = candidates.filter {
                !it.str("syncedLyrics").isNullOrBlank() || !it.str("plainLyrics").isNullOrBlank()
            }.filter { c ->
                (title.isBlank() || sameTitle(title, c.str("trackName").orEmpty())) &&
                    (artist.isBlank() || sameArtist(artist, c.str("artistName").orEmpty())) &&
                    closeLength(durationOf(c), durationMs, speedVariant)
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
