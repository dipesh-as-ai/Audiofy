package com.audiofy.app.data.explore

import com.audiofy.app.data.importer.SpotifyEmbedClient
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test

class SpotifyChartsClientTest {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val httpClient = OkHttpClient()
    private val chartsClient = SpotifyChartsClient(
        httpClient = httpClient,
        json = json,
        spotifyEmbedClient = SpotifyEmbedClient(httpClient, json)
    )

    @Test
    fun `parseChartsPayload parses tracks albums and artists`() {
        val payload = """
            {
              "chartEntryViewResponses": [
                {
                  "displayChart": {
                    "date": "2026-11-26",
                    "chartMetadata": { "entityType": "TRACK" }
                  },
                  "entries": [
                    {
                      "chartEntryData": { "currentRank": 1 },
                      "trackMetadata": {
                        "trackName": "Blinding Lights",
                        "trackUri": "spotify:track:0VjIjW4GlUZAMYd2vXMi3b",
                        "displayImageUri": "https://i.scdn.co/track.jpg",
                        "artists": [{ "name": "The Weeknd" }]
                      }
                    }
                  ]
                },
                {
                  "displayChart": {
                    "date": "2026-11-26",
                    "chartMetadata": { "entityType": "ALBUM" }
                  },
                  "entries": [
                    {
                      "chartEntryData": { "currentRank": 2 },
                      "albumMetadata": {
                        "albumName": "After Hours",
                        "albumUri": "spotify:album:4yP0hdKOZPNshxUOjY0cZj",
                        "displayImageUri": "https://i.scdn.co/album.jpg",
                        "artists": [{ "name": "The Weeknd" }]
                      }
                    }
                  ]
                },
                {
                  "displayChart": {
                    "date": "2026-11-26",
                    "chartMetadata": { "entityType": "ARTIST" }
                  },
                  "entries": [
                    {
                      "chartEntryData": { "currentRank": 1 },
                      "artistMetadata": {
                        "artistName": "Drake",
                        "artistUri": "spotify:artist:3TVXtAsR1Inumwj472S9r4",
                        "displayImageUri": "https://i.scdn.co/artist.jpg"
                      }
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val snapshot = chartsClient.parseChartsPayload(payload)

        assertEquals("2026-11-26", snapshot.chartDate)
        assertEquals(1, snapshot.topTracks.size)
        assertEquals("Blinding Lights", snapshot.topTracks[0].title)
        assertEquals("The Weeknd", snapshot.topTracks[0].artist)
        assertEquals("https://open.spotify.com/track/0VjIjW4GlUZAMYd2vXMi3b", snapshot.topTracks[0].spotifyUrl)

        assertEquals(1, snapshot.topAlbums.size)
        assertEquals(2, snapshot.topAlbums[0].rank)
        assertEquals("After Hours", snapshot.topAlbums[0].title)

        assertEquals(1, snapshot.topArtists.size)
        assertEquals("Drake", snapshot.topArtists[0].name)
    }

    @Test
    fun `curated presets exclude deprecated empty Viral 50 embed id`() {
        val ids = SpotifyChartsClient.CURATED_PRESETS.map { it.id }
        org.junit.Assert.assertFalse(ids.contains("37i9dQZEVXbLiRSasKsNU9"))
        org.junit.Assert.assertTrue(ids.contains("37i9dQZF1DX4JAvHpjipBk"))
    }
}
