package com.audiofy.app.data.explore

import com.audiofy.app.data.importer.SpotifyEmbedClient
import com.audiofy.app.data.model.ChartAlbumItem
import com.audiofy.app.data.model.ChartArtistItem
import com.audiofy.app.data.model.ChartTrackItem
import com.audiofy.app.data.model.CuratedPlaylistCard
import com.audiofy.app.data.model.SpotifyChartsSnapshot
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
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SpotifyChartsClient @Inject constructor(
    private val httpClient: OkHttpClient,
    private val json: Json,
    private val spotifyEmbedClient: SpotifyEmbedClient
) {
    suspend fun fetchGlobalCharts(): SpotifyChartsSnapshot = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(CHARTS_URL)
            .header("User-Agent", SpotifyEmbedClient.DEFAULT_USER_AGENT)
            .build()

        val body = httpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Spotify Charts returned HTTP ${resp.code}")
            }
            resp.body?.string().orEmpty()
        }

        parseChartsPayload(body)
    }

    fun parseChartsPayload(rawJson: String): SpotifyChartsSnapshot {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val chartResponses = root["chartEntryViewResponses"]?.asArr().orEmpty()

        var chartDate = ""
        val tracks = mutableListOf<ChartTrackItem>()
        val albums = mutableListOf<ChartAlbumItem>()
        val artists = mutableListOf<ChartArtistItem>()

        for (chartObj in chartResponses.mapNotNull { it.asObj() }) {
            val displayChart = chartObj["displayChart"]?.asObj()
            if (chartDate.isBlank()) {
                chartDate = displayChart?.str("date").orEmpty()
            }
            val entityType = displayChart?.get("chartMetadata")?.asObj()?.str("entityType").orEmpty()
            val entries = chartObj["entries"]?.asArr().orEmpty()

            entries.forEachIndexed { idx, entryEl ->
                val entry = entryEl.asObj() ?: return@forEachIndexed
                val rank = entry["chartEntryData"]?.asObj()?.int("currentRank") ?: (idx + 1)

                when (entityType) {
                    "TRACK" -> {
                        val tm = entry["trackMetadata"]?.asObj() ?: return@forEachIndexed
                        val uri = tm.str("trackUri").orEmpty()
                        val trackId = uri.substringAfterLast(":")
                        val title = tm.str("trackName").orEmpty()
                        val artistNames = tm["artists"]?.asArr()
                            ?.mapNotNull { it.asObj()?.str("name") }
                            ?.filter { it.isNotBlank() }
                            ?.joinToString(", ")
                            .orEmpty()
                            .ifBlank { "Unknown Artist" }
                        val cover = tm.str("displayImageUri").orEmpty()
                        if (title.isNotBlank() && trackId.isNotBlank()) {
                            tracks += ChartTrackItem(
                                rank = rank,
                                trackId = trackId,
                                title = title,
                                artist = artistNames,
                                spotifyUri = uri,
                                spotifyUrl = "https://open.spotify.com/track/$trackId",
                                coverUrl = cover
                            )
                        }
                    }

                    "ALBUM" -> {
                        val am = entry["albumMetadata"]?.asObj() ?: return@forEachIndexed
                        val uri = am.str("albumUri").orEmpty()
                        val albumId = uri.substringAfterLast(":")
                        val title = am.str("albumName").orEmpty()
                        val artistNames = am["artists"]?.asArr()
                            ?.mapNotNull { it.asObj()?.str("name") }
                            ?.filter { it.isNotBlank() }
                            ?.joinToString(", ")
                            .orEmpty()
                            .ifBlank { "Various Artists" }
                        val cover = am.str("displayImageUri").orEmpty()
                        if (title.isNotBlank() && albumId.isNotBlank()) {
                            albums += ChartAlbumItem(
                                rank = rank,
                                albumId = albumId,
                                title = title,
                                artist = artistNames,
                                spotifyUri = uri,
                                spotifyUrl = "https://open.spotify.com/album/$albumId",
                                coverUrl = cover
                            )
                        }
                    }

                    "ARTIST" -> {
                        val arm = entry["artistMetadata"]?.asObj() ?: return@forEachIndexed
                        val uri = arm.str("artistUri").orEmpty()
                        val artistId = uri.substringAfterLast(":")
                        val name = arm.str("artistName").orEmpty()
                        val cover = arm.str("displayImageUri").orEmpty()
                        if (name.isNotBlank() && artistId.isNotBlank()) {
                            artists += ChartArtistItem(
                                rank = rank,
                                artistId = artistId,
                                name = name,
                                spotifyUri = uri,
                                spotifyUrl = "https://open.spotify.com/artist/$artistId",
                                coverUrl = cover
                            )
                        }
                    }
                }
            }
        }

        return SpotifyChartsSnapshot(
            chartDate = chartDate,
            topTracks = tracks,
            topAlbums = albums,
            topArtists = artists
        )
    }

    suspend fun fetchCuratedPlaylists(): List<CuratedPlaylistCard> = coroutineScope {
        val semaphore = Semaphore(4)
        CURATED_PRESETS.map { preset ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    runCatching {
                        val meta = spotifyEmbedClient.extractMetadata(
                            rawInput = preset.spotifyUrl,
                            enrichTrackCovers = false
                        )
                        preset.copy(
                            title = meta.title.ifBlank { preset.title },
                            coverUrl = meta.coverUrl,
                            trackCount = meta.tracks.size
                        )
                    }.getOrDefault(preset)
                }
            }
        }.awaitAll()
    }

    companion object {
        private const val CHARTS_URL = "https://charts-spotify-com-service.spotify.com/public/v0/charts"

        val CURATED_PRESETS = listOf(
            CuratedPlaylistCard(
                id = "37i9dQZEVXbMDoHDwVN2tF",
                title = "Top 50 - Global",
                subtitle = "Spotify Daily Chart",
                spotifyUrl = "https://open.spotify.com/playlist/37i9dQZEVXbMDoHDwVN2tF"
            ),
            CuratedPlaylistCard(
                id = "37i9dQZEVXbLZ52XmnySJg",
                title = "Top 50 - India",
                subtitle = "Spotify India Chart",
                spotifyUrl = "https://open.spotify.com/playlist/37i9dQZEVXbLZ52XmnySJg"
            ),
            CuratedPlaylistCard(
                id = "37i9dQZF1DX4JAvHpjipBk",
                title = "New Music Friday",
                subtitle = "Latest Weekly Releases",
                spotifyUrl = "https://open.spotify.com/playlist/37i9dQZF1DX4JAvHpjipBk"
            ),
            CuratedPlaylistCard(
                id = "37i9dQZF1DXcBWIGoYBM5M",
                title = "Today's Top Hits",
                subtitle = "Spotify Flagship Mix",
                spotifyUrl = "https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M"
            ),
            CuratedPlaylistCard(
                id = "37i9dQZF1DX0XUfTFmNBRM",
                title = "Hot Hits Hindi",
                subtitle = "Bollywood & Desi Pop",
                spotifyUrl = "https://open.spotify.com/playlist/37i9dQZF1DX0XUfTFmNBRM"
            ),
            CuratedPlaylistCard(
                id = "37i9dQZF1DX0XUsuxWHRQd",
                title = "RapCaviar",
                subtitle = "Hip-Hop & Rap",
                spotifyUrl = "https://open.spotify.com/playlist/37i9dQZF1DX0XUsuxWHRQd"
            ),
            CuratedPlaylistCard(
                id = "37i9dQZF1DWWQRwui0ExPn",
                title = "Lofi Beats",
                subtitle = "Chill & Focus",
                spotifyUrl = "https://open.spotify.com/playlist/37i9dQZF1DWWQRwui0ExPn"
            ),
            CuratedPlaylistCard(
                id = "37i9dQZF1DWWY64wDtewQt",
                title = "Phonk",
                subtitle = "Bass & Drift Phonk",
                spotifyUrl = "https://open.spotify.com/playlist/37i9dQZF1DWWY64wDtewQt"
            )
        )
    }
}

private fun JsonElement.asObj(): JsonObject? = this as? JsonObject
private fun JsonElement.asArr(): JsonArray? = this as? JsonArray
private fun JsonObject.str(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull
private fun JsonObject.int(key: String): Int? = this[key]?.jsonPrimitive?.intOrNull
