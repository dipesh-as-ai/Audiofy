package com.audiofy.app.data.recs

import com.audiofy.app.data.local.ListenEventEntity
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.TrackSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.4: signal fixes, likes, "Not interested", search picks, the taste picker and the quality term. */
class TasteSignalsTest {
    private val now = 1_800_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    private fun track(id: String, title: String, artist: String, source: TrackSource, playCount: Long = 0) = TrackEntity(
        trackId = id, title = title, artist = artist, album = "A", filePath = "/x/$id", source = source,
        dateAdded = now - day, playCount = playCount, lastPlayedAt = if (playCount > 0) now - day else 0L
    )

    private fun listen(trackId: String, title: String, artist: String, completed: Boolean = true) = ListenEventEntity(
        trackId = trackId, videoId = null, title = title, artist = artist, startedAt = now - day,
        listenedMs = 200_000, durationMs = 220_000, completed = completed, skipped = false, wasPreview = false
    )

    private fun build(
        events: List<ListenEventEntity> = emptyList(),
        library: List<TrackEntity> = emptyList(),
        playlists: List<String> = emptyList(),
        extra: TasteSignals = TasteSignals()
    ) = TasteProfile.build(events, library, playlists, now, extra)

    @Test
    fun `a streamed song saved by a like is not counted as a download`() {
        val streamed = build(library = listOf(track("st_1", "Song", "Artist A", TrackSource.STREAM)))
        val downloaded = build(library = listOf(track("dl_1", "Song", "Artist A", TrackSource.YOUTUBE_IMPORT)))
        assertEquals(0, streamed.signalCount)
        assertEquals(1, downloaded.signalCount)
        assertTrue((downloaded.artistScores["artist a"] ?: 0.0) > (streamed.artistScores["artist a"] ?: 0.0))
    }

    @Test
    fun `plays of a downloaded song count once, not again through its play counter`() {
        val t = track("dl_1", "Song", "Artist A", TrackSource.YOUTUBE_IMPORT, playCount = 5)
        val withListen = build(events = listOf(listen("dl_1", "Song", "Artist A")), library = listOf(t))
        // 1 listen + 1 download; the 5 legacy plays are not added on top
        assertEquals(2, withListen.signalCount)
        val legacyOnly = build(library = listOf(t))
        assertEquals(4, legacyOnly.signalCount) // download + min(5, 3) legacy plays
    }

    @Test
    fun `a liked song outweighs an ordinary playlist song and becomes a liked seed`() {
        val lib = listOf(
            track("st_like", "Liked Song", "Artist L", TrackSource.STREAM),
            track("st_pl", "Playlist Song", "Artist P", TrackSource.STREAM)
        )
        val p = build(library = lib, playlists = listOf("st_like", "st_pl"), extra = TasteSignals(likedTrackIds = setOf("st_like")))
        assertTrue(p.artistScores.getValue("artist l") > p.artistScores.getValue("artist p"))
        assertEquals("Liked Song", p.likedSeeds.single().title)
    }

    @Test
    fun `not interested three times avoids the artist`() {
        val keys = (1..3).map { RecKeys.songKey("Song $it", "Loud Artist") }.toSet()
        val p = build(extra = TasteSignals(notInterestedKeys = keys))
        assertTrue("loud artist" in p.avoidArtists)
        assertTrue((p.artistScores["loud artist"] ?: 0.0) < 0)
        val once = build(extra = TasteSignals(notInterestedKeys = keys.take(1).toSet()))
        assertFalse("loud artist" in once.avoidArtists)
    }

    @Test
    fun `search picks raise an artist a little, capped`() {
        val p = build(extra = TasteSignals(searchPickedArtists = mapOf("drake" to 10)))
        assertEquals(TasteProfile.SEARCH_PICK_CAP, p.artistScores.getValue("drake"), 1e-9)
    }

    @Test
    fun `a picked taste ends the cold start and its artists fade as listening grows`() {
        val taste = TasteSignals(
            chosenArtists = listOf("Arijit Singh"), chosenLanguages = setOf(SongCategory.HINDI)
        )
        val fresh = build(extra = taste)
        assertFalse(fresh.isColdStart)
        assertEquals(listOf("Arijit Singh"), fresh.topArtists)
        assertEquals(listOf(SongCategory.HINDI), fresh.categories)

        val heavyListener = build(
            library = (1..60).map { track("dl_$it", "Song $it", "Other $it", TrackSource.YOUTUBE_IMPORT) },
            extra = taste
        )
        assertTrue(heavyListener.artistScores.getValue("arijit singh") < fresh.artistScores.getValue("arijit singh"))
        assertTrue(build().isColdStart)
    }

