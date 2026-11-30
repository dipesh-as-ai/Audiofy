package com.audiofy.app.data.finder

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
import java.util.TimeZone
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** A song identified by the platform's own credit or by audio fingerprint. */
data class IdentifiedSong(
    val title: String,
    val artist: String,
    val album: String = "",
    val year: String = "",
    val coverUrl: String = "",
    val isrc: String = "",
    /** Official video link the recognition service suggests, when it has one. */
    val youtubeUrl: String = ""
)

/** Sends a fingerprint to Shazam's recognition endpoint (same request as shazamio) and parses the match. */
@Singleton
class ShazamClient @Inject constructor(
    private val httpClient: OkHttpClient,
    private val json: Json
) {
    suspend fun recognize(signature: ShazamSignature): IdentifiedSong? = withContext(Dispatchers.IO) {
        val body = buildJsonObject {
            put("timezone", TimeZone.getDefault().id)
            putJsonObject("signature") {
                put("uri", signature.toUri())
                put("samplems", signature.sampleMs)
            }
            put("timestamp", System.currentTimeMillis())
            putJsonObject("context") {}
            putJsonObject("geolocation") {}
        }
        val url = "https://amp.shazam.com/discovery/v5/en/US/android/-/tag/" +
            "${UUID.randomUUID().toString().uppercase()}/${UUID.randomUUID().toString().uppercase()}" +
            "?sync=true&webv3=true&sampling=true&connected=&shazamapiversion=v3&sharehub=true" +
            "&hubv5minorversion=v5.1&hidelb=true&video=v3"
        val req = Request.Builder()
            .url(url)
            .header("X-Shazam-Platform", "IPHONE")
            .header("X-Shazam-AppVersion", "14.1.0")
            .header("Accept", "*/*")
            .header("Accept-Language", "en-US")
            .header("User-Agent", "Dalvik/2.1.0 (Linux; U; Android 14; Pixel 8 Build/AP2A.240805.005)")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("Recognition service returned ${resp.code}")
            parseMatch(json.parseToJsonElement(resp.body?.string().orEmpty()))
        }
    }

    companion object {
        /** Pulls title, artist, album, year, cover, ISRC and the suggested video out of a match response. */
        fun parseMatch(root: JsonElement): IdentifiedSong? {
            val track = (root as? JsonObject)?.get("track") as? JsonObject ?: return null
            val title = track.str("title")?.takeIf { it.isNotBlank() } ?: return null
            var album = ""
            var year = ""
            var youtube = ""
            for (section in (track["sections"] as? JsonArray).orEmpty()) {
                val sec = section as? JsonObject ?: continue
                when (sec.str("type")) {
                    "SONG" -> for (m in (sec["metadata"] as? JsonArray).orEmpty()) {
                        val meta = m as? JsonObject ?: continue
                        val label = meta.str("title").orEmpty().lowercase()
                        val text = meta.str("text").orEmpty()
                        when {
                            "album" in label -> album = text
                            "released" in label || "year" in label -> year = text
                        }
                    }
                    "VIDEO" -> youtube = sec.findUrl("youtube.com") ?: sec.findUrl("youtu.be") ?: ""
                }
            }
            val images = track["images"] as? JsonObject
            return IdentifiedSong(
                title = title,
                artist = track.str("subtitle").orEmpty(),
                album = album,
                year = year,
                coverUrl = images?.str("coverarthq") ?: images?.str("coverart").orEmpty(),
                isrc = track.str("isrc").orEmpty(),
                youtubeUrl = youtube
            )
        }

        private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

        private fun JsonElement.findUrl(host: String): String? = when (this) {
            is JsonPrimitive -> contentOrNull?.takeIf { it.startsWith("http") && host in it }
            is JsonObject -> values.firstNotNullOfOrNull { it.findUrl(host) }
            is JsonArray -> firstNotNullOfOrNull { it.findUrl(host) }
        }
    }
}
