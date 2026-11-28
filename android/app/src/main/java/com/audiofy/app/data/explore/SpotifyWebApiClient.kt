package com.audiofy.app.data.explore

import com.audiofy.app.data.importer.SpotifyEmbedClient
import com.audiofy.app.data.model.OnlineSearchItem
import com.audiofy.app.data.model.OnlineSearchResults
import com.audiofy.app.data.model.OnlineSearchSource
import com.audiofy.app.data.model.SpotifyEntityType
import com.audiofy.app.data.model.SpotifyMetadata
import com.audiofy.app.data.model.SpotifyTrackMeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SpotifyWebApiClient @Inject constructor(
    private val httpClient: OkHttpClient,
    private val json: Json
) {
    private var cachedToken: String? = null
    private var cachedCredentialsKey: String? = null
    private var tokenExpiresAtMs: Long = 0L

    suspend fun search(
        query: String,
        clientId: String,
        clientSecret: String,
        limit: Int = 15
    ): OnlineSearchResults = withContext(Dispatchers.IO) {
        val token = getAccessToken(clientId.trim(), clientSecret.trim())
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val url = "https://api.spotify.com/v1/search?q=$encoded&type=track,playlist,album&limit=$limit"

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .build()

        val body = httpClient.newCall(request).execute().use { resp ->
            if (resp.code == 401) {
                cachedToken = null
            }
            if (!resp.isSuccessful) {
                throw IllegalStateException("Spotify API search failed (HTTP ${resp.code})")
            }
            resp.body?.string().orEmpty()
        }

        parseSearchResponse(body)
    }

    fun parseSearchResponse(rawJson: String): OnlineSearchResults {
        val root = json.parseToJsonElement(rawJson).jsonObject

        val tracks = root["tracks"]?.asObj()?.get("items")?.asArr().orEmpty().mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val id = obj.str("id").orEmpty()
            val name = obj.str("name").orEmpty()
            if (id.isBlank() || name.isBlank()) return@mapNotNull null

            val artists = obj["artists"]?.asArr()
                ?.mapNotNull { it.asObj()?.str("name") }
                ?.filter { it.isNotBlank() }
                ?.joinToString(", ")
                .orEmpty()
                .ifBlank { "Unknown Artist" }

            val cover = obj["album"]?.asObj()?.get("images")?.asArr()
                ?.firstOrNull()?.asObj()?.str("url").orEmpty()

            val durationMs = obj.long("duration_ms") ?: 0L
            val externalUrl = obj["external_urls"]?.asObj()?.str("spotify")
                ?: "https://open.spotify.com/track/$id"

            OnlineSearchItem(
                id = id,
                title = name,
                subtitle = artists,
                coverUrl = cover,
                entityType = SpotifyEntityType.TRACK,
                durationMs = durationMs,
                sourceUrl = externalUrl,
                isSpotifyNative = true,
                source = OnlineSearchSource.SPOTIFY_API
            )
        }

        val playlists = root["playlists"]?.asObj()?.get("items")?.asArr().orEmpty().mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val id = obj.str("id").orEmpty()
            val name = obj.str("name").orEmpty()
            if (id.isBlank() || name.isBlank()) return@mapNotNull null

            val owner = obj["owner"]?.asObj()?.str("display_name").orEmpty().ifBlank { "Spotify" }
            val total = obj["tracks"]?.asObj()?.long("total") ?: 0L
            val cover = obj["images"]?.asArr()?.firstOrNull()?.asObj()?.str("url").orEmpty()
            val externalUrl = obj["external_urls"]?.asObj()?.str("spotify")
                ?: "https://open.spotify.com/playlist/$id"

            OnlineSearchItem(
                id = id,
                title = name,
                subtitle = if (total > 0) "$owner • $total tracks" else owner,
                coverUrl = cover,
                entityType = SpotifyEntityType.PLAYLIST,
                sourceUrl = externalUrl,
                isSpotifyNative = true,
                source = OnlineSearchSource.SPOTIFY_API
            )
        }

        val albums = root["albums"]?.asObj()?.get("items")?.asArr().orEmpty().mapNotNull { el ->
            val obj = el.asObj() ?: return@mapNotNull null
            val id = obj.str("id").orEmpty()
            val name = obj.str("name").orEmpty()
            if (id.isBlank() || name.isBlank()) return@mapNotNull null

            val artists = obj["artists"]?.asArr()
                ?.mapNotNull { it.asObj()?.str("name") }
                ?.filter { it.isNotBlank() }
                ?.joinToString(", ")
                .orEmpty()
                .ifBlank { "Album" }
            val cover = obj["images"]?.asArr()?.firstOrNull()?.asObj()?.str("url").orEmpty()
            val externalUrl = obj["external_urls"]?.asObj()?.str("spotify")
                ?: "https://open.spotify.com/album/$id"

            OnlineSearchItem(
                id = id,
                title = name,
                subtitle = artists,
                coverUrl = cover,
                entityType = SpotifyEntityType.ALBUM,
                sourceUrl = externalUrl,
                isSpotifyNative = true,
                source = OnlineSearchSource.SPOTIFY_API
            )
        }

        return OnlineSearchResults(
            tracks = tracks,
            playlists = playlists,
            albums = albums,
            source = OnlineSearchSource.SPOTIFY_API
        )
    }

    private fun getAccessToken(clientId: String, clientSecret: String): String {
        val credKey = "$clientId:$clientSecret"
        val now = System.currentTimeMillis()
        if (cachedToken != null && cachedCredentialsKey == credKey && now < tokenExpiresAtMs - 30_000L) {
            return cachedToken!!
        }

        val basicAuth = Base64.getEncoder().encodeToString(credKey.toByteArray(Charsets.UTF_8))
        val body = FormBody.Builder()
            .add("grant_type", "client_credentials")
            .build()

        val req = Request.Builder()
            .url("https://accounts.spotify.com/api/token")
            .header("Authorization", "Basic $basicAuth")
            .post(body)
            .build()

        val respJson = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Spotify auth failed (HTTP ${resp.code}). Check Client ID & Secret.")
            }
            resp.body?.string().orEmpty()
        }

        val obj = json.parseToJsonElement(respJson).jsonObject
        val token = obj.str("access_token")
            ?: throw IllegalStateException("Missing access_token in Spotify auth response.")
        val expiresInSec = obj.long("expires_in") ?: 3600L

        cachedToken = token
        cachedCredentialsKey = credKey
        tokenExpiresAtMs = now + expiresInSec * 1000L
        return token
    }

    suspend fun fetchCollectionMetadata(
        entityType: SpotifyEntityType,
        entityId: String,
        originalUrl: String,
        clientId: String,
        clientSecret: String
    ): SpotifyMetadata = withContext(Dispatchers.IO) {
        val token = getAccessToken(clientId.trim(), clientSecret.trim())
        val endpoint = when (entityType) {
            SpotifyEntityType.PLAYLIST -> "https://api.spotify.com/v1/playlists/$entityId"
            SpotifyEntityType.ALBUM -> "https://api.spotify.com/v1/albums/$entityId"
            SpotifyEntityType.TRACK -> "https://api.spotify.com/v1/tracks/$entityId"
            SpotifyEntityType.ARTIST -> "https://api.spotify.com/v1/artists/$entityId/top-tracks?market=US"
        }
        val req = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $token")
            .build()

        val body = httpClient.newCall(req).execute().use { resp ->
            if (resp.code == 401) cachedToken = null
            if (!resp.isSuccessful) {
                throw IllegalStateException("Spotify Web API returned HTTP ${resp.code}")
            }
            resp.body?.string().orEmpty()
        }

        val obj = json.parseToJsonElement(body).jsonObject
        when (entityType) {
            SpotifyEntityType.PLAYLIST -> {
                val title = obj.str("name").orEmpty().ifBlank { "Spotify Playlist" }
                val owner = obj["owner"]?.asObj()?.str("display_name").orEmpty()
                val cover = obj["images"]?.asArr()?.firstOrNull()?.asObj()?.str("url").orEmpty()
                val items = obj["tracks"]?.asObj()?.get("items")?.asArr().orEmpty()
                val tracks = items.mapIndexedNotNull { idx, itemEl ->
                    val tObj = itemEl.asObj()?.get("track")?.asObj() ?: return@mapIndexedNotNull null
                    parseApiTrack(tObj, idx + 1, fallbackCover = cover)
                }
                SpotifyMetadata(
                    type = SpotifyEntityType.PLAYLIST,
                    id = entityId,
                    title = title,
                    subtitle = owner,
                    coverUrl = cover,
                    tracks = tracks,
                    originalUrl = originalUrl,
                    mayBeCappedAt100 = items.size >= 100
                )
            }
            SpotifyEntityType.ALBUM -> {
                val title = obj.str("name").orEmpty().ifBlank { "Spotify Album" }
                val artistNames = obj["artists"]?.asArr()
                    ?.mapNotNull { it.asObj()?.str("name") }?.joinToString(", ").orEmpty()
                val cover = obj["images"]?.asArr()?.firstOrNull()?.asObj()?.str("url").orEmpty()
                val items = obj["tracks"]?.asObj()?.get("items")?.asArr().orEmpty()
                val tracks = items.mapIndexedNotNull { idx, itemEl ->
                    val tObj = itemEl.asObj() ?: return@mapIndexedNotNull null
                    parseApiTrack(tObj, idx + 1, fallbackCover = cover)
                }
                SpotifyMetadata(
                    type = SpotifyEntityType.ALBUM,
                    id = entityId,
                    title = title,
                    subtitle = artistNames,
                    coverUrl = cover,
                    tracks = tracks,
                    originalUrl = originalUrl
                )
            }
            SpotifyEntityType.TRACK -> {
                val track = parseApiTrack(obj, 1, fallbackCover = "")
                    ?: throw IllegalStateException("Track metadata missing")
                SpotifyMetadata(
                    type = SpotifyEntityType.TRACK,
                    id = entityId,
                    title = track.title,
                    subtitle = track.artist,
                    coverUrl = track.coverUrl,
                    tracks = listOf(track),
                    originalUrl = originalUrl
                )
            }
            SpotifyEntityType.ARTIST -> {
                val rawTracks = obj["tracks"]?.asArr().orEmpty()
                val tracks = rawTracks.mapIndexedNotNull { idx, itemEl ->
                    val tObj = itemEl.asObj() ?: return@mapIndexedNotNull null
                    parseApiTrack(tObj, idx + 1, fallbackCover = "")
                }
                SpotifyMetadata(
                    type = SpotifyEntityType.ARTIST,
                    id = entityId,
                    title = tracks.firstOrNull()?.artist ?: "Artist Top Tracks",
                    subtitle = "Top Tracks",
                    coverUrl = tracks.firstOrNull()?.coverUrl.orEmpty(),
                    tracks = tracks,
                    originalUrl = originalUrl
                )
            }
        }
    }

    private fun parseApiTrack(obj: JsonObject, index: Int, fallbackCover: String): SpotifyTrackMeta? {
        val id = obj.str("id").orEmpty()
        val name = obj.str("name").orEmpty()
        if (name.isBlank()) return null
        val artists = obj["artists"]?.asArr()
            ?.mapNotNull { it.asObj()?.str("name") }
            ?.filter { it.isNotBlank() }
            ?.joinToString(", ")
            .orEmpty()
            .ifBlank { "Unknown Artist" }
        val albumCover = obj["album"]?.asObj()?.get("images")?.asArr()
            ?.firstOrNull()?.asObj()?.str("url").orEmpty()
            .ifBlank { fallbackCover }
        val durationMs = obj.long("duration_ms") ?: 0L
        val previewUrl = obj.str("preview_url").orEmpty()
        val trackUrl = if (id.isNotBlank()) "https://open.spotify.com/track/$id" else ""
        val uri = if (id.isNotBlank()) "spotify:track:$id" else ""
        return SpotifyTrackMeta(
            index = index,
            title = name,
            artist = artists,
            durationMs = durationMs,
            durationStr = SpotifyEmbedClient.formatDuration(durationMs),
            uri = uri,
            trackId = id,
            trackUrl = trackUrl,
            previewUrl = previewUrl,
            coverUrl = albumCover
        )
    }
}

private fun JsonElement.asObj(): JsonObject? = this as? JsonObject
private fun JsonElement.asArr(): JsonArray? = this as? JsonArray
private fun JsonObject.str(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull
private fun JsonObject.long(key: String): Long? = this[key]?.jsonPrimitive?.longOrNull
