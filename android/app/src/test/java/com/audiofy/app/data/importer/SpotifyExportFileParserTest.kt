package com.audiofy.app.data.importer

import com.audiofy.app.data.model.SpotifyEntityType
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class SpotifyExportFileParserTest {

    private val parser = SpotifyExportFileParser(Json { ignoreUnknownKeys = true; isLenient = true })

    @Test
    fun `parseExportContent parses Spotify YourLibrary json`() {
        val raw = """
            {
              "tracks": [
                {
                  "artist": "The Weeknd",
                  "album": "After Hours",
                  "track": "Blinding Lights",
                  "uri": "spotify:track:0VjIjW4GlUZAMYd2vXMi3b"
                },
                {
                  "artist": "M83",
                  "album": "Hurry Up, We're Dreaming",
                  "track": "Midnight City",
                  "uri": "spotify:track:6GyFP1nfCDB8lbD2bG0Hq9"
                },
                {
                  "artist": "The Weeknd",
                  "album": "After Hours",
                  "track": "Blinding Lights",
                  "uri": "spotify:track:0VjIjW4GlUZAMYd2vXMi3b"
                }
              ]
            }
        """.trimIndent()

        val meta = parser.parseExportContent(raw)
        assertEquals(SpotifyEntityType.PLAYLIST, meta.type)
        assertEquals(SpotifyExportFileParser.LIKED_PLAYLIST_ID, meta.id)
        assertEquals("Spotify Liked Songs", meta.title)
        assertEquals(2, meta.tracks.size)
        assertEquals("0VjIjW4GlUZAMYd2vXMi3b", meta.tracks[0].trackId)
        assertEquals("https://open.spotify.com/track/6GyFP1nfCDB8lbD2bG0Hq9", meta.tracks[1].trackUrl)
    }

    @Test
    fun `parseExportContent parses Exportify csv with quoted commas`() {
        val csv = """
            Track URI,Track Name,Artist Name(s),Album Name,Duration (ms)
            spotify:track:111,"Song, With Comma","Artist One; Artist Two",My Album,185000
            spotify:track:222,Simple Track,"Quoted ""Alias"" Artist",Second Album,240000
        """.trimIndent()

        val meta = parser.parseExportContent(csv)
        assertEquals(2, meta.tracks.size)
        assertEquals("Song, With Comma", meta.tracks[0].title)
        assertEquals("Artist One, Artist Two", meta.tracks[0].artist)
        assertEquals("3:05", meta.tracks[0].durationStr)
        assertEquals("""Quoted "Alias" Artist""", meta.tracks[1].artist)
        assertEquals("222", meta.tracks[1].trackId)
    }

    @Test
    fun `parseExportContent parses WebView extracted track array`() {
        val webJson = """
            [
              {"id":"abc123","title":"Somebody I'm Not","artist":"Martin Jensen, Bjørnskov","durationMs":167000,"coverUrl":"https://i.scdn.co/cover.jpg"}
            ]
        """.trimIndent()

        val meta = parser.parseExportContent(webJson)
        assertEquals(1, meta.tracks.size)
        assertEquals("abc123", meta.tracks[0].trackId)
        assertEquals("2:47", meta.tracks[0].durationStr)
        assertEquals("https://i.scdn.co/cover.jpg", meta.coverUrl)
    }
}
