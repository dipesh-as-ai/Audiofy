package com.audiofy.app.data.lyrics

import android.content.Context
import com.audiofy.app.data.importer.SpotifyEmbedClient
import com.audiofy.app.data.storage.MediaStoreWriter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class LrcLine(
    val timeMs: Long,
    val text: String
)

@Serializable
data class LyricsPayload(
    val trackKey: String,
    val syncedLines: List<LrcLine> = emptyList(),
    val plainLines: List<String> = emptyList()
) {
    val isSynced: Boolean get() = syncedLines.isNotEmpty()
    val isEmpty: Boolean get() = syncedLines.isEmpty() && plainLines.isEmpty()
}

@Singleton
class LyricsClient @Inject constructor(
    @ApplicationContext private val context: Context,
    private val httpClient: OkHttpClient,
    private val json: Json
) {
    suspend fun fetchLyrics(
        trackKey: String,
        title: String,
        artist: String,
        durationMs: Long
    ): LyricsPayload = withContext(Dispatchers.IO) {
        val cacheFile = getCacheFile(trackKey.ifBlank { "${artist}_$title" })
        if (cacheFile.exists()) {
            runCatching {
                json.decodeFromString<LyricsPayload>(cacheFile.readText())
            }.getOrNull()?.let { cached ->
                if (!cached.isEmpty) return@withContext cached
            }
        }

        val cleanTitle = cleanQueryText(title)
        val cleanArtist = cleanQueryText(
            artist.split(",", "&", "feat.", "ft.").firstOrNull().orEmpty().ifBlank { artist }
        )

        // 1. Exact LRCLIB lookup
        val exact = queryLrcLibGet(cleanTitle, cleanArtist, durationMs)
        val resolved = if (exact != null && exact.isSynced) {
            exact
        } else {
            // 2. Fuzzy LRCLIB search fallback
            val searched = queryLrcLibSearch(cleanTitle, cleanArtist)
            when {
                searched != null && searched.isSynced -> searched
                exact != null && !exact.isEmpty -> exact
                searched != null && !searched.isEmpty -> searched
                else -> LyricsPayload(trackKey = trackKey)
            }
        }

        val finalPayload = resolved.copy(trackKey = trackKey)
        if (!finalPayload.isEmpty) {
            runCatching {
                cacheFile.parentFile?.mkdirs()
                cacheFile.writeText(json.encodeToString(finalPayload))
            }
        }
        finalPayload
    }

    private fun queryLrcLibGet(title: String, artist: String, durationMs: Long): LyricsPayload? =
        runCatching {
            val urlBuilder = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
                .addQueryParameter("track_name", title)
                .addQueryParameter("artist_name", artist)
            if (durationMs > 1000L) {
                urlBuilder.addQueryParameter("duration", (durationMs / 1000L).toString())
            }
            val body = fetchString(urlBuilder.build().toString()) ?: return null
            parseLrcLibObject(json.parseToJsonElement(body).jsonObject)
        }.getOrNull()

    private fun queryLrcLibSearch(title: String, artist: String): LyricsPayload? =
        runCatching {
            val query = "$title $artist".trim()
            val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
                .addQueryParameter("q", query)
                .build()
                .toString()
            val body = fetchString(url) ?: return null
            val array = json.parseToJsonElement(body).jsonArray
            val objects = array.mapNotNull { it as? JsonObject }
            val syncedBest = objects.firstOrNull { !it.str("syncedLyrics").isNullOrBlank() }
                ?: objects.firstOrNull { !it.str("plainLyrics").isNullOrBlank() }
                ?: return null
            parseLrcLibObject(syncedBest)
        }.getOrNull()

    private fun parseLrcLibObject(obj: JsonObject): LyricsPayload {
        val syncedRaw = obj.str("syncedLyrics").orEmpty()
        val plainRaw = obj.str("plainLyrics").orEmpty()
        val syncedLines = parseLrc(syncedRaw)
        val plainLines = plainRaw.lines().map { it.trim() }.filter { it.isNotBlank() }
        return LyricsPayload(
            trackKey = obj.str("id").orEmpty(),
            syncedLines = syncedLines,
            plainLines = plainLines
        )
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
        private val LRC_TAG_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:\.(\d{1,3}))?]""")
        private val NOISE_PARENS = Regex("""\s*[\[(](?:official|lyrics?|audio|music video|hd|4k|slowed|reverb|feat\.?|ft\.?)[^)\]]*[\])]""", RegexOption.IGNORE_CASE)

        fun cleanQueryText(raw: String): String =
            raw.replace(NOISE_PARENS, "")
                .replace(Regex("""\s+-\s+(?:slowed|reverb|lyrics?|audio).*$""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\s+"""), " ")
                .trim()
                .ifBlank { raw.trim() }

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
                    val totalMs = min * 60_000L + sec * 1000L + msPart
                    result += LrcLine(timeMs = totalMs, text = text)
                }
            }
            return result.sortedBy { it.timeMs }
        }

        fun findActiveLineIndex(lines: List<LrcLine>, positionMs: Long): Int {
            if (lines.isEmpty()) return -1
            val target = positionMs + 150L
            return lines.indexOfLast { it.timeMs <= target }
        }
    }
}

private fun JsonObject.str(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull
