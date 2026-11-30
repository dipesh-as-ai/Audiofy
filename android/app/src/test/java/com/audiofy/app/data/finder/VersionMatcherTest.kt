package com.audiofy.app.data.finder

import com.audiofy.app.data.model.OnlineSearchItem
import com.audiofy.app.data.model.OnlineSearchSource
import com.audiofy.app.data.model.SpotifyEntityType
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionMatcherTest {

    private fun item(title: String, channel: String, ms: Long = 0L) = OnlineSearchItem(
        id = "yt_${title.hashCode()}", title = title, subtitle = channel, coverUrl = "",
        entityType = SpotifyEntityType.TRACK, durationMs = ms, sourceUrl = "https://youtu.be/x",
        isSpotifyNative = false, source = OnlineSearchSource.CATALOG_FALLBACK
    )

    @Test
    fun `remix fingerprint picks the remix upload, original picks the original`() {
        val candidates = listOf(
            item("Roses", "SAINt JHN - Topic"),
            item("Roses (Imanbek Remix)", "SAINt JHN - Topic"),
            item("Roses (Imanbek Remix) [Slowed + Reverb]", "lofi vibes")
        )
        val remix = VersionMatcher.rank(IdentifiedSong("Roses (Imanbek Remix)", "SAINt JHN"), candidates)
        assertEquals("Roses (Imanbek Remix)", remix.first().item.title)
        val original = VersionMatcher.rank(IdentifiedSong("Roses", "SAINt JHN"), candidates)
        assertEquals("Roses", original.first().item.title)
        assertTrue(original.first().score >= VersionMatcher.EXACT_THRESHOLD)
    }

    @Test
    fun `slowed and sped up versions must agree`() {
        val candidates = listOf(item("Infected", "Sickick - Topic"), item("Infected (Slowed + Reverb)", "Sickick"))
        val slowed = VersionMatcher.rank(IdentifiedSong("Infected (Slowed + Reverb)", "Sickick"), candidates)
        assertEquals("Infected (Slowed + Reverb)", slowed.first().item.title)
    }

    @Test
    fun `covers karaoke and reactions lose to the real song`() {
        val candidates = listOf(
            item("Believer (Karaoke Version)", "Sing King"),
            item("Believer - Piano Cover", "Pianist"),
            item("Imagine Dragons - Believer REACTION", "Reacts"),
            item("Believer", "Imagine Dragons - Topic")
        )
        val ranked = VersionMatcher.rank(IdentifiedSong("Believer", "Imagine Dragons"), candidates)
        assertEquals("Believer", ranked.first().item.title)
    }

    @Test
    fun `featured artists and badges`() {
        val song = IdentifiedSong("Seven (feat. Latto) (Explicit Ver.)", "Jung Kook")
        assertTrue(VersionMatcher.badges(song).any { it.startsWith("feat. Latto") })
        assertEquals(listOf("Remix by Imanbek"), VersionMatcher.badges(IdentifiedSong("Roses (Imanbek Remix)", "SAINt JHN")))
        assertEquals(listOf("Original"), VersionMatcher.badges(IdentifiedSong("Believer", "Imagine Dragons")))
    }

    @Test
    fun `youtube music credit is read from the watch page response`() {
        val root = Json.parseToJsonElement(
            """{"engagementPanels":[{"videoAttributeViewModel":{"title":"Believer","subtitle":"Imagine Dragons","secondarySubtitle":{"content":"Evolve"}}}]}"""
        )
        val song = PlatformCredits.parseYouTubeMusicCredit(root)!!
        assertEquals("Believer", song.title)
        assertEquals("Imagine Dragons", song.artist)
        assertEquals("Evolve", song.album)
        assertNull(
            PlatformCredits.parseYouTubeMusicCredit(
                Json.parseToJsonElement("""{"a":{"videoAttributeViewModel":{"title":"original sound - dancer","subtitle":"x"}}}""")
            )
        )
    }

    @Test
    fun `instagram embed attribution and video url`() {
        val html = """<script>{"clips_music_attribution_info":{"artist_name":"Arijit Singh","song_name":"Kesariya","uses_original_audio":false,"should_mute_audio":false},"video_url":"https:\/\/scontent.cdninstagram.com\/v\/t50.mp4?a=1&b=2"}</script>"""
        val reel = PlatformCredits.parseInstagramEmbed(html)
        assertEquals("Kesariya", reel.credit?.title)
        assertEquals("Arijit Singh", reel.credit?.artist)
        assertEquals("https://scontent.cdninstagram.com/v/t50.mp4?a=1&b=2", reel.videoUrl)

        val original = PlatformCredits.parseInstagramEmbed(
            """{"clips_music_attribution_info":{"artist_name":"someone","song_name":"Original audio","uses_original_audio":true}}"""
        )
        assertNull(original.credit)
        assertEquals("DQx1abcXYZ", PlatformCredits.instagramShortcode("https://www.instagram.com/reel/DQx1abcXYZ/?igsh=abc"))
    }

    @Test
    fun `fingerprint windows cover start middle and end`() {
        assertEquals(listOf(0), SongFinder.windowStarts(16000 * 8))
        assertEquals(listOf(0, 160000, 320000), SongFinder.windowStarts(16000 * 30))
    }
}
