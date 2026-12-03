package com.audiofy.app.data.youtube

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeMusicInnerTubeTest {

    // Trimmed shape of a real music.youtube.com `next` response for playlistId=RDAMVM<id>
    private val response = """
    {"contents":{"singleColumnMusicWatchNextResultsRenderer":{"tabbedRenderer":{"watchNextTabbedResultsRenderer":{"tabs":[
      {"tabRenderer":{"content":{"musicQueueRenderer":{"content":{"playlistPanelRenderer":{"contents":[
        {"playlistPanelVideoRenderer":{"videoId":"SEEDSEED001","title":{"runs":[{"text":"Kesariya"}]},
          "longBylineText":{"runs":[{"text":"Arijit Singh"},{"text":" • "},{"text":"Brahmastra"},{"text":" • "},{"text":"2022"}]},
          "lengthText":{"runs":[{"text":"4:28"}]},
          "thumbnail":{"thumbnails":[{"url":"https://lh3/small"},{"url":"https://lh3/large"}]}}},
        {"playlistPanelVideoRenderer":{"videoId":"tumhiho0001","title":{"runs":[{"text":"Tum Hi Ho"}]},
          "longBylineText":{"runs":[{"text":"Arijit Singh"},{"text":" & "},{"text":"Mithoon"},{"text":" • "},{"text":"Aashiqui 2"}]},
          "lengthText":{"simpleText":"4:22"},
          "thumbnail":{"thumbnails":[{"url":"https://lh3/tum"}]}}},
        {"automixPreviewVideoRenderer":{"content":{"automixPlaylistVideoRenderer":{}}}},
        {"playlistPanelVideoRenderer":{"videoId":"bad"}},
        {"playlistPanelVideoRenderer":{"videoId":"raatan00001","title":{"runs":[{"text":"Raataan Lambiyan"}]},
          "shortBylineText":{"runs":[{"text":"Jubin Nautiyal"}]},
          "lengthText":{"runs":[{"text":"1:02:03"}]}}}
      ]}}}}}}
    ]}}}}}
    """.trimIndent()

    @Test
    fun `parses every radio song with artist, length and best thumbnail`() {
        val tracks = YouTubeMusicInnerTube.parseRadio(Json.parseToJsonElement(response))
        assertEquals(listOf("SEEDSEED001", "tumhiho0001", "raatan00001"), tracks.map { it.videoId })
        val tum = tracks[1]
        assertEquals("Tum Hi Ho", tum.title)
        assertEquals("Arijit Singh & Mithoon", tum.artist)
        assertEquals(262_000L, tum.durationMs)
        assertEquals("https://lh3/large", tracks[0].thumbnailUrl)
        assertEquals("Jubin Nautiyal", tracks[2].artist)
        assertEquals(3_723_000L, tracks[2].durationMs)
    }

    @Test
    fun `unknown or malformed lengths are zero`() {
        assertEquals(0L, YouTubeMusicInnerTube.parseLength(""))
        assertEquals(0L, YouTubeMusicInnerTube.parseLength("LIVE"))
        assertEquals(45_000L, YouTubeMusicInnerTube.parseLength("0:45"))
    }

    @Test
    fun `empty or unrelated json yields nothing`() {
        assertTrue(YouTubeMusicInnerTube.parseRadio(Json.parseToJsonElement("""{"error":{"code":400}}""")).isEmpty())
    }
}
