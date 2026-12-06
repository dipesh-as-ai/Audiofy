package com.audiofy.app.data.stream

import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.TrackSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamTracksTest {
    private val vid = "dQw4w9WgXcQ"

    @Test
    fun `a YouTube song becomes a stream that downloads to yt id`() {
        val t = StreamTracks.build("whatever", "Song", "Artist", sourceUrl = "https://www.youtube.com/watch?v=$vid")
        assertEquals("st_yt_$vid", t.trackId)
        assertEquals(TrackSource.STREAM, t.source)
        assertEquals("", t.filePath)
        assertTrue(StreamTracks.isStream(t))
        assertTrue(StreamTracks.isStreamUri(t.contentUri))
        assertEquals("yt_$vid", StreamTracks.downloadedIdFor(t.trackId))
        assertEquals("yt_$vid", StreamTracks.requestIdFor(t.trackId))
        assertEquals(vid, StreamTracks.videoIdOf(t.trackId, null))
    }

    @Test
    fun `a Spotify-only song keeps its Spotify id`() {
        val t = StreamTracks.build("4uLU6hMCjMI75M1A2tKUQC", "Song", "Artist", sourceUrl = "https://open.spotify.com/track/4uLU6hMCjMI75M1A2tKUQC")
        assertEquals("st_sp_4uLU6hMCjMI75M1A2tKUQC", t.trackId)
        assertEquals("sp_4uLU6hMCjMI75M1A2tKUQC", StreamTracks.downloadedIdFor(t.trackId))
        // The download request uses the bare Spotify id (DownloadProcessor adds "sp_")
        assertEquals("4uLU6hMCjMI75M1A2tKUQC", StreamTracks.requestIdFor(t.trackId))
        assertNull(StreamTracks.videoIdOf(t.trackId, t.sourceUrl))
    }

    @Test
    fun `ids are stable when built twice`() {
        val once = StreamTracks.fromVideo(vid, "Song", "Artist", "", 200_000)
        assertEquals(once.trackId, StreamTracks.streamId(once.trackId, once.sourceUrl))
        assertEquals(once.trackId, StreamTracks.build(once.trackId, "Song", "Artist", sourceUrl = once.sourceUrl).trackId)
    }

    @Test
    fun `stream links survive odd characters`() {
        val t = StreamTracks.build("yt_$vid", "Rock & Roll = 100% (Live) / ½", "Ünïcødé, Artist?", durationMs = 123_456)
        val info = StreamTracks.parse(t.contentUri)
        assertNotNull(info)
        assertEquals("Rock & Roll = 100% (Live) / ½", info!!.title)
        assertEquals("Ünïcødé, Artist?", info.artist)
        assertEquals(123_456L, info.durationMs)
        assertEquals("st_yt_$vid", info.id)
        assertTrue(info.sourceUrl.contains(vid))
    }

    @Test
    fun `not a stream link`() {
        assertNull(StreamTracks.parse("content://media/external/audio/1"))
        assertFalse(StreamTracks.isStreamUri("/sdcard/Music/a.m4a"))
    }

    @Test
    fun `old preview tracks from a saved queue become streams`() {
        val legacy = TrackEntity(
            trackId = "preview_$vid", title = "Song", artist = "Artist", album = "Preview",
            filePath = "https://rr1---sn.googlevideo.com/expired", sourceUrl = "https://youtu.be/$vid"
        )
        val up = StreamTracks.upgradeLegacy(legacy)
        assertEquals("st_yt_$vid", up.trackId)
        assertEquals(TrackSource.STREAM, up.source)
        assertTrue(StreamTracks.isStreamUri(up.contentUri))
        assertFalse(up.contentUri.contains("googlevideo"))
    }

    @Test
    fun `download details of a stream`() {
        val t = StreamTracks.fromVideo(vid, "Song", "Artist", "https://i.ytimg.com/x.jpg", 200_000)
        val req = StreamTracks.toPreviewRequest(t)
        assertEquals("yt_$vid", req.id)
        assertEquals("Song", req.title)
        assertEquals(200_000L, req.durationMs)
        assertTrue(req.sourceUrl.contains(vid))
    }
}
