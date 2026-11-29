package com.audiofy.app.data.importer

import com.audiofy.app.data.model.SpotifyEntityType
import com.audiofy.app.data.model.SpotifyMetadata
import com.audiofy.app.data.model.SpotifyTrackMeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SpotifyEmbedClient @Inject constructor(
    private val httpClient: OkHttpClient,
    private val json: Json
) {
    private data class CachedMetadata(
        val metadata: SpotifyMetadata,
        val hasEnrichedCovers: Boolean,
        val cachedAtMs: Long
    )

    private val metadataCache = ConcurrentHashMap<String, CachedMetadata>()

    suspend fun extractMetadata(
        rawInput: String,
        enrichTrackCovers: Boolean = true
    ): SpotifyMetadata = withContext(Dispatchers.IO) {
        val cleanedUrl = extractFirstSpotifyToken(rawInput)
            ?: throw IllegalArgumentException("That doesn't look like a song, album or playlist link.")
        val (entityType, entityId) = parseSpotifyUrl(cleanedUrl)
            ?: throw IllegalArgumentException("Unsupported link: $cleanedUrl")

        val cacheKey = "${entityType.name}:$entityId"
        val now = System.currentTimeMillis()
        val cached = metadataCache[cacheKey]
        if (cached != null && now - cached.cachedAtMs < CACHE_TTL_MS &&
            (!enrichTrackCovers || cached.hasEnrichedCovers)
        ) {
            return@withContext cached.metadata
        }

        val typePath = entityType.name.lowercase(Locale.US)
        val embedUrl = "https://open.spotify.com/embed/$typePath/$entityId"
        val embedResult = fetchStringWithRetry(embedUrl)

        val meta = if (embedResult.body != null) {
            val nextDataJson = extractNextDataJson(embedResult.body)
            if (nextDataJson != null) {
                runCatching {
                    parseNextDataPayload(
                        nextDataJson = nextDataJson,
                        entityType = entityType,
                        entityId = entityId,
                        originalUrl = cleanedUrl,
                        enrichTrackCovers = enrichTrackCovers
                    )
                }.getOrNull()
            } else null
        } else null

        val resolved = meta ?: extractFallbackWebMetadata(
            entityType = entityType,
            entityId = entityId,
            originalUrl = cleanedUrl,
            lastStatusCode = embedResult.statusCode,
            embedUrl = embedUrl
        )

        if (resolved.tracks.isNotEmpty() || resolved.coverUrl.isNotBlank()) {
            metadataCache[cacheKey] = CachedMetadata(
                metadata = resolved,
                hasEnrichedCovers = enrichTrackCovers,
                cachedAtMs = System.currentTimeMillis()
            )
        }
        resolved
    }

    suspend fun parseNextDataPayload(
        nextDataJson: String,
        entityType: SpotifyEntityType,
        entityId: String,
        originalUrl: String,
        enrichTrackCovers: Boolean = false
    ): SpotifyMetadata {
        val root = json.parseToJsonElement(nextDataJson).jsonObject
        val entity = root["props"]?.asObj()
            ?.get("pageProps")?.asObj()
            ?.get("state")?.asObj()
            ?.get("data")?.asObj()
            ?.get("entity")?.asObj()
            ?: throw IllegalStateException("Couldn't read that link.")

        val title = entity.str("name") ?: entity.str("title") ?: "Untitled"
        val subtitle = entity.str("subtitle") ?: ""
        val bestCoverUrl = extractBestCoverUrl(entity)

        val tracks = when (entityType) {
            SpotifyEntityType.PLAYLIST,
            SpotifyEntityType.ALBUM,
            SpotifyEntityType.ARTIST -> {
                val rawList = entity["trackList"]?.asArr().orEmpty()
                val baseTracks = rawList.mapIndexed { idx, el ->
                    val t = el.jsonObject
                    val trackTitle = t.str("title") ?: t.str("name") ?: "Track ${idx + 1}"
                    val trackArtist = t.str("subtitle") ?: subtitle.ifBlank { "Unknown Artist" }
                    val durationMs = t.long("duration") ?: t.long("duration_ms") ?: 0L
                    val uri = t.str("uri").orEmpty()
                    val realId = if (uri.contains(":")) uri.substringAfterLast(":")
                    else (t.str("uid") ?: t.str("id") ?: "")
                    val trackUrl = if (realId.isNotBlank()) "https://open.spotify.com/track/$realId" else ""
                    val previewUrl = t["audioPreview"]?.asObj()?.str("url").orEmpty()

                    SpotifyTrackMeta(
                        index = idx + 1,
                        title = trackTitle,
                        artist = trackArtist,
                        durationMs = durationMs,
                        durationStr = formatDuration(durationMs),
                        uri = uri,
                        trackId = realId,
                        trackUrl = trackUrl,
                        previewUrl = previewUrl,
                        coverUrl = bestCoverUrl
                    )
                }

                if (enrichTrackCovers && baseTracks.isNotEmpty()) {
                    enrichCoversViaOembed(baseTracks)
                } else {
                    baseTracks
                }
            }

            SpotifyEntityType.TRACK -> {
                val artistsArray = entity["artists"]?.asArr().orEmpty()
                val trackArtist = artistsArray
                    .mapNotNull { it.asObj()?.str("name") }
                    .filter { it.isNotBlank() }
                    .joinToString(", ")
                    .ifBlank { subtitle.ifBlank { "Unknown Artist" } }
                val durationMs = entity.long("duration") ?: entity.long("duration_ms") ?: 0L
                val uri = entity.str("uri").orEmpty()
                val realId = if (uri.contains(":")) uri.substringAfterLast(":") else entityId
                val trackUrl = if (realId.isNotBlank()) "https://open.spotify.com/track/$realId" else ""
                val previewUrl = entity["audioPreview"]?.asObj()?.str("url").orEmpty()

                listOf(
                    SpotifyTrackMeta(
                        index = 1,
                        title = title,
                        artist = trackArtist,
                        durationMs = durationMs,
                        durationStr = formatDuration(durationMs),
                        uri = uri,
                        trackId = realId,
                        trackUrl = trackUrl,
                        previewUrl = previewUrl,
                        coverUrl = bestCoverUrl
                    )
                )
            }
        }

        return SpotifyMetadata(
            type = entityType,
            id = entityId,
            title = title,
            subtitle = subtitle,
            coverUrl = bestCoverUrl,
            tracks = tracks,
            originalUrl = originalUrl,
            mayBeCappedAt100 = entityType == SpotifyEntityType.PLAYLIST && tracks.size >= 100
        )
    }

    private suspend fun enrichCoversViaOembed(tracks: List<SpotifyTrackMeta>): List<SpotifyTrackMeta> =
        coroutineScope {
            val semaphore = Semaphore(4)
            tracks.map { track ->
                async(Dispatchers.IO) {
                    if (track.trackId.isBlank()) return@async track
                    semaphore.withPermit {
                        val thumb = fetchOembedThumbnail(track.trackId)
                        if (!thumb.isNullOrBlank()) track.copy(coverUrl = thumb) else track
                    }
                }
            }.awaitAll()
        }

    private fun fetchOembedThumbnail(trackId: String): String? = runCatching {
        val url = "https://open.spotify.com/oembed?url=https://open.spotify.com/track/$trackId"
        val body = fetchString(url) ?: return null
        val obj = json.parseToJsonElement(body).jsonObject
        obj.str("thumbnail_url")
    }.getOrNull()

    private data class FetchOutcome(val body: String?, val statusCode: Int?)

    private fun fetchString(url: String): String? = fetchStringWithRetry(url, maxAttempts = 1).body

    private fun fetchStringWithRetry(url: String, maxAttempts: Int = 3): FetchOutcome {
        var lastCode: Int? = null
        for (attempt in 1..maxAttempts) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", DEFAULT_USER_AGENT)
                    .header("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .header("Referer", "https://open.spotify.com/")
                    .build()
                httpClient.newCall(request).execute().use { resp ->
                    lastCode = resp.code
                    if (resp.isSuccessful) {
                        return FetchOutcome(resp.body?.string(), resp.code)
                    }
                    if (resp.code == 429 || resp.code >= 500) {
                        val retryAfterSec = resp.header("Retry-After")?.toLongOrNull()?.coerceIn(1L, 5L)
                        val delayMs = (retryAfterSec?.times(1000L)) ?: (350L * attempt)
                        if (attempt < maxAttempts) Thread.sleep(delayMs)
                    } else {
                        return FetchOutcome(null, resp.code)
                    }
                }
            } catch (_: IOException) {
                if (attempt < maxAttempts) {
                    runCatching { Thread.sleep(300L * attempt) }
                }
            }
        }
        return FetchOutcome(null, lastCode)
    }

    private suspend fun extractFallbackWebMetadata(
        entityType: SpotifyEntityType,
        entityId: String,
        originalUrl: String,
        lastStatusCode: Int?,
        embedUrl: String
    ): SpotifyMetadata {
        // Fallback 1: check open.spotify.com/{type}/{id} HTML for embedded __NEXT_DATA__
        val typePath = entityType.name.lowercase(Locale.US)
        val webUrl = "https://open.spotify.com/$typePath/$entityId"
        val webRes = fetchStringWithRetry(webUrl, maxAttempts = 2)
        val webNextData = webRes.body?.let(::extractNextDataJson)
        if (webNextData != null) {
            val parsed = runCatching {
                parseNextDataPayload(
                    nextDataJson = webNextData,
                    entityType = entityType,
                    entityId = entityId,
                    originalUrl = originalUrl,
                    enrichTrackCovers = false
                )
            }.getOrNull()
            if (parsed != null && parsed.tracks.isNotEmpty()) {
                return parsed
            }
        }

        val statusHint = lastStatusCode?.let { "HTTP $it" } ?: "network error"
        throw IllegalStateException("Couldn't load that link ($statusHint). Check your connection and try again.")
    }

    private fun extractBestCoverUrl(entity: JsonObject): String {
        val coverCandidates: List<JsonObject> = buildList {
            val coverArt = entity["coverArt"]?.asObj() ?: entity["visualIdentity"]?.asObj()
            if (coverArt != null) {
                coverArt["image"]?.asArr()?.forEach { it.asObj()?.let(::add) }
                coverArt["sources"]?.asArr()?.forEach { it.asObj()?.let(::add) }
            }
            entity["images"]?.asArr()?.forEach { it.asObj()?.let(::add) }
        }

        return coverCandidates
            .maxByOrNull { item ->
                item.int("maxWidth")
                    ?: item.int("width")
                    ?: item.int("maxHeight")
                    ?: item.int("height")
                    ?: 0
            }
            ?.str("url")
            .orEmpty()
    }

    companion object {
        private const val CACHE_TTL_MS = 15 * 60_000L
        const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

        private val SPOTIFY_URL_REGEX = Regex(
            """(?:https?://)?(?:open\.)?spotify\.com/(?:intl-[a-z]+/)?(playlist|track|album|artist)/([a-zA-Z0-9]+)"""
        )
        private val SPOTIFY_URI_REGEX = Regex(
            """spotify:(playlist|track|album|artist):([a-zA-Z0-9]+)"""
        )

        fun extractFirstSpotifyToken(rawText: String): String? {
            if (rawText.isBlank()) return null
            val urlMatch = SPOTIFY_URL_REGEX.find(rawText)
            if (urlMatch != null) {
                val type = urlMatch.groupValues[1]
                val id = urlMatch.groupValues[2]
                return "https://open.spotify.com/$type/$id"
            }
            val uriMatch = SPOTIFY_URI_REGEX.find(rawText)
            if (uriMatch != null) return uriMatch.value
            return null
        }

        fun isSpotifyUrl(input: String?): Boolean =
            input != null && extractFirstSpotifyToken(input) != null

        fun parseSpotifyUrl(input: String?): Pair<SpotifyEntityType, String>? {
            if (input.isNullOrBlank()) return null
            val trimmed = input.trim()

            SPOTIFY_URI_REGEX.find(trimmed)?.let { m ->
                val type = toEntityType(m.groupValues[1]) ?: return null
                return type to m.groupValues[2]
            }

            SPOTIFY_URL_REGEX.find(trimmed)?.let { m ->
                val type = toEntityType(m.groupValues[1]) ?: return null
                return type to m.groupValues[2]
            }

            return null
        }

        fun extractNextDataJson(html: String): String? {
            val regex = Regex(
                """<script\s+id="__NEXT_DATA__"\s+type="application/json">(.*?)</script>""",
                setOf(RegexOption.DOT_MATCHES_ALL)
            )
            return regex.find(html)?.groupValues?.getOrNull(1)
        }

        fun formatDuration(ms: Long): String {
            if (ms <= 0L) return "0:00"
            val totalSec = ms / 1000L
            val min = totalSec / 60L
            val sec = totalSec % 60L
            return String.format(Locale.US, "%d:%02d", min, sec)
        }

        private fun toEntityType(raw: String): SpotifyEntityType? = when (raw.lowercase(Locale.US)) {
            "track" -> SpotifyEntityType.TRACK
            "playlist" -> SpotifyEntityType.PLAYLIST
            "album" -> SpotifyEntityType.ALBUM
            "artist" -> SpotifyEntityType.ARTIST
            else -> null
        }
    }
}

private fun JsonElement.asObj(): JsonObject? = this as? JsonObject
private fun JsonElement.asArr(): JsonArray? = this as? JsonArray
private fun JsonObject.str(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull
private fun JsonObject.int(key: String): Int? = this[key]?.jsonPrimitive?.intOrNull
private fun JsonObject.long(key: String): Long? = this[key]?.jsonPrimitive?.longOrNull
