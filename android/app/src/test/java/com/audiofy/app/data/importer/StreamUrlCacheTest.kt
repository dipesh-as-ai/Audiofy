package com.audiofy.app.data.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamUrlCacheTest {

    @Test
    fun `cache stores and retrieves stream across normalized keys`() {
        val cache = StreamUrlCache()
        val stream = YouTubeAudioResolver.ResolvedStream(
            streamUrl = "https://rr1---sn.googlevideo.com/videoplayback?id=123",
            averageBitrate = 128,
            formatSuffix = "m4a",
            matchedTitle = "Test Song",
            isMp4Fallback = false
        )

        val previewKeys = StreamUrlCache.buildKeys(
            trackId = "sp123",
            sourceUrl = "https://www.youtube.com/watch?v=cNBjBfH8E1k&list=RD1",
            artist = "Arctic Monkeys",
            title = "I Wanna Be Yours"
        )
        cache.put(previewKeys, stream)

        val hitByTrackId = cache.get(StreamUrlCache.buildKeys("sp123", null, "", ""))
        assertNotNull(hitByTrackId)
        assertEquals(stream.streamUrl, hitByTrackId!!.streamUrl)

        val hitByNormalizedYt = cache.get(
            StreamUrlCache.buildKeys(null, "https://youtu.be/cNBjBfH8E1k", "", "")
        )
        assertNotNull(hitByNormalizedYt)

        val miss = cache.get(StreamUrlCache.buildKeys("other", null, "Other", "Song"))
        assertNull(miss)
    }

    @Test
    fun `explicit youtube video URLs do not emit fuzzy meta keys`() {
        val ytKeys = StreamUrlCache.buildKeys(
            trackId = "yt_r6zFZQm0hcc",
            sourceUrl = "https://www.youtube.com/watch?v=r6zFZQm0hcc",
            artist = "Motivation",
            title = "Motivational Edit"
        )
        assertFalse(ytKeys.any { it.startsWith("meta:") })
        assertTrue(ytKeys.contains("yt:https://www.youtube.com/watch?v=r6zFZQm0hcc"))

        val spotifyKeys = StreamUrlCache.buildKeys(
            trackId = "sp_sparkle",
            sourceUrl = "https://open.spotify.com/track/123",
            artist = "RADWIMPS",
            title = "Sparkle"
        )
        assertTrue(spotifyKeys.contains("meta:radwimps|sparkle"))
    }
}
