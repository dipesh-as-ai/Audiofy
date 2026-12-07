package com.audiofy.app.data.youtube

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Minimal, key-less client for YouTube Music's web API (the "WEB_REMIX" InnerTube client).
 * Shared by lyrics (next/browse for the lyrics tab) and recommendations (song radio).
 * Blocking: call from Dispatchers.IO.
 */
@Singleton
class YouTubeMusicInnerTube @Inject constructor(
    private val httpClient: OkHttpClient,
    private val json: Json
) {
    /** POSTs to music.youtube.com/youtubei/v1/[endpoint]; null on any network / HTTP / parse failure. */
    fun call(endpoint: String, extra: JsonObject): JsonElement? = runCatching {
        val body = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", CLIENT_VERSION)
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

    /**
     * "Song radio" for a video: the up-next queue YouTube Music builds from that song
     * (playlist RDAMVM<id>). The seed itself is left out. Empty on failure.
     */
    fun songRadio(videoId: String): List<RadioTrack> {
        val response = call(
            "next",
            buildJsonObject {
                put("videoId", videoId)
                put("playlistId", "RDAMVM$videoId")
                put("isAudioOnly", true)
            }
        ) ?: return emptyList()
        return parseRadio(response).filter { it.videoId != videoId }
    }

    /**
     * YouTube Music's own type-ahead for a partial query ("peo" → "people", "people libianca" …),
     * most popular first. Empty on failure.
     */
    fun searchSuggestions(input: String): List<String> {
        val response = call("music/get_search_suggestions", buildJsonObject { put("input", input) }) ?: return emptyList()
        return parseSuggestions(response)
    }

    /** Photo of the best-matching artist on YouTube Music, sized for avatars; null when there is none. */
    fun searchArtistImage(name: String, sizePx: Int = 400): String? {
        val response = call(
            "search",
            buildJsonObject {
                put("query", name)
                put("params", ARTISTS_FILTER)
            }
        ) ?: return null
        return parseArtistImage(response, sizePx)
    }

    data class RadioTrack(
        val videoId: String,
        val title: String,
        val artist: String,
        val durationMs: Long,
        val thumbnailUrl: String,
        /** Official audio or official video (YouTube Music's ATV / OMV), not a user upload. */
        val official: Boolean = false
    )

    companion object {
        const val CLIENT_VERSION = "1.20241127.01.00"
        const val BROWSER_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"

        /** `search` params for the "Artists" filter. */
        const val ARTISTS_FILTER = "EgWKAQIgAWoKEAMQBBAJEAoQBQ=="

        private val SIZED = Regex("""=w\d+-h\d+[^/]*$""")
        private val SQUARE = Regex("""=s\d+[^/]*$""")

        /**
         * First artist result's photo in a `search` response (artist rows link to an artist page),
         * re-sized to [sizePx]. Null when no artist result has a picture.
         */
        fun parseArtistImage(root: JsonElement, sizePx: Int = 400): String? {
            var found: String? = null
            fun walk(e: JsonElement) {
                if (found != null) return
                when (e) {
                    is JsonObject -> {
                        val r = (e["musicResponsiveListItemRenderer"] ?: e["musicCardShelfRenderer"]) as? JsonObject
                        if (r != null && mentions(r, "MUSIC_PAGE_TYPE_ARTIST")) {
                            thumbnails(r).lastOrNull()?.let { found = resizeThumb(it, sizePx); return }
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

        /**
         * Query suggestions from a `music/get_search_suggestions` response, in order: each
         * searchSuggestionRenderer's search query (else its text runs). Song / artist cards are ignored.
         */
        fun parseSuggestions(root: JsonElement): List<String> {
            val out = mutableListOf<String>()
            fun walk(e: JsonElement) {
                when (e) {
                    is JsonObject -> {
                        (e["searchSuggestionRenderer"] as? JsonObject)?.let { r ->
                            val query = ((r["navigationEndpoint"] as? JsonObject)?.get("searchEndpoint") as? JsonObject)?.str("query")
                            (query ?: runsText(r["suggestion"])).trim().takeIf { it.isNotEmpty() }?.let(out::add)
                            return
                        }
                        e.values.forEach(::walk)
                    }
                    is JsonArray -> e.forEach(::walk)
                    else -> Unit
                }
            }
            walk(root)
            return out.distinctBy { it.lowercase() }
        }

        /** googleusercontent / ggpht thumbnails take their size from the URL suffix. */
        fun resizeThumb(url: String, sizePx: Int): String = when {
            SIZED.containsMatchIn(url) -> url.replace(SIZED, "=w$sizePx-h$sizePx-p-l90-rj")
            SQUARE.containsMatchIn(url) -> url.replace(SQUARE, "=s$sizePx")
            else -> url
        }

        private fun mentions(e: JsonElement, text: String): Boolean = when (e) {
            is JsonPrimitive -> e.contentOrNull == text
            is JsonObject -> e.values.any { mentions(it, text) }
            is JsonArray -> e.any { mentions(it, text) }
        }

        /** Every thumbnail url under [e], in document order (the last one of a list is the largest). */
        private fun thumbnails(e: JsonElement): List<String> {
            val out = mutableListOf<String>()
            fun walk(x: JsonElement) {
                when (x) {
                    is JsonObject -> {
                        (x["thumbnails"] as? JsonArray)?.let { arr ->
                            arr.mapNotNullTo(out) { (it as? JsonObject)?.str("url") }
                            return
                        }
                        x.values.forEach(::walk)
                    }
                    is JsonArray -> x.forEach(::walk)
                    else -> Unit
                }
            }
            walk(e)
            return out
        }

        /**
         * Pulls every playlistPanelVideoRenderer out of a `next` response, wherever it sits
         * (the surrounding layout changes often; the renderer itself is stable).
         */
        fun parseRadio(root: JsonElement): List<RadioTrack> {
            val out = mutableListOf<RadioTrack>()
            fun walk(e: JsonElement) {
                when (e) {
                    is JsonObject -> {
                        (e["playlistPanelVideoRenderer"] as? JsonObject)?.let { r -> toTrack(r)?.let(out::add) }
                        e.values.forEach(::walk)
                    }
                    is JsonArray -> e.forEach(::walk)
                    else -> Unit
                }
            }
            walk(root)
            return out.distinctBy { it.videoId }
        }

        private fun toTrack(r: JsonObject): RadioTrack? {
            val id = r.str("videoId")?.takeIf { it.length == 11 } ?: return null
            val title = runsText(r["title"]).ifBlank { return null }
            // Byline: "Artist & Artist • Album • 2021"; the artist is everything before the first " • "
            val byline = runs(r["longBylineText"]).ifEmpty { runs(r["shortBylineText"]) }
            val artist = byline.takeWhile { it.trim() != "•" }.joinToString("").trim()
            val length = runsText(r["lengthText"])
            val thumbs = ((r["thumbnail"] as? JsonObject)?.get("thumbnails") as? JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.str("url") }.orEmpty()
            return RadioTrack(
                videoId = id,
                title = title,
                artist = artist,
                durationMs = parseLength(length),
                thumbnailUrl = thumbs.lastOrNull().orEmpty(),
                official = isOfficial(videoType(r))
            )
        }

        /**
         * Radio tracks are official unless YouTube Music marks them as a user upload (UGC). The type
         * itself is unreliable (real songs sometimes come back as "podcast episode"), so only UGC counts
         * against a track; no type at all says nothing.
         */
        internal fun isOfficial(videoType: String?): Boolean = videoType != null && videoType != "MUSIC_VIDEO_TYPE_UGC"

        /** The track's musicVideoType, from its play button (navigationEndpoint) first. */
        private fun videoType(r: JsonObject): String? {
            val config = ((((r["navigationEndpoint"] as? JsonObject)?.get("watchEndpoint") as? JsonObject)
                ?.get("watchEndpointMusicSupportedConfigs") as? JsonObject)
                ?.get("watchEndpointMusicConfig") as? JsonObject)
            return config?.str("musicVideoType") ?: anyVideoType(r)
        }

        private fun anyVideoType(e: JsonElement): String? = when (e) {
            is JsonObject -> e.str("musicVideoType") ?: e.values.firstNotNullOfOrNull(::anyVideoType)
            is JsonArray -> e.firstNotNullOfOrNull(::anyVideoType)
            else -> null
        }

        private fun runs(e: JsonElement?): List<String> =
            ((e as? JsonObject)?.get("runs") as? JsonArray)?.mapNotNull { (it as? JsonObject)?.str("text") }.orEmpty()

        private fun runsText(e: JsonElement?): String =
            runs(e).joinToString("").ifBlank { (e as? JsonObject)?.str("simpleText").orEmpty() }.trim()

        private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

        /** "3:45" / "1:02:03" → milliseconds; 0 when unknown. */
        fun parseLength(text: String): Long {
            val parts = text.trim().split(':').map { it.toLongOrNull() ?: return 0L }
            if (parts.isEmpty() || parts.size > 3) return 0L
            return parts.fold(0L) { acc, p -> acc * 60 + p } * 1000
        }
    }
}
