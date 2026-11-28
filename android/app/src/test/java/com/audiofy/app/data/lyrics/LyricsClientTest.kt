package com.audiofy.app.data.lyrics

import org.junit.Assert.assertEquals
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
}
