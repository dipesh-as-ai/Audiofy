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
    fun `instagram embed with real nested escaping gives clean video url, credit and caption`() {
        val html = javaClass.classLoader!!.getResource("instagram/embed_fixture.html")!!.readText()
        val reel = PlatformCredits.parseInstagramEmbed(html)
        assertEquals(
            "https://cdn.example.net/o1/v/t16/clip.mp4?_nc_cat=106&efg=eyJ2%3D%3D&ccb=17-1&oe=6B1019F6",
            reel.videoUrl
        )
        assertEquals("Test Song (Club Remix)", reel.credit?.title)
        assertEquals("Test Artist", reel.credit?.artist)
        assertEquals(false, reel.originalAudio)
        assertEquals("Evening jam & friends 🎶 #kesariya #reels #viral @friend", reel.caption)
        assertEquals("Evening jam friends kesariya", CaptionQuery.from(reel.caption))
    }

    @Test
    fun `instagram original audio in escaped form is not a credit`() {
        val reel = PlatformCredits.parseInstagramEmbed(
            """x clips_music_attribution_info\":{\"artist_name\":\"g20.amg\",\"song_name\":\"Original audio\",\"uses_original_audio\":true} y"""
        )
        assertNull(reel.credit)
        assertTrue(reel.originalAudio)
        assertNull(reel.videoUrl)
    }

    @Test
    fun `escaped quotes inside a credited song name survive`() {
        val plain = PlatformCredits.parseInstagramEmbed(
            """{"clips_music_attribution_info":{"artist_name":"A \"B\" C","song_name":"Song \"Remix\" \\ Edit","uses_original_audio":false}}"""
        )
        assertEquals("Song \"Remix\" \\ Edit", plain.credit?.title)
        assertEquals("A \"B\" C", plain.credit?.artist)

        // Same object escaped one level deeper (as embedded in a JS string)
        val nested = PlatformCredits.parseInstagramEmbed(
            """x clips_music_attribution_info\":{\"artist_name\":\"Duo\",\"song_name\":\"Song \\\"Remix\\\"\",\"uses_original_audio\":false} y"""
        )
        assertEquals("Song \"Remix\"", nested.credit?.title)
        assertEquals("Duo", nested.credit?.artist)
    }

    @Test
    fun `instagram app share links are not mistaken for a shortcode`() {
        assertNull(PlatformCredits.instagramShortcode("https://www.instagram.com/share/reel/BAxYz123/"))
        assertNull(PlatformCredits.instagramShortcode("https://www.instagram.com/share/p/BAxYz123/"))
        assertEquals("C1abc", PlatformCredits.instagramShortcode("https://www.instagram.com/someuser/reel/C1abc/"))
        assertEquals("C2xyz", PlatformCredits.instagramShortcode("https://instagram.com/p/C2xyz"))
    }

    @Test
    fun `deep unescape peels several levels`() {
        assertEquals("https://a.b/c?x=%3D", PlatformCredits.deepUnescape("""https:\\\/\\\/a.b\\\/c?x=\\u00253D"""))
        assertEquals("plain", PlatformCredits.deepUnescape("plain"))
    }

    @Test
    fun `caption query drops links, mentions, emoji and generic tags`() {
        assertEquals("Kesariya Baalam live jaisalmer", CaptionQuery.from("Kesariya Baalam live 🎶🔥 @folkband #jaisalmer #reels #viral https://x.y/z"))
        assertNull(CaptionQuery.from("#reels #viral #fyp 🔥"))
        assertNull(CaptionQuery.from(null))
    }

    @Test
    fun `fingerprint windows start in the middle and stay within six requests`() {
        assertEquals(listOf(0), SongFinder.windowStarts(16000 * 8))
        // 30 s clip, 12 s windows: middle, start, end, then 6 s steps
        assertEquals(listOf(144000, 0, 288000, 96000, 192000), SongFinder.windowStarts(16000 * 30))
        val long = SongFinder.windowStarts(16000 * 60)
        assertEquals(SongFinder.MAX_WINDOWS, long.size)
        assertTrue(long.all { it in 0..(16000 * 48) })
    }

    @Test
    fun `speed change scales length and keeps samples in range`() {
        val pcm = ShortArray(16000) { (it % 200 - 100).toShort() }
        assertEquals(18823, SongFinder.changeSpeed(pcm, 0.85).size)
        assertEquals(13559, SongFinder.changeSpeed(pcm, 1.18).size)
        assertEquals(pcm.toList(), SongFinder.changeSpeed(pcm, 1.0).toList())
    }
}
