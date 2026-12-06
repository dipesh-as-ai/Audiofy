package com.audiofy.app.data.search

import com.audiofy.app.data.local.TrackEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchDiscoveryTest {
    private val now = 1_800_000_000_000L
    private val day = 24L * 60 * 60 * 1000

    private fun track(title: String, artist: String, daysAgo: Int = 400) = TrackEntity(
        trackId = "lib_$title", title = title, artist = artist, album = "Singles",
        filePath = "/x/$title.m4a", dateAdded = now - daysAgo * day
    )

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
