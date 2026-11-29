package com.audiofy.app.data.share

import com.audiofy.app.data.model.SpotifyEntityType
import com.audiofy.app.data.model.SpotifyMetadata
import com.audiofy.app.data.model.SpotifyTrackMeta
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.Inflater

data class SharedSong(
    val title: String,
    val artist: String,
    val durationMs: Long,
    /** YouTube video id when known: the recipient downloads exactly this audio. */
    val videoId: String? = null
)

data class SharedCollection(
    val isPlaylist: Boolean,
    val name: String,
    val songs: List<SharedSong>
)

/**
 * Playlist / song share links.
 *
 * `https://dipesh-as-ai.github.io/Audiofy/s/#<payload>` where payload is
 * base64url(raw-deflate(JSON)) of `{"v":1,"k":"p"|"s","n":name,"c":[[title,artist,seconds,videoId?],…]}`.
 * Everything lives in the URL fragment, so no server ever receives the song list.
 */
object ShareLinkCodec {
    const val BASE_URL = "https://dipesh-as-ai.github.io/Audiofy/s/"
    const val APP_SCHEME_PREFIX = "audiofy://s/"
    const val MAX_SONGS = 300
    private const val VERSION = 1
    private const val MAX_DECODED_BYTES = 64 * 1024
    private const val MAX_PAYLOAD_CHARS = 120_000
    private val VIDEO_ID = Regex("^[A-Za-z0-9_-]{11}$")
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(collection: SharedCollection): String {
        val body = buildJsonObject {
            put("v", VERSION)
            put("k", if (collection.isPlaylist) "p" else "s")
            put("n", collection.name.take(120))
            put("c", buildJsonArray {
                collection.songs.take(MAX_SONGS).forEach { song ->
                    add(buildJsonArray {
                        add(JsonPrimitive(song.title.take(150)))
                        add(JsonPrimitive(song.artist.take(100)))
                        add(JsonPrimitive((song.durationMs / 1000L).coerceAtLeast(0L)))
                        song.videoId?.takeIf { VIDEO_ID.matches(it) }?.let { add(JsonPrimitive(it)) }
                    })
                }
            })
        }
        return BASE_URL + "#" + base64Url(deflate(body.toString().toByteArray(Charsets.UTF_8)))
    }

    /** True for our web share link or the app's custom-scheme link. */
    fun isShareLink(text: String?): Boolean {
        val t = text?.trim() ?: return false
        return t.contains("dipesh-as-ai.github.io/Audiofy/s/") || t.startsWith(APP_SCHEME_PREFIX)
    }

    /** Finds a share link inside shared text ("🎧 Road Trip … https://…/s/#abc"). */
    fun extractLink(text: String?): String? {
        if (text.isNullOrBlank()) return null
        return Regex("""(https://dipesh-as-ai\.github\.io/Audiofy/s/\S*|audiofy://s/\S+)""").find(text)?.value
    }

    /** Decodes a full link (or bare payload). Returns null for anything malformed or oversized. */
    fun decode(link: String): SharedCollection? = runCatching {
        val payload = when {
            link.contains("#") -> link.substringAfter('#')
            link.startsWith(APP_SCHEME_PREFIX) -> link.removePrefix(APP_SCHEME_PREFIX)
            else -> link
        }.trim().trimEnd('/')
        if (payload.isEmpty() || payload.length > MAX_PAYLOAD_CHARS) return null
        val bytes = inflate(Base64.getUrlDecoder().decode(payload)) ?: return null
        val obj = json.parseToJsonElement(bytes.toString(Charsets.UTF_8)) as? JsonObject ?: return null
        if ((obj["v"]?.jsonPrimitive?.intOrNull ?: 0) != VERSION) return null
        val songs = (obj["c"] as? JsonArray ?: return null).take(MAX_SONGS).mapNotNull { entry ->
            val row = entry as? JsonArray ?: return@mapNotNull null
            val title = row.getOrNull(0)?.jsonPrimitive?.contentOrNull?.trim().orEmpty().take(150)
            if (title.isBlank()) return@mapNotNull null
            SharedSong(
                title = title,
                artist = row.getOrNull(1)?.jsonPrimitive?.contentOrNull?.trim().orEmpty().take(100),
                durationMs = (row.getOrNull(2)?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L)
                    .coerceIn(0L, 6L * 3600) * 1000L,
                videoId = row.getOrNull(3)?.jsonPrimitive?.contentOrNull?.takeIf { VIDEO_ID.matches(it) }
            )
        }
        if (songs.isEmpty()) return null
        SharedCollection(
            isPlaylist = obj["k"]?.jsonPrimitive?.contentOrNull != "s",
            name = obj["n"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty().take(120).ifBlank { "Shared playlist" },
            songs = songs
        )
    }.getOrNull()

    /** Turns a shared list into the import pipeline's metadata (same preview + "Download all" flow). */
    fun toMetadata(collection: SharedCollection, link: String): SpotifyMetadata {
        val crc = CRC32().apply { update(link.toByteArray()) }.value.toString(16)
        return SpotifyMetadata(
            type = if (collection.isPlaylist) SpotifyEntityType.PLAYLIST else SpotifyEntityType.TRACK,
            id = "share_$crc",
            title = collection.name,
            subtitle = "Shared with Audiofy • ${collection.songs.size} song${if (collection.songs.size == 1) "" else "s"}",
            coverUrl = collection.songs.firstNotNullOfOrNull { it.videoId }?.let(::thumbnail).orEmpty(),
            tracks = collection.songs.mapIndexed { i, song ->
                SpotifyTrackMeta(
                    index = i + 1,
                    title = song.title,
                    artist = song.artist,
                    durationMs = song.durationMs,
                    durationStr = formatDuration(song.durationMs),
                    uri = "",
                    trackId = song.videoId?.let { "yt_$it" }.orEmpty(),
                    trackUrl = song.videoId?.let { "https://www.youtube.com/watch?v=$it" }.orEmpty(),
                    coverUrl = song.videoId?.let(::thumbnail).orEmpty()
                )
            },
            originalUrl = link
        )
    }

    private fun thumbnail(videoId: String) = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

    private fun formatDuration(ms: Long): String {
        val total = ms / 1000
        return "%d:%02d".format(total / 60, total % 60)
    }

    private fun deflate(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        deflater.setInput(input)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (!deflater.finished()) out.write(buf, 0, deflater.deflate(buf))
        deflater.end()
        return out.toByteArray()
    }

    private fun inflate(input: ByteArray): ByteArray? {
        val inflater = Inflater(true)
        try {
            inflater.setInput(input)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            var fedDummyByte = false
            while (!inflater.finished()) {
                val n = inflater.inflate(buf)
                if (n == 0 && inflater.needsInput() && !fedDummyByte) {
                    // "nowrap" streams may need one extra dummy byte to finish (see Inflater docs)
                    inflater.setInput(byteArrayOf(0))
                    fedDummyByte = true
                    continue
                }
                if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) break
                out.write(buf, 0, n)
                if (out.size() > MAX_DECODED_BYTES) return null
            }
            return if (inflater.finished()) out.toByteArray() else null
        } finally {
            inflater.end()
        }
    }

    private fun base64Url(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
}
