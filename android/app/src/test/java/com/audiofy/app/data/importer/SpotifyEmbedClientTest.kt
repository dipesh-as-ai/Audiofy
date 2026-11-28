package com.audiofy.app.data.importer

import com.audiofy.app.data.model.SpotifyEntityType
import com.audiofy.app.data.storage.MediaStoreWriter
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyEmbedClientTest {

    private val client = SpotifyEmbedClient(
        httpClient = OkHttpClient(),
        json = Json { ignoreUnknownKeys = true; isLenient = true }
    )

    @Test
    fun `extractFirstSpotifyToken handles share text and intl links`() {
        val shared = "Check out this playlist! https://open.spotify.com/intl-hi/playlist/4HBAjSJ6l7gbrshF2dYUwe?si=abc123"
        assertTrue(SpotifyEmbedClient.isSpotifyUrl(shared))
        assertEquals(
            "https://open.spotify.com/playlist/4HBAjSJ6l7gbrshF2dYUwe",
            SpotifyEmbedClient.extractFirstSpotifyToken(shared)
        )
    }

    @Test
    fun `parseSpotifyUrl parses track album playlist and uri`() {
        assertEquals(
            SpotifyEntityType.PLAYLIST to "4HBAjSJ6l7gbrshF2dYUwe",
            SpotifyEmbedClient.parseSpotifyUrl("https://open.spotify.com/playlist/4HBAjSJ6l7gbrshF2dYUwe")
        )
        assertEquals(
            SpotifyEntityType.TRACK to "0M55V4n7l0ULeYP64IcjX7",
            SpotifyEmbedClient.parseSpotifyUrl("spotify:track:0M55V4n7l0ULeYP64IcjX7")
        )
        assertEquals(
            SpotifyEntityType.ALBUM to "12345ABC",
            SpotifyEmbedClient.parseSpotifyUrl("https://open.spotify.com/album/12345ABC")
        )
        assertNull(SpotifyEmbedClient.parseSpotifyUrl("https://example.com/music"))
        assertFalse(SpotifyEmbedClient.isSpotifyUrl("not a link"))
    }

    @Test
    fun `parseNextDataPayload extracts playlist metadata and tracks`() = runTest {
        val sampleJson = """
            {
              "props": {
                "pageProps": {
                  "state": {
                    "data": {
                      "entity": {
                        "name": "Late Night Purple",
                        "subtitle": "Audiofy Mix",
                        "coverArt": {
                          "sources": [
                            {"url": "https://i.scdn.co/small.jpg", "width": 64},
                            {"url": "https://i.scdn.co/large.jpg", "width": 640}
                          ]
                        },
                        "trackList": [
                          {
                            "title": "Midnight City",
                            "subtitle": "M83",
                            "duration": 243000,
                            "uri": "spotify:track:6GyFP1nfCDB8lbD2bG0Hq9"
                          },
                          {
                            "title": "After Dark",
                            "subtitle": "Mr.Kitty",
                            "duration": 259000,
                            "uri": "spotify:track:2LKOHdMsL0K9KwcPRlJK2v"
                          }
                        ]
                      }
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val meta = client.parseNextDataPayload(
            nextDataJson = sampleJson,
            entityType = SpotifyEntityType.PLAYLIST,
            entityId = "4HBAjSJ6l7gbrshF2dYUwe",
            originalUrl = "https://open.spotify.com/playlist/4HBAjSJ6l7gbrshF2dYUwe",
            enrichTrackCovers = false
        )

        assertEquals("Late Night Purple", meta.title)
        assertEquals("https://i.scdn.co/large.jpg", meta.coverUrl)
        assertEquals(2, meta.tracks.size)
        assertEquals("Midnight City", meta.tracks[0].title)
        assertEquals("M83", meta.tracks[0].artist)
        assertEquals("4:03", meta.tracks[0].durationStr)
        assertEquals("6GyFP1nfCDB8lbD2bG0Hq9", meta.tracks[0].trackId)
        assertEquals("https://open.spotify.com/track/6GyFP1nfCDB8lbD2bG0Hq9", meta.tracks[0].trackUrl)
    }

    @Test
    fun `extractNextDataJson extracts script tag content`() {
        val html = """<html><body><script id="__NEXT_DATA__" type="application/json">{"ok":true}</script></body></html>"""
        val extracted = SpotifyEmbedClient.extractNextDataJson(html)
        assertNotNull(extracted)
        assertEquals("""{"ok":true}""", extracted)
    }

    @Test
    fun `cleanFilename strips invalid characters`() {
        assertEquals("Artist - Song Name", MediaStoreWriter.cleanFilename("""Artist / - Song: "Name"?"""))
    }
}
