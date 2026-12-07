package com.audiofy.app.data.recs

import com.audiofy.app.data.model.OnlineSearchItem
import com.audiofy.app.data.model.OnlineSearchSource
import com.audiofy.app.data.model.SpotifyEntityType
import com.audiofy.app.playback.RadioCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SongQualityTest {

    @Test
    fun `slop is caught`() {
        mapOf(
            "Kesariya Karaoke With Lyrics" to "karaoke",
            "Drake Type Beat - \"Nights\"" to "type beat",
            "Kesariya 1 Hour Loop" to "loop",
            "Kesariya (10 Hours)" to "loop",
            "Arijit Singh Jukebox | Best Of 2024" to "compilation",
            "Bollywood Nonstop Mashup 2025" to "compilation",
            "Reacting to Moonlight" to "not a song",
            "Moonlight Piano Tutorial" to "not a song",
            "Kesariya Ringtone" to "clip",
            "Kesariya whatsapp status" to "clip",
            "Kesariya #shorts" to "clip",
            "Song Name - Official Teaser" to "not a song",
            "Blinding Lights (AI Cover)" to "cover",
            "Moonlight (Slowed + Reverb)" to "re-upload"
        ).forEach { (title, reason) -> assertEquals(title, reason, SongQuality.junkReason(title, "Some Channel")) }
    }

    @Test
    fun `songs of a length no song has are junk, unknown length is fine`() {
        assertEquals("too short", SongQuality.junkReason("Song", "Artist", durationMs = 30_000))
        assertEquals("too long", SongQuality.junkReason("Song", "Artist", durationMs = 45 * 60_000L))
        assertEquals("short", SongQuality.junkReason("Song", "Artist", durationMs = 200_000, isShort = true))
        assertNull(SongQuality.junkReason("Song", "Artist", durationMs = 0))
        assertNull(SongQuality.junkReason("Song", "Artist", durationMs = 200_000))
    }

    @Test
    fun `real songs pass, even with tricky words in the title`() {
        listOf("Live Forever", "Cover Me Up", "Speed of Light", "Loop Ki Raat", "Hour Glass", "Kesariya (From \"Brahmastra\")")
            .forEach { assertNull(it, SongQuality.junkReason(it, "Artist", 200_000)) }
    }

    @Test
    fun `other versions allow covers and slowed takes, but never karaoke`() {
        assertNull(SongQuality.junkReason("Moonlight (Acoustic Cover)", "Fan", allowVersions = true))
        assertNull(SongQuality.junkReason("Moonlight (Slowed)", "Fan", allowVersions = true))
        assertEquals("karaoke", SongQuality.junkReason("Moonlight Karaoke", "Fan", allowVersions = true))
    }

    @Test
    fun `focus and lo-fi allow instrumentals`() {
        assertEquals("instrumental", SongQuality.junkReason("Interstellar Instrumental", "Hans Zimmer"))
        assertNull(SongQuality.junkReason("Interstellar Instrumental", "Hans Zimmer", allowInstrumental = true))
    }

    @Test
    fun `official audio and label channels score above an unknown channel`() {
        val official = SongQuality.qualityScore("Arijit Singh", 240_000, official = true, viewCount = 50_000_000)
        val label = SongQuality.qualityScore("T-Series", 240_000, viewCount = 10_000_000)
        val unknown = SongQuality.qualityScore("music lover 2007", 240_000)
        assertTrue(official > label)
        assertTrue(label > unknown)
        assertTrue(unknown < RecommendationRanker.NOVELTY_MIN_QUALITY)
        assertTrue(official >= RecommendationRanker.NOVELTY_MIN_QUALITY)
    }

    @Test
    fun `a search query asking for junk turns the filter off`() {
        assertTrue(SongQuality.queryWantsJunk("kesariya karaoke"))
        assertFalse(SongQuality.queryWantsJunk("kesariya"))
    }

    @Test
    fun `radio candidates are checked with their own flags`() {
        assertTrue(SongQuality.isJunk(RadioCandidate("vid00000001", "Song", "Artist", isShort = true)))
        assertFalse(SongQuality.isJunk(RadioCandidate("vid00000002", "Song", "Artist", durationMs = 200_000)))
    }

    // ---- New songs for you ----

    private val now = 1_800_000_000_000L
    private val day = 24L * 60 * 60 * 1000
    private var n = 0
    private fun item(title: String, channel: String, daysAgo: Long) = OnlineSearchItem(
        id = "yt_vid%07d".format(++n), title = title, subtitle = channel, coverUrl = "", entityType = SpotifyEntityType.TRACK,
        durationMs = 200_000, sourceUrl = "https://youtu.be/x", isSpotifyNative = false, source = OnlineSearchSource.CATALOG_FALLBACK,
        viewCount = 1_000_000, verified = true, uploadedAt = if (daysAgo < 0) 0L else now - daysAgo * day
    )

    @Test
    fun `new songs are recent, by the artist, real songs, newest first`() {
        val picked = NewSongsPicker.pick(
            "AP Dhillon",
            listOf(
                item("With You", "AP Dhillon", daysAgo = 400), // too old
                item("Old Money", "AP Dhillon", daysAgo = 20),
                item("AP Dhillon - Thodi Si Daaru", "Saga Music", daysAgo = 5),
                item("Brown Munde (Slowed + Reverb)", "Lofi Vibes", daysAgo = 2), // re-upload, not his channel
                item("Some Other Song", "Another Artist", daysAgo = 3), // not his
                item("Excuses Karaoke", "AP Dhillon", daysAgo = 1), // junk
                item("Unknown date", "AP Dhillon", daysAgo = -1) // no upload date
            ),
            now
        )
        assertEquals(listOf("AP Dhillon - Thodi Si Daaru", "Old Money"), picked.map { it.title })
    }
}
