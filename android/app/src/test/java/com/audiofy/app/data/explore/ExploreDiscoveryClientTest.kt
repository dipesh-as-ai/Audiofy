package com.audiofy.app.data.explore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExploreDiscoveryClientTest {

    @Test
    fun `parseKworbMostPlayed extracts artist title rank and compact stream badge`() {
        val sampleHtml = """
            <table>
              <tr><th class="text">Artist and Title</th><th>Streams</th><th>Daily</th></tr>
              <tr><td class="text"><div>The Weeknd - Blinding Lights</div></td><td>5,699,412,365</td><td>1,231,514</td></tr>
              <tr><td class="text"><div>Ed Sheeran - Shape of You</div></td><td>5,207,445,467</td><td>1,391,632</td></tr>
              <tr><td class="text"><div>Artist &amp; Co - Song &#39;Live&#39;</div></td><td>850,000,000</td><td>210,000</td></tr>
            </table>
        """.trimIndent()

        val parsed = ExploreDiscoveryClient.parseKworbMostPlayed(sampleHtml, limit = 10)
        assertEquals(3, parsed.size)
        assertEquals(1, parsed[0].rank)
        assertEquals("Blinding Lights", parsed[0].title)
        assertEquals("The Weeknd", parsed[0].artist)
        assertEquals("5.70B plays", parsed[0].badgeLabel)

        assertEquals(3, parsed[2].rank)
        assertEquals("Song 'Live'", parsed[2].title)
        assertEquals("Artist & Co", parsed[2].artist)
        assertEquals("850M plays", parsed[2].badgeLabel)
    }

    @Test
    fun `parseBlogRss and extractBlogArtistAndTrack handle Stereogum and Pitchfork styles`() {
        val xml = """
            <rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/">
              <channel>
                <item>
                  <title>Double Virgo – “City Zen”</title>
                  <link>https://stereogum.com/2522115/double-virgo-city-zen/music/</link>
                  <pubDate>Fri, 28 Nov 2026 10:00:00 +0000</pubDate>
                  <media:content url="https://example.com/cityzen.jpg" />
                </item>
                <item>
                  <title>Pz’ Recruits Don Toliver for New Song “Subliminals”</title>
                  <link>https://pitchfork.com/story/pz-subliminals/</link>
                  <pubDate>Fri, 28 Nov 2026 09:00:00 +0000</pubDate>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val posts = ExploreDiscoveryClient.parseBlogRss(xml, sourceName = "Stereogum", maxItems = 5)
        assertEquals(2, posts.size)

        assertEquals("Double Virgo", posts[0].artistName)
        assertEquals("City Zen", posts[0].trackTitle)
        assertEquals("https://example.com/cityzen.jpg", posts[0].coverUrl)

        assertEquals("Subliminals", posts[1].trackTitle)
        assertTrue(posts[1].artistName.contains("Pz"))
    }
}
