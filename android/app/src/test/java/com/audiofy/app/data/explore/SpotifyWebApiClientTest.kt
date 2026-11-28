package com.audiofy.app.data.explore

import com.audiofy.app.data.model.OnlineSearchSource
import com.audiofy.app.data.model.SpotifyEntityType
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyWebApiClientTest {

    private val client = SpotifyWebApiClient(
        httpClient = OkHttpClient(),
        json = Json { ignoreUnknownKeys = true; isLenient = true }
    )

    @Test
    fun `parseSearchResponse extracts tracks playlists and albums`() {
        val raw = """
            {
              "tracks": {
                "items": [
                  {
                    "id": "t1",
                    "name": "Starboy",
                    "duration_ms": 230000,
                    "artists": [{ "name": "The Weeknd" }, { "name": "Daft Punk" }],
                    "album": { "images": [{ "url": "https://i.scdn.co/t1.jpg" }] },
                    "external_urls": { "spotify": "https://open.spotify.com/track/t1" }
                  }
                ]
              },
              "playlists": {
                "items": [
                  {
                    "id": "p1",
                    "name": "Night Drive",
                    "owner": { "display_name": "Spotify" },
                    "tracks": { "total": 50 },
                    "images": [{ "url": "https://i.scdn.co/p1.jpg" }],
                    "external_urls": { "spotify": "https://open.spotify.com/playlist/p1" }
                  }
                ]
              },
              "albums": {
                "items": [
                  {
                    "id": "a1",
                    "name": "Starboy Album",
                    "artists": [{ "name": "The Weeknd" }],
                    "images": [{ "url": "https://i.scdn.co/a1.jpg" }],
                    "external_urls": { "spotify": "https://open.spotify.com/album/a1" }
                  }
                ]
              }
            }
        """.trimIndent()

        val res = client.parseSearchResponse(raw)
        assertEquals(OnlineSearchSource.SPOTIFY_API, res.source)
        assertEquals(1, res.tracks.size)
        assertEquals("Starboy", res.tracks[0].title)
        assertEquals("The Weeknd, Daft Punk", res.tracks[0].subtitle)
        assertEquals(SpotifyEntityType.TRACK, res.tracks[0].entityType)
        assertTrue(res.tracks[0].isSpotifyNative)

        assertEquals(1, res.playlists.size)
        assertEquals("Spotify • 50 tracks", res.playlists[0].subtitle)
        assertEquals(SpotifyEntityType.PLAYLIST, res.playlists[0].entityType)

        assertEquals(1, res.albums.size)
        assertEquals(SpotifyEntityType.ALBUM, res.albums[0].entityType)
    }
}
