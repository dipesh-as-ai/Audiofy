package com.audiofy.app.playback

import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.local.ListenEventEntity
import com.audiofy.app.data.recs.SongCategory
import com.audiofy.app.data.model.TrackSource
import com.audiofy.app.data.recs.ExploreFeedPicker
import com.audiofy.app.data.recs.OwnedSongs
import com.audiofy.app.data.recs.RecKeys
import com.audiofy.app.data.stream.StreamTracks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RadioPickerTest {
    private fun vid(n: Int) = "vid%08d".format(n).take(11)
    private fun cand(n: Int, title: String = "Song $n", artist: String = "Artist $n") = RadioCandidate(vid(n), title, artist, "", 180_000)
    private fun local(title: String, artist: String) = TrackEntity(
        trackId = "lib_$title", title = title, artist = artist, album = "A", filePath = "/m/$title.m4a"
    )

    // ---- Radio (similar songs after a single song) ----

    @Test
    fun `skips songs already in the queue`() {
        val queue = listOf(StreamTracks.fromVideo(vid(1), "Song 1", "Artist 1", "", 0))
        val picked = RadioPicker.pick(listOf(cand(1), cand(2), cand(3)), queue, emptyList(), emptySet(), 10)
        assertEquals(listOf("st_yt_${vid(2)}", "st_yt_${vid(3)}"), picked.map { it.trackId })
        assertTrue(picked.all { it.source == TrackSource.STREAM })
    }

    @Test
    fun `same song by another video is a duplicate too`() {
        val queue = listOf(StreamTracks.fromVideo(vid(1), "Blinding Lights", "The Weeknd", "", 0))
        val picked = RadioPicker.pick(listOf(cand(9, "Blinding Lights", "The Weeknd")), queue, emptyList(), emptySet(), 10)
        assertTrue(picked.isEmpty())
    }

    @Test
    fun `at most two songs per artist in a batch`() {
        val c = (1..5).map { cand(it, "Song $it", "Same Artist") } + cand(6)
        val picked = RadioPicker.pick(c, emptyList(), emptyList(), emptySet(), 10)
        assertEquals(3, picked.size)
        assertEquals(2, picked.count { it.artist == "Same Artist" })
    }

    @Test
    fun `not interested songs never play`() {
        val ni = setOf(RecKeys.songKey("Song 2", "Artist 2"))
        val picked = RadioPicker.pick(listOf(cand(1), cand(2)), emptyList(), emptyList(), ni, 10)
        assertEquals(listOf("Song 1"), picked.map { it.title })
    }

    @Test
    fun `downloaded songs play from the file`() {
        val mine = local("Song 2", "Artist 2")
        val picked = RadioPicker.pick(listOf(cand(1), cand(2)), emptyList(), listOf(mine), emptySet(), 10)
        assertEquals("lib_Song 2", picked[1].trackId)
        assertFalse(StreamTracks.isStream(picked[1]))
    }

    @Test
    fun `respects the batch size`() {
        val picked = RadioPicker.pick((1..50).map { cand(it) }, emptyList(), emptyList(), emptySet(), 20)
        assertEquals(20, picked.size)
    }

    // ---- Explore endless feed ----

    @Test
    fun `feed never repeats a song across pages`() {
        val shownVideos = mutableSetOf<String>()
        val shownSongs = mutableSetOf<String>()
        val owned = OwnedSongs(emptySet(), emptySet())
        val page1 = ExploreFeedPicker.pick((1..10).map { cand(it) }, shownVideos, shownSongs, owned, emptySet(), 15)
        page1.forEach { shownVideos += it.videoId; shownSongs += RecKeys.songKey(it.title, it.artist) }
        val page2 = ExploreFeedPicker.pick((5..20).map { cand(it) }, shownVideos, shownSongs, owned, emptySet(), 15)
        assertEquals(10, page1.size)
        assertTrue(page2.none { it in page1 })
        assertEquals((11..20).map { vid(it) }, page2.map { it.videoId })
    }

    @Test
    fun `feed leaves out songs you own or dislike`() {
        val owned = OwnedSongs.of(listOf(local("Song 1", "Artist 1")))
        val ni = setOf(RecKeys.songKey("Song 2", "Artist 2"))
        val picked = ExploreFeedPicker.pick((1..4).map { cand(it) }, emptySet(), emptySet(), owned, ni, 15)
        assertEquals(listOf("Song 3", "Song 4"), picked.map { it.title })
    }

    @Test
    fun `a feed section keeps to one category`() {
        val c = listOf(
            RadioCandidate(vid(1), "Tum Hi Ho", "Arijit Singh"),
            RadioCandidate(vid(2), "Blinding Lights", "The Weeknd"),
            RadioCandidate(vid(3), "Heeriye", "Uploader"), // unclear: stays with the section
            RadioCandidate(vid(4), "Murder In My Mind", "Kordhell")
        )
        val picked = ExploreFeedPicker.pick(c, emptySet(), emptySet(), OwnedSongs(emptySet(), emptySet()), emptySet(), 15, SongCategory.HINDI)
        assertEquals(listOf("Tum Hi Ho", "Heeriye"), picked.map { it.title })
        assertEquals(SongCategory.HINDI, ExploreFeedPicker.majorityCategory(c + RadioCandidate(vid(5), "Kesariya", "Arijit Singh")))
    }

    @Test
    fun `feed leaves out songs you listened to`() {
        val heard = ListenEventEntity(
            trackId = "st_yt_${vid(2)}", videoId = vid(2), title = "Song 2", artist = "Artist 2", startedAt = 0,
            listenedMs = 1, durationMs = 1, completed = false, skipped = true, wasPreview = true
        )
        val owned = OwnedSongs.of(emptyList(), listOf(heard))
        val picked = ExploreFeedPicker.pick((1..3).map { cand(it) }, emptySet(), emptySet(), owned, emptySet(), 15)
        assertEquals(listOf("Song 1", "Song 3"), picked.map { it.title })
    }

    @Test
    fun `feed drops duplicates inside one page`() {
        val c = listOf(cand(1), cand(1), cand(2, "Song 1", "Artist 1"))
        val picked = ExploreFeedPicker.pick(c, emptySet(), emptySet(), OwnedSongs(emptySet(), emptySet()), emptySet(), 15)
        assertEquals(1, picked.size)
    }

    // ---- 2.4.3: language, same song by another uploader, songs heard lately ----

    private val hindiOnly = setOf(com.audiofy.app.data.recs.TasteLanguage.HINDI)

    @Test
    fun `up next keeps to your languages, unclear songs follow the song you started`() {
        val picked = RadioPicker.pick(
            listOf(cand(1, "Blinding Lights", "The Weeknd"), cand(2, "Kesariya", "Arijit Singh"), cand(3, "Xyzzy", "New Singer")),
            emptyList(), emptyList(), emptySet(), 10,
            allowed = hindiOnly, context = SongCategory.HINDI
        )
        assertEquals(listOf("Kesariya", "Xyzzy"), picked.map { it.title })
    }

    @Test
    fun `after an English song you chose, English songs may follow too`() {
        val allowed = com.audiofy.app.data.recs.LanguageRule.allowed(hindiOnly, com.audiofy.app.data.recs.TasteLanguage.INTERNATIONAL)
        val picked = RadioPicker.pick(
            listOf(cand(1, "Blinding Lights", "The Weeknd"), cand(2, "Dynamite", "BTS"), cand(3, "Kesariya", "Arijit Singh")),
            emptyList(), emptyList(), emptySet(), 10,
            allowed = allowed, context = SongCategory.ENGLISH
        )
        assertEquals(listOf("Blinding Lights", "Kesariya"), picked.map { it.title })
    }

    @Test
    fun `the same song by another uploader is not queued twice`() {
        val queue = listOf(StreamTracks.fromVideo(vid(1), "Kesariya", "Arijit Singh", "", 0))
        val picked = RadioPicker.pick(
            listOf(cand(2, "Kesariya (From \"Brahmastra\")", "Pritam, Arijit Singh"), cand(3, "Apna Bana Le", "Arijit Singh")),
            queue, emptyList(), emptySet(), 10
        )
        assertEquals(listOf("Apna Bana Le"), picked.map { it.title })
    }

    @Test
    fun `songs heard lately are skipped unless there is little else`() {
        val many = (1..8).map { cand(it, "Song $it", "Artist $it") }
        val heard = com.audiofy.app.data.finder.SongVariants.songKeys("Song 1", "Artist 1")
        assertFalse(RadioPicker.pick(many, emptyList(), emptyList(), emptySet(), 10, recentlyHeard = heard).any { it.title == "Song 1" })
        val few = listOf(cand(1, "Song 1", "Artist 1"), cand(2, "Song 2", "Artist 2"))
        assertTrue(RadioPicker.pick(few, emptyList(), emptyList(), emptySet(), 10, recentlyHeard = heard).any { it.title == "Song 1" })
    }

    @Test
    fun `an artist turned down three times never comes up in the radio`() {
        val no = (1..3).map { RecKeys.songKey("Old $it", "Loud Artist") }.toSet()
        val picked = RadioPicker.pick(
            listOf(cand(1, "New Song", "Loud Artist"), cand(2, "Kesariya", "Arijit Singh")),
            emptyList(), emptyList(), no, 10
        )
        assertEquals(listOf("Kesariya"), picked.map { it.title })
    }

    @Test
    fun `a different song with the same name by another artist is not a duplicate`() {
        val queue = listOf(StreamTracks.fromVideo(vid(1), "Stay", "Justin Bieber", "", 0))
        val picked = RadioPicker.pick(listOf(cand(2, "Stay", "Rihanna"), cand(3, "Stay (Official Video)", "Justin Bieber")), queue, emptyList(), emptySet(), 10)
        assertEquals(listOf("Rihanna"), picked.map { it.artist })
    }
}
