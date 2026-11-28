package com.audiofy.app.data.importer

import com.audiofy.app.data.model.SpotifyEntityType
import com.audiofy.app.data.model.SpotifyMetadata
import com.audiofy.app.data.model.SpotifyTrackMeta
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SpotifyExportFileParser @Inject constructor(
    private val json: Json
) {
    /**
     * Parses either:
     * 1) Spotify Privacy Export `YourLibrary.json` (`{"tracks":[...]}`)
     * 2) WebView / generic JSON array of track objects (`[{"id":...,"title":...,"artist":...}]`)
     * 3) Exportify / CSV exports (`Track URI,Track Name,Artist Name(s),Album Name,Duration (ms)`)
     */
    fun parseExportContent(
        rawContent: String,
        playlistTitle: String = "Spotify Liked Songs"
    ): SpotifyMetadata {
        val trimmed = rawContent.trim().trimStart('\uFEFF')
        if (trimmed.isBlank()) {
            throw IllegalArgumentException("Selected file is empty.")
        }
        return when {
            trimmed.startsWith("{") -> parsePrivacyLibraryJson(trimmed, playlistTitle)
            trimmed.startsWith("[") -> parseWebExtractedJson(trimmed, playlistTitle)
            else -> parseExportifyCsv(trimmed, playlistTitle)
        }
    }

    fun parsePrivacyLibraryJson(
        rawJson: String,
        playlistTitle: String = "Spotify Liked Songs"
    ): SpotifyMetadata {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val rawTracks = root["tracks"]?.asArr().orEmpty()
        val tracks = buildDedupedTracks(
            rawTracks.mapIndexedNotNull { idx, el ->
                val obj = el.asObj() ?: return@mapIndexedNotNull null
                val title = obj.str("track") ?: obj.str("name") ?: obj.str("title") ?: ""
                val artist = obj.str("artist") ?: obj.str("artists") ?: "Unknown Artist"
                val uri = obj.str("uri").orEmpty()
                val id = extractTrackId(uri, obj.str("id"))
                val durationMs = obj.long("durationMs") ?: obj.long("duration_ms") ?: 0L
                val coverUrl = obj.str("coverUrl").orEmpty()
                if (title.isBlank()) return@mapIndexedNotNull null
                buildTrackMeta(
                    index = idx + 1,
                    id = id,
                    uri = uri,
                    title = title,
                    artist = artist,
                    durationMs = durationMs,
                    coverUrl = coverUrl
                )
            }
        )
        if (tracks.isEmpty()) {
            throw IllegalArgumentException("No liked tracks found inside YourLibrary.json.")
        }
        return buildLikedMetadata(playlistTitle, "Imported from Spotify YourLibrary.json", tracks)
    }

    fun parseWebExtractedJson(
        rawJsonArray: String,
        playlistTitle: String = "Spotify Liked Songs"
    ): SpotifyMetadata {
        val arr = json.parseToJsonElement(rawJsonArray).jsonArray
        val tracks = buildDedupedTracks(
            arr.mapIndexedNotNull { idx, el ->
                val obj = el.asObj() ?: return@mapIndexedNotNull null
                val title = obj.str("title") ?: obj.str("name") ?: ""
                val artist = obj.str("artist") ?: obj.str("artists") ?: "Unknown Artist"
                val rawId = obj.str("id") ?: obj.str("trackId") ?: ""
                val uri = obj.str("uri").orEmpty()
                val id = extractTrackId(uri, rawId)
                val durationMs = obj.long("durationMs") ?: obj.long("duration_ms") ?: 0L
                val coverUrl = obj.str("coverUrl").orEmpty()
                if (title.isBlank()) return@mapIndexedNotNull null
                buildTrackMeta(
                    index = idx + 1,
                    id = id,
                    uri = uri,
                    title = title,
                    artist = artist,
                    durationMs = durationMs,
                    coverUrl = coverUrl
                )
            }
        )
        if (tracks.isEmpty()) {
            throw IllegalArgumentException("No tracks were captured. Make sure you are signed into Spotify Liked Songs and try again.")
        }
        return buildLikedMetadata(playlistTitle, "Extracted from your Spotify Liked Songs", tracks)
    }

    fun parseExportifyCsv(
        rawCsv: String,
        playlistTitle: String = "Spotify Liked Songs"
    ): SpotifyMetadata {
        val rows = parseCsvRows(rawCsv)
        if (rows.size < 2) {
            throw IllegalArgumentException("CSV file does not contain any track rows.")
        }
        val headers = rows.first().map { it.trim().lowercase(Locale.US) }
        val uriIdx = findCol(headers, "track uri", "uri", "spotify uri")
        val idIdx = findCol(headers, "track id", "id")
        val titleIdx = findCol(headers, "track name", "title", "track", "song")
        val artistIdx = findCol(headers, "artist name(s)", "artist names", "artist name", "artist", "artists")
        val durationIdx = findCol(headers, "duration (ms)", "duration_ms", "durationms", "duration")

        if (titleIdx < 0) {
            throw IllegalArgumentException("Unsupported CSV format: missing 'Track Name' column.")
        }

        val parsed = rows.drop(1).mapIndexedNotNull { idx, cols ->
            val title = cols.getOrNull(titleIdx)?.trim().orEmpty()
            if (title.isBlank()) return@mapIndexedNotNull null
            val artist = cols.getOrNull(artistIdx)?.trim().orEmpty().ifBlank { "Unknown Artist" }
                .replace(Regex("""\s*;\s*"""), ", ")
            val uri = cols.getOrNull(uriIdx)?.trim().orEmpty()
            val explicitId = cols.getOrNull(idIdx)?.trim()
            val id = extractTrackId(uri, explicitId)
            val durationMs = cols.getOrNull(durationIdx)?.trim()?.toLongOrNull() ?: 0L
            buildTrackMeta(
                index = idx + 1,
                id = id,
                uri = uri,
                title = title,
                artist = artist,
                durationMs = durationMs,
                coverUrl = ""
            )
        }
        val tracks = buildDedupedTracks(parsed)
        if (tracks.isEmpty()) {
            throw IllegalArgumentException("No valid tracks found in CSV file.")
        }
        return buildLikedMetadata(playlistTitle, "Imported from CSV export", tracks)
    }

    private fun buildDedupedTracks(input: List<SpotifyTrackMeta>): List<SpotifyTrackMeta> {
        val seen = HashSet<String>()
        val result = mutableListOf<SpotifyTrackMeta>()
        for (t in input) {
            val key = t.trackId.takeIf { it.isNotBlank() }
                ?: "${t.title.lowercase(Locale.US)}::${t.artist.lowercase(Locale.US)}"
            if (seen.add(key)) {
                result += t.copy(index = result.size + 1)
            }
        }
        return result
    }

    private fun buildLikedMetadata(
        title: String,
        subtitle: String,
        tracks: List<SpotifyTrackMeta>
    ): SpotifyMetadata {
        val firstCover = tracks.firstNotNullOfOrNull { it.coverUrl.takeIf(String::isNotBlank) }.orEmpty()
        return SpotifyMetadata(
            type = SpotifyEntityType.PLAYLIST,
            id = LIKED_PLAYLIST_ID,
            title = title,
            subtitle = subtitle,
            coverUrl = firstCover,
            tracks = tracks,
            originalUrl = LIKED_COLLECTION_URL,
            mayBeCappedAt100 = false
        )
    }

    private fun buildTrackMeta(
        index: Int,
        id: String,
        uri: String,
        title: String,
        artist: String,
        durationMs: Long,
        coverUrl: String
    ): SpotifyTrackMeta {
        val normalizedUri = when {
            uri.isNotBlank() -> uri
            id.isNotBlank() -> "spotify:track:$id"
            else -> ""
        }
        val trackUrl = if (id.isNotBlank()) "https://open.spotify.com/track/$id" else ""
        return SpotifyTrackMeta(
            index = index,
            title = title.trim(),
            artist = artist.trim().ifBlank { "Unknown Artist" },
            durationMs = durationMs.coerceAtLeast(0L),
            durationStr = SpotifyEmbedClient.formatDuration(durationMs),
            uri = normalizedUri,
            trackId = id,
            trackUrl = trackUrl,
            coverUrl = coverUrl
        )
    }

    private fun extractTrackId(uri: String, explicitId: String?): String {
        val cleaned = explicitId?.trim().orEmpty()
        if (cleaned.isNotBlank()) {
            return cleaned.substringAfterLast(":").substringAfterLast("/").substringBefore("?")
        }
        if (uri.contains("spotify:track:")) {
            return uri.substringAfter("spotify:track:").substringBefore("?")
        }
        if (uri.contains("/track/")) {
            return uri.substringAfter("/track/").substringBefore("?").substringBefore("/")
        }
        return ""
    }

    private fun findCol(headers: List<String>, vararg names: String): Int {
        for (name in names) {
            val idx = headers.indexOf(name)
            if (idx >= 0) return idx
        }
        return -1
    }

    /**
     * Minimal RFC-4180 CSV parser supporting quoted fields, embedded commas, and escaped `""`.
     */
    private fun parseCsvRows(raw: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < raw.length) {
            val ch = raw[i]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (i + 1 < raw.length && raw[i + 1] == '"') {
                            field.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        field.append(ch)
                    }
                }
                ch == '"' -> inQuotes = true
                ch == ',' -> {
                    currentRow += field.toString()
                    field.setLength(0)
                }
                ch == '\r' -> Unit
                ch == '\n' -> {
                    currentRow += field.toString()
                    field.setLength(0)
                    if (currentRow.any { it.isNotBlank() }) rows += currentRow.toList()
                    currentRow.clear()
                }
                else -> field.append(ch)
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow += field.toString()
            if (currentRow.any { it.isNotBlank() }) rows += currentRow.toList()
        }
        return rows
    }

    companion object {
        const val LIKED_PLAYLIST_ID = "liked_songs"
        const val LIKED_COLLECTION_URL = "https://open.spotify.com/collection/tracks"
    }
}

private fun JsonElement.asObj(): JsonObject? = this as? JsonObject
private fun JsonElement.asArr(): JsonArray? = this as? JsonArray
private fun JsonObject.str(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull
private fun JsonObject.long(key: String): Long? = this[key]?.jsonPrimitive?.longOrNull
