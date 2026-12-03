package com.audiofy.app.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenTrackerTest {

    private var now = 1_000_000L
    private val tracker = ListenTracker { now }

    private fun play(ms: Long, step: Long = 350L) {
        var left = ms
        while (left > 0) {
            val d = minOf(step, left)
            now += d
            tracker.tick(isPlaying = true)
            left -= d
        }
    }

    private fun start(id: String, durationMs: Long = 200_000L) =
        tracker.begin(id, "Song $id", "Artist", durationMs, wasPreview = false, videoId = null)

    @Test
    fun `a song played past 60 percent is a completed listen`() {
        start("a")
        tracker.tick(isPlaying = true)
        play(130_000)
        val event = start("b")!!
        assertEquals("a", event.trackId)
        assertTrue(event.completed)
        assertFalse(event.skipped)
        assertEquals(130_000L, event.listenedMs)
    }

    @Test
    fun `under 30 seconds is a skip, under 2 seconds is not recorded`() {
        start("a")
        tracker.tick(isPlaying = true)
        play(10_000)
        val skip = start("b")!!
        assertTrue(skip.skipped)
        assertFalse(skip.completed)

        tracker.tick(isPlaying = true)
        play(1_000)
        assertNull(tracker.finish())
    }

    @Test
    fun `paused time and long gaps do not count as listening`() {
        start("a")
        tracker.tick(isPlaying = true)
        play(40_000)
        // paused for ten minutes
        now += 600_000
        tracker.tick(isPlaying = false)
        now += 5_000
        tracker.tick(isPlaying = false)
        // the process was frozen for a minute while "playing": only the max tick gap counts
        tracker.tick(isPlaying = true)
        now += 60_000
        tracker.tick(isPlaying = true)
        val event = tracker.finish()!!
        assertEquals(40_000L + ListenTracker.MAX_TICK_GAP_MS * 2, event.listenedMs)
        assertFalse(event.skipped)
        assertFalse(event.completed)
    }

    @Test
    fun `long tracks complete after four minutes even below 60 percent`() {
        assertTrue(ListenRules.isCompleted(listenedMs = 241_000, durationMs = 3_600_000))
        assertFalse(ListenRules.isCompleted(listenedMs = 100_000, durationMs = 0))
    }

    @Test
    fun `video id from our track ids or a url`() {
        assertEquals("dQw4w9WgXcQ", ListenRules.videoIdFor("yt_dQw4w9WgXcQ", null))
        assertEquals("dQw4w9WgXcQ", ListenRules.videoIdFor("preview_yt_dQw4w9WgXcQ", null))
        assertEquals("dQw4w9WgXcQ", ListenRules.videoIdFor("sp_123", "https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertNull(ListenRules.videoIdFor("local_42", null))
    }
}
