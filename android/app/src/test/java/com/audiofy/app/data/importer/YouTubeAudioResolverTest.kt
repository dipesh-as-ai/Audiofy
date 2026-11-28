package com.audiofy.app.data.importer

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.VideoStream

class YouTubeAudioResolverTest {

    private val resolver = YouTubeAudioResolver(OkHttpClient())

    @Test
    fun `prefers highest bitrate M4A over MP4 and WebM`() {
        val m4aLow = AudioStream.Builder()
            .setId("139")
            .setContent("https://example.com/48k.m4a", true)
            .setMediaFormat(MediaFormat.M4A)
            .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
            .setAverageBitrate(48)
            .build()

        val m4aHigh = AudioStream.Builder()
            .setId("140")
            .setContent("https://example.com/128k.m4a", true)
            .setMediaFormat(MediaFormat.M4A)
            .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
            .setAverageBitrate(128)
            .build()

        val mp4 = VideoStream.Builder()
            .setId("22")
            .setContent("https://example.com/720p.mp4", true)
            .setMediaFormat(MediaFormat.MPEG_4)
            .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
            .setIsVideoOnly(false)
            .setResolution("720p")
            .build()

        val resolved = resolver.selectPreferredFromLists(
            audioStreams = listOf(m4aLow, m4aHigh),
            videoStreams = listOf(mp4),
            title = "Test Song"
        )

        assertNotNull(resolved)
        assertEquals("https://example.com/128k.m4a", resolved!!.streamUrl)
        assertEquals("m4a", resolved.formatSuffix)
        assertFalse(resolved.isMp4Fallback)
    }

    @Test
    fun `falls back to highest progressive MP4 when M4A is unavailable`() {
        val webmAudio = AudioStream.Builder()
            .setId("251")
            .setContent("https://example.com/opus.webm", true)
            .setMediaFormat(MediaFormat.WEBMA)
            .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
            .setAverageBitrate(160)
            .build()

        val mp4VideoOnly1080 = VideoStream.Builder()
            .setId("137")
            .setContent("https://example.com/1080p_video_only.mp4", true)
            .setMediaFormat(MediaFormat.MPEG_4)
            .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
            .setIsVideoOnly(true)
            .setResolution("1080p")
            .build()

        val mp4Progressive360 = VideoStream.Builder()
            .setId("18")
            .setContent("https://example.com/360p.mp4", true)
            .setMediaFormat(MediaFormat.MPEG_4)
            .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
            .setIsVideoOnly(false)
            .setResolution("360p")
            .build()

        val mp4Progressive720 = VideoStream.Builder()
            .setId("22")
            .setContent("https://example.com/720p.mp4", true)
            .setMediaFormat(MediaFormat.MPEG_4)
            .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
            .setIsVideoOnly(false)
            .setResolution("720p")
            .build()

        val resolved = resolver.selectPreferredFromLists(
            audioStreams = listOf(webmAudio),
            videoStreams = listOf(mp4VideoOnly1080, mp4Progressive360, mp4Progressive720),
            title = "Fallback Song"
        )

        assertNotNull(resolved)
        assertEquals("https://example.com/720p.mp4", resolved!!.streamUrl)
        assertEquals("mp4", resolved.formatSuffix)
        assertTrue(resolved.isMp4Fallback)
    }

    @Test
    fun `youtube url normalization and playlist detection match youtube extractor`() {
        val watchWithList = "https://www.youtube.com/watch?v=cNBjBfH8E1k&list=RDcNBjBfH8E1k&start_radio=1"
        assertTrue(YouTubeAudioResolver.isYouTubeUrl(watchWithList))
        assertFalse(YouTubeAudioResolver.isYouTubePlaylistUrl(watchWithList))
        assertEquals("https://www.youtube.com/watch?v=cNBjBfH8E1k", YouTubeAudioResolver.normalizeVideoUrl(watchWithList))
        assertEquals("RDcNBjBfH8E1k", YouTubeAudioResolver.extractPlaylistId(watchWithList))

        val shortUrl = "https://youtu.be/cNBjBfH8E1k?si=test"
        assertEquals("https://www.youtube.com/watch?v=cNBjBfH8E1k", YouTubeAudioResolver.normalizeVideoUrl(shortUrl))

        val playlistUrl = "https://www.youtube.com/playlist?list=PL1234567890"
        assertTrue(YouTubeAudioResolver.isYouTubePlaylistUrl(playlistUrl))
        assertEquals("PL1234567890", YouTubeAudioResolver.extractPlaylistId(playlistUrl))
    }
}
