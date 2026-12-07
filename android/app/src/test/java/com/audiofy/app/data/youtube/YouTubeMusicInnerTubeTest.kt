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

    // Trimmed `search` response with the Artists filter: an artist row links to an artist page
    private val artistSearch = """
    {"contents":{"tabbedSearchResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
      {"musicShelfRenderer":{"contents":[
        {"musicResponsiveListItemRenderer":{
          "thumbnail":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
            {"url":"https://lh3.googleusercontent.com/abc=w60-h60-p-l90-rj","width":60},
            {"url":"https://lh3.googleusercontent.com/abc=w120-h120-p-l90-rj","width":120}]}}},
          "flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"The Weeknd"}]}}}],
          "navigationEndpoint":{"browseEndpoint":{"browseId":"UC0WP5P-ufpRfjbNrmOWwLBQ",
            "browseEndpointContextSupportedConfigs":{"browseEndpointContextMusicConfig":{"pageType":"MUSIC_PAGE_TYPE_ARTIST"}}}}}}
      ]}}
    ]}}}}]}}}
    """.trimIndent()

    @Test
    fun `finds the first artist photo and asks for a bigger size`() {
        val url = YouTubeMusicInnerTube.parseArtistImage(Json.parseToJsonElement(artistSearch), sizePx = 400)
        assertEquals("https://lh3.googleusercontent.com/abc=w400-h400-p-l90-rj", url)
    }

    @Test
    fun `song rows or empty responses give no artist photo`() {
        val songOnly = artistSearch.replace("MUSIC_PAGE_TYPE_ARTIST", "MUSIC_PAGE_TYPE_ALBUM")
        assertEquals(null, YouTubeMusicInnerTube.parseArtistImage(Json.parseToJsonElement(songOnly)))
        assertEquals(null, YouTubeMusicInnerTube.parseArtistImage(Json.parseToJsonElement("""{"error":{"code":400}}""")))
    }

    @Test
    fun `thumbnail urls are resized by suffix`() {
        assertEquals("https://yt3.ggpht.com/x=s400", YouTubeMusicInnerTube.resizeThumb("https://yt3.ggpht.com/x=s88-c-k-c0x00ffffff-no-rj", 400))
        assertEquals("https://i.ytimg.com/vi/a/hq.jpg", YouTubeMusicInnerTube.resizeThumb("https://i.ytimg.com/vi/a/hq.jpg", 400))
    }

    @Test
    fun `search suggestions come back in order, song cards ignored`() {
        // Trimmed shape of a music/get_search_suggestions response for input "peo"
        val root = Json.parseToJsonElement(
            """
            {"contents":[
              {"searchSuggestionsSectionRenderer":{"contents":[
                {"searchSuggestionRenderer":{"suggestion":{"runs":[{"text":"peo","bold":true},{"text":"ple"}]},
                  "navigationEndpoint":{"searchEndpoint":{"query":"people"}}}},
                {"searchSuggestionRenderer":{"suggestion":{"runs":[{"text":"peo","bold":true},{"text":"ple libianca"}]},
                  "navigationEndpoint":{"searchEndpoint":{"query":"people libianca"}}}},
                {"searchSuggestionRenderer":{"suggestion":{"runs":[{"text":"peo","bold":true},{"text":"ples"}]}}},
                {"searchSuggestionRenderer":{"suggestion":{"runs":[{"text":"People"}]},
                  "navigationEndpoint":{"searchEndpoint":{"query":"People"}}}}
              ]}},
              {"searchSuggestionsSectionRenderer":{"contents":[
                {"musicResponsiveListItemRenderer":{"flexColumns":[{"text":{"runs":[{"text":"People"}]}}]}}
              ]}}
            ]}
            """.trimIndent()
        )
        assertEquals(listOf("people", "people libianca", "peoples"), YouTubeMusicInnerTube.parseSuggestions(root))
    }

    @Test
    fun `official audio and videos are flagged, user uploads are not`() {
        val root = Json.parseToJsonElement(
            """
            {"contents":[
              {"playlistPanelVideoRenderer":{"videoId":"official001","title":{"runs":[{"text":"Kesariya"}]},
                "shortBylineText":{"runs":[{"text":"Arijit Singh"}]},
                "navigationEndpoint":{"watchEndpoint":{"videoId":"official001","watchEndpointMusicSupportedConfigs":
                  {"watchEndpointMusicConfig":{"musicVideoType":"MUSIC_VIDEO_TYPE_ATV"}}}}}},
              {"playlistPanelVideoRenderer":{"videoId":"usrupload01","title":{"runs":[{"text":"Kesariya Lofi"}]},
                "shortBylineText":{"runs":[{"text":"Some Fan"}]},
                "navigationEndpoint":{"watchEndpoint":{"videoId":"usrupload01","watchEndpointMusicSupportedConfigs":
                  {"watchEndpointMusicConfig":{"musicVideoType":"MUSIC_VIDEO_TYPE_UGC"}}}}}}
            ]}
            """.trimIndent()
        )
        val tracks = YouTubeMusicInnerTube.parseRadio(root)
        assertEquals(listOf(true, false), tracks.map { it.official })
    }
}
