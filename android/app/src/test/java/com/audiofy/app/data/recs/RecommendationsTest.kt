package com.audiofy.app.data.recs

import com.audiofy.app.data.local.ListenEventEntity
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.model.TrackSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendationsTest {

    private val now = 1_800_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    private fun listen(title: String, artist: String, completed: Boolean, skipped: Boolean = false, daysAgo: Long = 0, videoId: String? = null) =
        ListenEventEntity(
            trackId = "t_$title", videoId = videoId, title = title, artist = artist,
            startedAt = now - daysAgo * day, listenedMs = if (completed) 200_000L else 5_000L, durationMs = 220_000L,
            completed = completed, skipped = skipped, wasPreview = false
        )

    private fun track(id: String, title: String, artist: String, source: TrackSource = TrackSource.YOUTUBE_IMPORT, daysAgo: Long = 1) =
        TrackEntity(trackId = id, title = title, artist = artist, album = "Singles", filePath = "/x/$id.m4a", source = source, dateAdded = now - daysAgo * day)

    private fun cand(title: String, artist: String, rank: Int, source: String, origin: String = RecCandidate.RADIO, id: String = title.padEnd(11, 'x').take(11)) =
        RecCandidate(videoId = id, title = title, artist = artist, origin = origin, sourceKey = source, rank = rank)

    private val history = listOf(
        listen("Kesariya", "Arijit Singh", completed = true, videoId = "kesariya001"),
        listen("Kesariya", "Arijit Singh", completed = true, daysAgo = 1, videoId = "kesariya001"),
        listen("Kesariya", "Arijit Singh", completed = true, daysAgo = 2, videoId = "kesariya001"),
        listen("Loud Song", "Badshah", completed = false, skipped = true),
        listen("Loud Song", "Badshah", completed = false, skipped = true, daysAgo = 1),
        listen("Loud Song", "Badshah", completed = false, skipped = true, daysAgo = 2)
    )

    @Test
    fun `older signals count less (two week half-life)`() {
        assertEquals(1.0, TasteProfile.decay(now, now), 1e-9)
        assertEquals(0.5, TasteProfile.decay(now - 14 * day, now), 1e-9)
        assertEquals(1.0, TasteProfile.decay(now + day, now), 1e-9) // clock skew never boosts
    }

    @Test
    fun `completed listens raise an artist, repeated skips push it negative and the song is avoided`() {
        val p = TasteProfile.build(history, library = emptyList(), userPlaylistTrackIds = emptyList(), nowMs = now)
        assertTrue(p.affinity("Arijit Singh") > 0.9)
        assertTrue(p.affinity("Badshah") < -0.5)
        assertTrue(RecKeys.songKey("Loud Song", "Badshah") in p.avoidSongKeys)
        assertEquals("Kesariya", p.seeds.first().title)
        assertEquals("kesariya001", p.seeds.first().videoId)
        assertEquals(listOf("Arijit Singh"), p.topArtists)
        assertFalse(p.isColdStart)
    }

    @Test
    fun `featured and channel-style artist names line up with the main artist`() {
        assertEquals(listOf("pritam", "arijit singh"), RecKeys.artistKeys("Pritam, Arijit Singh"))
        assertEquals(listOf("arijit singh"), RecKeys.artistKeys("Arijit Singh - Topic"))
        assertEquals(listOf("dua lipa", "elton john"), RecKeys.artistKeys("Dua Lipa feat. Elton John"))
        assertEquals(RecKeys.songKey("Kesariya", "Arijit Singh"), RecKeys.songKey("Kesariya (Official Video)", "Arijit Singh"))
    }

    @Test
    fun `no history is a cold start, a few downloads are enough to start`() {
        assertTrue(TasteProfile.build(emptyList(), emptyList(), emptyList(), now).isColdStart)

        val one = TasteProfile.build(emptyList(), listOf(track("yt_abcdefghijk", "Song A", "Artist A")), emptyList(), now)
        assertTrue(one.isColdStart)
        assertEquals("abcdefghijk", one.seeds.single().videoId)

        val three = TasteProfile.build(
            emptyList(),
            listOf(
                track("yt_aaaaaaaaaaa", "Song A", "Artist A"),
                track("yt_bbbbbbbbbbb", "Song B", "Artist B"),
                track("yt_ccccccccccc", "Song C", "Artist A")
            ),
            emptyList(), now
        )
        assertFalse(three.isColdStart)
        assertEquals("Artist A", three.topArtists.first())
        // one seed per artist
        assertEquals(2, three.seeds.size)
    }

    @Test
    fun `local files only nudge an artist, capped`() {
        val many = (1..40).map { track("local_$it", "Song $it", "Big Local Artist", TrackSource.LOCAL_STORAGE) }
        val p = TasteProfile.build(emptyList(), many, emptyList(), now)
        assertEquals(1.0, p.artistScores["big local artist"]!!, 1e-9)
    }

    @Test
    fun `ranker drops owned, avoided and disliked-artist songs and favours liked artists`() {
        val p = TasteProfile.build(history, emptyList(), emptyList(), now)
        val seed = p.seeds.first().songKey
        val scored = RecommendationRanker.score(
            candidates = listOf(
                cand("New Voice Hit", "Somebody New", rank = 0, source = seed),
                cand("Tum Hi Ho", "Arijit Singh", rank = 2, source = seed),
                cand("Already Mine", "Pritam", rank = 1, source = seed),
                cand("Another Loud One", "Badshah", rank = 3, source = seed),
                cand("Loud Song", "Badshah", rank = 4, source = seed)
            ),
            profile = p,
            excludeSongKeys = setOf(RecKeys.songKey("Already Mine", "Pritam")),
            excludeVideoIds = emptySet()
        )
        assertEquals(listOf("Tum Hi Ho", "New Voice Hit"), scored.map { it.candidate.title })
    }

    @Test
    fun `the same song from two sources is merged and ranks higher`() {
        val p = TasteProfile.build(
            history + listen("Levitating", "Dua Lipa", completed = true, videoId = "levitating1"),
            emptyList(), emptyList(), now
        )
        val (s1, s2) = p.seeds.take(2).map { it.songKey }
        val scored = RecommendationRanker.score(
            listOf(
                cand("Shared Song", "Someone", rank = 5, source = s1, id = "sharedsong1"),
                cand("Shared Song (Official Audio)", "Someone", rank = 6, source = s2, id = "sharedsong2"),
                cand("Single Source", "Someone Else", rank = 5, source = s1)
            ),
            p, emptySet(), emptySet()
        )
        assertEquals("Shared Song", scored.first().candidate.title)
        assertEquals(setOf(s1, s2), scored.first().sourceKeys)
        assertEquals(2, scored.size)
    }

    // ---- 2.1: categories, played songs, now playing, refresh ----

    private val mixedHistory = listOf(
        listen("Kesariya", "Arijit Singh", completed = true, videoId = "kesariya001"),
        listen("Kesariya", "Arijit Singh", completed = true, daysAgo = 1, videoId = "kesariya001"),
        listen("Kesariya", "Arijit Singh", completed = true, daysAgo = 2, videoId = "kesariya001"),
        listen("Blinding Lights", "The Weeknd", completed = true, daysAgo = 1, videoId = "blinding001"),
        listen("Blinding Lights", "The Weeknd", completed = true, daysAgo = 2, videoId = "blinding001"),
        listen("Blinding Lights", "The Weeknd", completed = true, daysAgo = 3, videoId = "blinding001"),
        listen("Murder In My Mind", "Kordhell", completed = true, daysAgo = 1, videoId = "murder00001"),
        listen("Murder In My Mind", "Kordhell", completed = true, daysAgo = 3, videoId = "murder00001")
    )

    private fun catCand(title: String, artist: String, rank: Int, source: String, category: SongCategory, origin: String = RecCandidate.RADIO) =
        cand(title, artist, rank, source, origin).copy(category = category.name)

    @Test
    fun `listening is split into categories`() {
        val p = TasteProfile.build(mixedHistory, emptyList(), emptyList(), now)
        assertEquals(setOf(SongCategory.HINDI, SongCategory.ENGLISH, SongCategory.PHONK), p.categories.toSet())
        assertEquals(SongCategory.HINDI, p.categories.first()) // listened to most
        assertEquals("Kesariya", p.recentSeeds.first().title)  // played last
    }

    @Test
    fun `rows never mix categories and a song shows up only once`() {
        val p = TasteProfile.build(mixedHistory, emptyList(), emptyList(), now)
        val kesariya = RecKeys.songKey("Kesariya", "Arijit Singh")
        val weeknd = RecKeys.songKey("Blinding Lights", "The Weeknd")
        val phonk = RecKeys.songKey("Murder In My Mind", "Kordhell")
        val candidates =
            (0 until 4).map { catCand("Hindi Radio $it", "Hindi Singer $it", it, kesariya, SongCategory.HINDI) } +
            (0 until 4).map { catCand("Hindi Search $it", "Other Hindi $it", it, "cat:HINDI:q", SongCategory.HINDI, RecCandidate.CATEGORY) } +
            (0 until 5).map { catCand("English Song $it", "Pop Star $it", it, weeknd, SongCategory.ENGLISH) } +
            (0 until 5).map { catCand("Phonk Song $it", "Phonk Maker $it", it, phonk, SongCategory.PHONK) } +
            // A radio that drifts into another language: stays in its own category
            catCand("Stray English", "Somebody", 9, kesariya, SongCategory.ENGLISH)
        val scored = RecommendationRanker.score(candidates, p, emptySet(), emptySet())
        val rows = RecommendationRanker.buildRows(scored, p, SeedPlan.of(p, null, 0))

        assertEquals("Because you played Kesariya", rows.first().title)
        assertTrue(rows.any { it.title == "Hindi for you" })
        rows.forEach { row -> assertEquals(row.title, 1, row.items.map { it.category }.distinct().size) }
        val all = rows.flatMap { r -> r.items.map { it.songKey } }
        assertEquals(all.size, all.toSet().size)
        assertTrue(rows.first().items.none { it.candidate.title == "Stray English" })
    }

    @Test
    fun `songs you already played are never suggested`() {
        val p = TasteProfile.build(mixedHistory, emptyList(), emptyList(), now)
        val seed = p.seeds.first().songKey
        val scored = RecommendationRanker.score(
            listOf(
                cand("Blinding Lights (Official Video)", "The Weeknd", 0, seed, id = "otherupload"),
                cand("Some Upload", "Uploader", 1, seed, id = "murder00001"), // same video, other title
                cand("Fresh Song", "New Artist", 2, seed)
            ),
            p, emptySet(), emptySet()
        )
        assertEquals(listOf("Fresh Song"), scored.map { it.candidate.title })
    }

    @Test
    fun `the song playing now leads Explore`() {
        val p = TasteProfile.build(mixedHistory, emptyList(), emptyList(), now)
        val playing = Seed(RecKeys.songKey("Starboy", "The Weeknd"), "Starboy", "The Weeknd", "starboy0001", 0, 1.0, SongCategory.ENGLISH)
        val plan = SeedPlan.of(p, playing, 0)
        assertEquals("Kesariya", plan.previous?.title)
        val candidates = (0 until 5).map { catCand("Like Starboy $it", "Singer $it", it, playing.songKey, SongCategory.ENGLISH) }
        val rows = RecommendationRanker.buildRows(RecommendationRanker.score(candidates, p, emptySet(), emptySet()), p, plan)
        assertEquals("Because you're listening to Starboy", rows.first().title)
        assertEquals("Similar", rows.first().badge)
    }

    @Test
    fun `each refresh builds from other songs of the same category`() {
        val hindi = listOf("Tum Hi Ho", "Channa Mereya", "Apna Bana Le", "Raabta", "Kesariya", "Tera Ban Jaunga")
        val library = hindi.mapIndexed { i, t -> track("h$i", t, "Singer $i") }
        val p = TasteProfile.build(emptyList(), library, emptyList(), now)
        assertEquals(listOf(SongCategory.HINDI), p.categories)
        val round0 = SeedPlan.of(p, null, 0).byCategory.getValue(SongCategory.HINDI).map { it.title }
        val round1 = SeedPlan.of(p, null, 1).byCategory.getValue(SongCategory.HINDI).map { it.title }
        assertEquals(2, round0.size)
        assertTrue(round0.intersect(round1.toSet()).isEmpty())
    }

    @Test
    fun `songs shown before a refresh move to the back`() {
        val p = TasteProfile.build(history, emptyList(), emptyList(), now)
        val seed = p.seeds.first().songKey
        val candidates = (0 until 4).map { cand("Song $it", "Artist $it", rank = it, source = seed) }
        val first = RecommendationRanker.score(candidates, p, emptySet(), emptySet())
        val seen = setOf(first[0].songKey, first[1].songKey)
        val after = RecommendationRanker.score(candidates, p, emptySet(), emptySet(), shownBefore = seen)
        assertEquals(setOf("Song 2", "Song 3"), after.take(2).map { it.candidate.title }.toSet())
        assertEquals(4, after.size) // still there, just later
    }
}
