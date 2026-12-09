package com.audiofy.app.data.lyrics

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsClientTest {

    @Test
    fun `parseLrc parses timestamps and multi-tag lines cleanly`() {
        val raw = """
            [00:17.83] I wanna be your vacuum cleaner
            [00:21.80] Breathin' in your dust
            [00:25.00][01:05.50] Chorus repeated line
            [00:46.21]
        """.trimIndent()

        val lines = LyricsClient.parseLrc(raw)
        assertEquals(4, lines.size)
        assertEquals(17_830L, lines[0].timeMs)
        assertEquals("I wanna be your vacuum cleaner", lines[0].text)
        assertEquals(21_800L, lines[1].timeMs)
        assertEquals(25_000L, lines[2].timeMs)
        assertEquals(65_500L, lines[3].timeMs)
        assertEquals("Chorus repeated line", lines[3].text)
    }

    @Test
    fun `findActiveLineIndex tracks current playback position`() {
        val lines = listOf(
            LrcLine(10_000L, "Line 1"),
            LrcLine(20_000L, "Line 2"),
            LrcLine(30_000L, "Line 3")
        )
        assertEquals(-1, LyricsClient.findActiveLineIndex(lines, 5_000L))
        assertEquals(0, LyricsClient.findActiveLineIndex(lines, 15_000L))
        assertEquals(1, LyricsClient.findActiveLineIndex(lines, 20_000L))
        assertEquals(2, LyricsClient.findActiveLineIndex(lines, 45_000L))
    }

    @Test
    fun `cleanQueryText strips noise suffixes for LRCLIB`() {
        assertEquals(
            "I Wanna Be Yours",
            LyricsClient.cleanQueryText("I Wanna Be Yours (Official Video)")
        )
        assertEquals(
            "Raya",
            LyricsClient.cleanQueryText("Raya - Slowed & Reverb")
        )
    }

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `stretches synced lyrics to fit a sped-up version`() {
        val lines = listOf(LrcLine(10_000, "a"), LrcLine(100_000, "b"))
        // Original 200 s, Nightcore 160 s -> timings shrink by 0.8
        val scaled = LyricsClient.scaleToDuration(lines, 200_000, 160_000, speedVariant = true)
        assertEquals(listOf(8_000L, 80_000L), scaled.map { it.timeMs })
        // Not a sped-up upload (a video with an intro, a radio edit): timings stay
        assertEquals(lines, LyricsClient.scaleToDuration(lines, 200_000, 160_000, speedVariant = false))
    }

    @Test
    fun `leaves timings alone when durations already match or differ wildly`() {
        val lines = listOf(LrcLine(10_000, "a"))
        assertEquals(lines, LyricsClient.scaleToDuration(lines, 200_000, 203_000, speedVariant = true))
        assertEquals(lines, LyricsClient.scaleToDuration(lines, 200_000, 60_000, speedVariant = true))
    }

    @Test
    fun `parses VTT captions and drops markup, noise and rolling duplicates`() {
        val vtt = listOf(
            "WEBVTT", "Kind: captions", "",
            "00:00:01.000 --> 00:00:03.000", "[Music]", "",
            "00:00:04.500 --> 00:00:06.000", "<c>I&#39;m walking</c> on", "",
            "00:00:06.000 --> 00:00:08.000", "I'm walking on", "",
            "01:02:03.004 --> 01:02:05.000", "♪ sunshine ♪"
        ).joinToString("\n")
        val lines = LyricsClient.parseVtt(vtt)
        assertEquals(listOf(4_500L, 3_723_004L), lines.map { it.timeMs })
        assertEquals(listOf("I'm walking on", "sunshine"), lines.map { it.text })
    }

    @Test
    fun `picks the synced LRCLIB candidate closest in length`() {
        val candidates = listOf(
            obj("""{"duration": 150, "plainLyrics": "plain only"}"""),
            obj("""{"duration": 230, "syncedLyrics": "[00:01.00] far"}"""),
            obj("""{"duration": 162, "syncedLyrics": "[00:01.00] near"}""")
        )
        val best = LyricsClient.pickLrcCandidate(candidates, 160_000)
        assertEquals(162_000L, best?.let { LyricsClient.durationOf(it) })
    }

    @Test
    fun `reads YouTube Music lyrics browse id and text`() {
        val next = json.parseToJsonElement(
            """{"tabs":[{"tabRenderer":{"endpoint":{"browseEndpoint":{"browseId":"MPLYt_abc"}}}}]}"""
        )
        assertEquals("MPLYt_abc", LyricsClient.findLyricsBrowseId(next))
        val browse = json.parseToJsonElement(
            """{"contents":{"sectionListRenderer":{"contents":[{"musicDescriptionShelfRenderer":{"description":{"runs":[{"text":"Line one"},{"text":"\nLine two"}]}}}]}}}"""
        )
        assertEquals("Line one\nLine two", LyricsClient.parseYtMusicLyricsText(browse))
        assertNull(LyricsClient.findLyricsBrowseId(json.parseToJsonElement("""{"a":{"browseId":"FEmusic"}}""")))
    }

    private fun obj(s: String): JsonObject = json.parseToJsonElement(s).jsonObject

    @Test
    fun `lyrics of another song with the same name, or another artist, are never picked`() {
        val candidates = listOf(
            obj("""{"trackName": "Stay", "artistName": "Rihanna", "duration": 240, "syncedLyrics": "[00:01.00] rihanna"}"""),
            obj("""{"trackName": "Stay", "artistName": "The Kid LAROI & Justin Bieber", "duration": 141, "syncedLyrics": "[00:01.00] laroi"}"""),
            obj("""{"trackName": "Peaches", "artistName": "Justin Bieber", "duration": 198, "syncedLyrics": "[00:01.00] peaches"}""")
        )
        val best = LyricsClient.pickLrcCandidate(candidates, 141_000, "Stay", "Justin Bieber")
        assertEquals("[00:01.00] laroi", best?.get("syncedLyrics")?.toString()?.trim('"'))
        assertEquals(null, LyricsClient.pickLrcCandidate(candidates, 141_000, "Stay", "Some Other Singer"))
    }

    @Test
    fun `a length far from ours is another recording, unless ours is sped up`() {
        val c = listOf(obj("""{"trackName": "Kesariya", "artistName": "Arijit Singh", "duration": 268, "syncedLyrics": "[00:01.00] x"}"""))
        assertEquals(null, LyricsClient.pickLrcCandidate(c, 200_000, "Kesariya", "Arijit Singh"))
        assertEquals(268_000L, LyricsClient.pickLrcCandidate(c, 200_000, "Kesariya", "Arijit Singh", speedVariant = true)?.let { LyricsClient.durationOf(it) })
    }

    @Test
    fun `captions are wanted in the song's own language`() {
        assertEquals(listOf("ko"), LyricsClient.captionLanguages(com.audiofy.app.data.recs.SongCategory.KPOP))
        assertEquals(listOf("hi"), LyricsClient.captionLanguages(com.audiofy.app.data.recs.SongCategory.HINDI))
        assertEquals(emptyList<String>(), LyricsClient.captionLanguages(com.audiofy.app.data.recs.SongCategory.OTHER))
    }
}
