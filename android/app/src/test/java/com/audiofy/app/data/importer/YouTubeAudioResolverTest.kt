package com.audiofy.app.data.importer

import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.VideoStream
import java.util.Locale

class YouTubeAudioResolverTest {

    private val resolver = YouTubeAudioResolver(OkHttpClient(), StreamUrlCache())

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
    fun `prefers non-dubbed WEBMA audio over progressive MP4 when M4A is unavailable`() {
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
            videoStreams = listOf(mp4VideoOnly1080, mp4Progressive720),
            title = "Fallback Song"
        )

        assertNotNull(resolved)
        assertEquals("https://example.com/opus.webm", resolved!!.streamUrl)
        assertEquals("webm", resolved.formatSuffix)
        assertFalse(resolved.isMp4Fallback)
    }

    @Test
    fun `falls back to highest progressive MP4 when original M4A and WEBMA are unavailable`() {
        val dubbedM4a = AudioStream.Builder()
            .setId("140-de")
            .setContent("https://example.com/de_dubbed.m4a", true)
            .setMediaFormat(MediaFormat.M4A)
            .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
            .setAudioTrackType(AudioTrackType.DUBBED)
            .setAudioTrackName("German (dubbed-auto)")
            .setAverageBitrate(128)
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
            audioStreams = listOf(dubbedM4a),
            videoStreams = listOf(mp4VideoOnly1080, mp4Progressive360, mp4Progressive720),
            title = "MP4 Fallback Song"
        )

        assertNotNull(resolved)
        assertEquals("https://example.com/720p.mp4", resolved!!.streamUrl)
        assertEquals("mp4", resolved.formatSuffix)
        assertTrue(resolved.isMp4Fallback)
    }

    @Test
    fun `skips AI dubbed M4A streams and picks ORIGINAL track even at equal bitrate`() {
        val dubbedGerman = AudioStream.Builder()
            .setId("140-d1")
            .setContent("https://example.com/de_dubbed.m4a", true)
            .setMediaFormat(MediaFormat.M4A)
            .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
            .setAudioTrackType(AudioTrackType.DUBBED)
            .setAudioTrackName("German - dubbed-auto")
            .setAudioLocale(Locale.GERMAN)
            .setAverageBitrate(128)
            .build()

        val dubbedHindi = AudioStream.Builder()
            .setId("140-d2")
            .setContent("https://example.com/hi_dubbed.m4a", true)
            .setMediaFormat(MediaFormat.M4A)
            .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
            .setAudioTrackType(AudioTrackType.DUBBED)
            .setAudioTrackName("Hindi - dubbed-auto")
            .setAudioLocale(Locale("hi"))
            .setAverageBitrate(192)
            .build()

        val originalEnglish = AudioStream.Builder()
            .setId("140-orig")
            .setContent("https://example.com/original.m4a", true)
            .setMediaFormat(MediaFormat.M4A)
            .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
            .setAudioTrackType(AudioTrackType.ORIGINAL)
            .setAudioTrackName("English original")
            .setAudioLocale(Locale.ENGLISH)
            .setAverageBitrate(128)
            .build()

        val resolved = resolver.selectPreferredFromLists(
            audioStreams = listOf(dubbedGerman, dubbedHindi, originalEnglish),
            videoStreams = emptyList(),
            title = "Motivational Edit",
            videoDefaultLocale = Locale.ENGLISH
        )

        assertNotNull(resolved)
        assertEquals("https://example.com/original.m4a", resolved!!.streamUrl)
        assertEquals("m4a", resolved.formatSuffix)
    }

    @Test
    fun `prefers ORIGINAL WEBMA over dubbed M4A when M4A is only dubbed`() {
        val dubbedM4a = AudioStream.Builder()
            .setId("140-d")
            .setContent("https://example.com/es_dubbed.m4a", true)
            .setMediaFormat(MediaFormat.M4A)
            .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
            .setAudioTrackType(AudioTrackType.DUBBED)
            .setAudioTrackName("Spanish (auto-dubbed)")
            .setAverageBitrate(128)
            .build()

        val originalWebm = AudioStream.Builder()
            .setId("251-orig")
            .setContent("https://example.com/original_ja.webm", true)
            .setMediaFormat(MediaFormat.WEBMA)
            .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
            .setAudioTrackType(AudioTrackType.ORIGINAL)
            .setAudioLocale(Locale.JAPANESE)
            .setAverageBitrate(128)
            .build()

        val mp4Progressive = VideoStream.Builder()
            .setId("22")
            .setContent("https://example.com/720p.mp4", true)
            .setMediaFormat(MediaFormat.MPEG_4)
            .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
            .setIsVideoOnly(false)
            .setResolution("720p")
            .build()

        val resolved = resolver.selectPreferredFromLists(
            audioStreams = listOf(dubbedM4a, originalWebm),
            videoStreams = listOf(mp4Progressive),
            title = "Sparkle",
            videoDefaultLocale = Locale.JAPANESE
        )

        assertNotNull(resolved)
        assertEquals("https://example.com/original_ja.webm", resolved!!.streamUrl)
        assertEquals("webm", resolved.formatSuffix)
        assertFalse(resolved.isMp4Fallback)
    }

    @Test
    fun `matches videoDefaultLocale when multiple non-dubbed tracks share bitrate`() {
        val englishAlt = AudioStream.Builder()
            .setId("140-en")
            .setContent("https://example.com/en.m4a", true)
            .setMediaFormat(MediaFormat.M4A)
            .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
            .setAudioTrackType(AudioTrackType.ORIGINAL)
            .setAudioLocale(Locale.ENGLISH)
            .setAverageBitrate(128)
            .build()

        val japaneseNative = AudioStream.Builder()
            .setId("140-ja")
            .setContent("https://example.com/ja.m4a", true)
            .setMediaFormat(MediaFormat.M4A)
            .setDeliveryMethod(DeliveryMethod.PROGRESSIVE_HTTP)
            .setAudioTrackType(AudioTrackType.ORIGINAL)
            .setAudioLocale(Locale.JAPANESE)
            .setAverageBitrate(128)
            .build()

        val resolved = resolver.selectPreferredFromLists(
            audioStreams = listOf(englishAlt, japaneseNative),
            videoStreams = emptyList(),
            title = "Sparkle japanese song",
            videoDefaultLocale = Locale.JAPANESE
        )

        assertNotNull(resolved)
        assertEquals("https://example.com/ja.m4a", resolved!!.streamUrl)
    }

    @Test
    fun `rankSearchCandidates prefers original Japanese Sparkle over English cover and karaoke`() {
        val cover = StreamInfoItem(
            0,
            "https://www.youtube.com/watch?v=cover111111",
            "Sparkle - Your Name (English Cover)",
            StreamType.VIDEO_STREAM
        ).apply {
            uploaderName = "CoverChannel"
            duration = 537L
        }

        val karaoke = StreamInfoItem(
            0,
            "https://www.youtube.com/watch?v=karaok11111",
            "Sparkle RADWIMPS Karaoke Instrumental",
            StreamType.VIDEO_STREAM
        ).apply {
            uploaderName = "KaraokeChannel"
            duration = 537L
        }

        val original = StreamInfoItem(
            0,
            "https://www.youtube.com/watch?v=origja11111",
            "Sparkle - original ver.",
            StreamType.VIDEO_STREAM
        ).apply {
            uploaderName = "RADWIMPS"
            duration = 537L
        }

        val ranked = resolver.rankSearchCandidates(
            items = listOf(cover, karaoke, original),
            expectedTitle = "Sparkle",
            expectedArtist = "RADWIMPS",
            expectedDurationMs = 537_000L
        )

        assertEquals("https://www.youtube.com/watch?v=origja11111", ranked.first().url)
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

    @Test
    fun `mapStreamItemToSearchResult tags yt id normalizes url and keeps any duration`() {
        val item = StreamInfoItem(
            0,
            "https://www.youtube.com/watch?v=RelPbLF_DMA&pp=ygUabmlnaHRjb3Jl",
            "Nightcore - Somebody I'm Not || Lyrics",
            StreamType.VIDEO_STREAM
        ).apply {
            uploaderName = "MarMarChan"
            duration = 1950L // > 20 min test to ensure no duration truncation
        }

        val mapped = resolver.mapStreamItemToSearchResult(item)
        assertEquals("yt_RelPbLF_DMA", mapped.id)
        assertEquals("Nightcore - Somebody I'm Not || Lyrics", mapped.title)
        assertEquals("MarMarChan", mapped.subtitle)
        assertEquals("https://www.youtube.com/watch?v=RelPbLF_DMA", mapped.sourceUrl)
        assertEquals("https://i.ytimg.com/vi/RelPbLF_DMA/hqdefault.jpg", mapped.coverUrl)
        assertEquals(1_950_000L, mapped.durationMs)
    }

    @Test
    fun `mapPlaylistItemToSearchResult maps youtube playlist cleanly`() {
        val pl = PlaylistInfoItem(0, "https://www.youtube.com/playlist?list=PLnightcore", "Nightcore Mix").apply {
            uploaderName = "MixCreator"
            streamCount = 42L
        }
        val mapped = resolver.mapPlaylistItemToSearchResult(pl, com.audiofy.app.data.model.SpotifyEntityType.PLAYLIST)
        assertEquals("PLnightcore", mapped.id)
        assertEquals("Nightcore Mix", mapped.title)
        assertEquals("MixCreator • 42 tracks", mapped.subtitle)
    }

    @Test
    fun `mapPlaylistStreamItems normalizes urls preserves order and deduplicates`() {
        val s1 = StreamInfoItem(
            0,
            "https://www.youtube.com/watch?v=cNBjBfH8E1k&list=PLabc&index=1",
            "Track One",
            StreamType.VIDEO_STREAM
        ).apply {
            uploaderName = "Artist One"
            duration = 200L
        }
        val dupS1 = StreamInfoItem(
            0,
            "https://youtu.be/cNBjBfH8E1k",
            "Track One Duplicate",
            StreamType.VIDEO_STREAM
        ).apply {
            uploaderName = "Artist One"
            duration = 200L
        }
        val s2 = StreamInfoItem(
            0,
            "https://www.youtube.com/watch?v=RelPbLF_DMA&list=PLabc&index=2",
            "Track Two",
            StreamType.VIDEO_STREAM
        ).apply {
            duration = 180L
        }

        val mapped = resolver.mapPlaylistStreamItems(
            items = listOf(s1, dupS1, s2),
            fallbackArtist = "Playlist Owner",
            fallbackCover = "https://example.com/pl.jpg"
        )

        assertEquals(2, mapped.size)
        assertEquals(1, mapped[0].index)
        assertEquals("yt_cNBjBfH8E1k", mapped[0].trackId)
        assertEquals("https://www.youtube.com/watch?v=cNBjBfH8E1k", mapped[0].trackUrl)
        assertEquals("Artist One", mapped[0].artist)

        assertEquals(2, mapped[1].index)
        assertEquals("yt_RelPbLF_DMA", mapped[1].trackId)
        assertEquals("https://www.youtube.com/watch?v=RelPbLF_DMA", mapped[1].trackUrl)
        assertEquals("Playlist Owner", mapped[1].artist)
    }
}
