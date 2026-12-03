package com.audiofy.app.data.search

import com.audiofy.app.data.local.ListenEventEntity
import com.audiofy.app.data.local.TrackEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchDiscoveryTest {
    private val now = 1_800_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    private fun listen(title: String, artist: String, daysAgo: Int = 0, completed: Boolean = true, skipped: Boolean = false) =
        ListenEventEntity(
            trackId = "t_$title", title = title, artist = artist, startedAt = now - daysAgo * day,
            listenedMs = 60_000, durationMs = 180_000, completed = completed, skipped = skipped, wasPreview = false
        )

    private fun track(title: String, artist: String, daysAgo: Int = 400) = TrackEntity(
        trackId = "lib_$title", title = title, artist = artist, album = "Singles",
        filePath = "/x/$title.m4a", dateAdded = now - daysAgo * day
    )

    // ---- Trending moods ----

    @Test
    fun `new users get the curated order`() {
        val moods = TrendingMoods.rank(emptyList(), emptyList(), now)
        assertEquals(TrendingMoods.defaults(), moods)
        assertEquals(listOf("phonk", "lofi", "chill", "remix", "slowed", "sad", "love", "party"), moods.map { it.id })
    }

    @Test
    fun `moods the user listens to move to the front`() {
        val listens = listOf(
            listen("Broken Heart (Slowed + Reverb)", "Someone"),
            listen("Night Drive (slowed)", "Other"),
            listen("Gym Beast Mode Mix", "DJ")
        )
        val moods = TrendingMoods.rank(listens, emptyList(), now)
        assertEquals("slowed", moods[0].id)
        assertTrue("workout climbs into the shown 8", moods.any { it.id == "workout" })
        assertEquals(TrendingMoods.SHOWN, moods.size)
    }

    @Test
    fun `skips do not count and old listens fade`() {
        val skippedRap = List(5) { listen("Rap God $it", "Eminem", skipped = true, completed = false) }
        assertEquals(TrendingMoods.defaults(), TrendingMoods.rank(skippedRap, emptyList(), now))

        val oldSad = List(3) { listen("Sad Song $it", "A", daysAgo = 120) }
        val freshLove = listOf(listen("Love Me Like You Do", "Ellie Goulding"))
        assertEquals("love", TrendingMoods.rank(oldSad + freshLove, emptyList(), now)[0].id)
    }

    @Test
    fun `keywords match whole words only`() {
        val moods = TrendingMoods.rank(listOf(listen("Masada", "Crashing Rapids")), emptyList(), now)
        assertEquals(TrendingMoods.defaults(), moods) // no "sad" from Masada, no "rap" from Rapids
    }

    @Test
    fun `downloads count too`() {
        val lib = listOf(track("MONTAGEM XONADA", "hansika", daysAgo = 1), track("Brazilian Phonk", "x", daysAgo = 1))
        assertEquals("phonk", TrendingMoods.rank(emptyList(), lib, now)[0].id)
        val libRap = listOf(track("Rap Battle", "x", daysAgo = 0), track("Hip Hop Night", "y", daysAgo = 0))
        assertEquals("rap", TrendingMoods.rank(emptyList(), libRap, now)[0].id)
    }

    // ---- Popular artists ----

    @Test
    fun `taste first, then library by song count, then charts, one per artist`() {
        val lib = listOf(
            track("a", "Altare"), track("b", "Altare"), track("c", "Altare"),
            track("d", "hansika, someone"), track("e", "hansika"),
            track("f", "The Weeknd")
        )
        val ranked = PopularArtists.rank(
            tasteTopArtists = listOf("The Weeknd", "Billie Eilish"),
            library = lib,
            chartArtists = listOf("Dua Lipa", "billie eilish", "Alan Walker - Topic")
        )
        assertEquals(listOf("The Weeknd", "Billie Eilish", "Altare", "hansika", "Dua Lipa", "Alan Walker"), ranked)
    }

    @Test
    fun `list is capped and skips unknown artists`() {
        val charts = (1..30).map { "Artist $it" } + listOf("Unknown Artist", "")
        val ranked = PopularArtists.rank(emptyList(), listOf(track("x", "Unknown Artist")), charts)
        assertEquals(PopularArtists.MAX, ranked.size)
        assertTrue(ranked.none { it.equals("Unknown Artist", ignoreCase = true) })
    }

    @Test
    fun `display names drop features and topic channels`() {
        assertEquals("Arijit Singh", PopularArtists.displayName("Arijit Singh, Shreya Ghoshal"))
        assertEquals("Alan Walker", PopularArtists.displayName("Alan Walker - Topic"))
        assertEquals("Ryanded", PopularArtists.displayName("Ryanded & HVREM"))
        assertEquals("Drake", PopularArtists.displayName("Drake feat. Rihanna"))
    }
}