    @Test
    fun `junk never reaches the rows and an official song beats a random upload`() {
        val profile = build(extra = TasteSignals(chosenLanguages = setOf(SongCategory.ENGLISH)))
        fun cand(title: String, artist: String, rank: Int, official: Boolean = false) = RecCandidate(
            videoId = title.padEnd(11, 'x').take(11), title = title, artist = artist, durationMs = 200_000,
            origin = RecCandidate.CATEGORY, sourceKey = "cat:ENGLISH:q", rank = rank, category = "ENGLISH", official = official
        )
        val scored = RecommendationRanker.score(
            listOf(
                cand("Random Upload", "user12345", 0),
                cand("Real Song", "Real Artist", 1, official = true),
                cand("Real Song Karaoke", "Karaoke Hub", 0),
                cand("Night Drive 1 Hour Loop", "Loops", 0)
            ),
            profile, emptySet(), emptySet()
        )
        assertEquals(listOf("Real Song", "Random Upload"), scored.map { it.candidate.title })
    }

    @Test
    fun `a song in a language you don't listen to sinks`() {
        val profile = build(extra = TasteSignals(chosenLanguages = setOf(SongCategory.PUNJABI)))
        fun cand(title: String, cat: SongCategory) = RecCandidate(
            videoId = title.padEnd(11, 'x').take(11), title = title, artist = "Artist $title", durationMs = 200_000,
            origin = RecCandidate.CATEGORY, sourceKey = "cat:x", rank = 0, category = cat.name, official = true
        )
        val scored = RecommendationRanker.score(listOf(cand("Kpop Song", SongCategory.KPOP), cand("Punjabi Song", SongCategory.PUNJABI)), profile, emptySet(), emptySet())
        assertEquals("Punjabi Song", scored.first().candidate.title)
    }

    // ---- 2.4.3: rows only in your languages ----

    private fun rec(title: String, artist: String, cat: SongCategory?, source: String = "cat:x", origin: String = RecCandidate.CATEGORY) = RecCandidate(
        videoId = title.padEnd(11, 'x').take(11), title = title, artist = artist, durationMs = 200_000,
        origin = origin, sourceKey = source, rank = 0, category = cat?.name, official = true
    )

    @Test
    fun `rows keep only songs in your languages, songs like the playing one may share its language`() {
        val profile = build(extra = TasteSignals(chosenLanguages = setOf(SongCategory.HINDI)))
        val scored = RecommendationRanker.score(
            listOf(
                rec("Kesariya", "Arijit Singh", SongCategory.HINDI),
                rec("Blinding Lights", "The Weeknd", SongCategory.ENGLISH),
                rec("Starboy", "The Weeknd", null, source = "now_seed", origin = RecCandidate.RADIO),
                rec("Xyzzy", "New Singer", SongCategory.HINDI),
                rec("Qwerty", "Other Singer", null)
            ),
            profile, emptySet(), emptySet(),
            allowed = setOf(TasteLanguage.HINDI),
            seedLanguages = mapOf("now_seed" to TasteLanguage.INTERNATIONAL)
        )
        // English is dropped; a song whose language can't be told stays, ranked below the rest
        assertEquals(setOf("Kesariya", "Starboy", "Xyzzy", "Qwerty"), scored.map { it.candidate.title }.toSet())
        assertEquals("Qwerty", scored.last().candidate.title)
    }

    @Test
    fun `the same song from two uploaders shows once, and songs you heard never come back`() {
        val heard = listOf(listen("t_x", "Tum Hi Ho", "Arijit Singh"))
        val profile = build(events = heard, extra = TasteSignals(chosenLanguages = setOf(SongCategory.HINDI)))
        val scored = RecommendationRanker.score(
            listOf(
                rec("Kesariya", "Arijit Singh", SongCategory.HINDI),
                rec("Kesariya (From \"Brahmastra\")", "Pritam, Arijit Singh", SongCategory.HINDI),
                rec("Tum Hi Ho (From \"Aashiqui 2\")", "Mithoon, Arijit Singh", SongCategory.HINDI)
            ),
            profile, emptySet(), emptySet()
        )
        assertEquals(1, scored.size)
        assertTrue(scored.single().candidate.title.startsWith("Kesariya"))
    }
}
