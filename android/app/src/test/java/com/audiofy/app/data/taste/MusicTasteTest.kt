package com.audiofy.app.data.taste

import com.audiofy.app.data.recs.ExploreCategory
import com.audiofy.app.data.recs.SongCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicTasteTest {

    @Test
    fun `every chip has starter artists, with no repeats inside a chip`() {
        TasteOption.entries.forEach { opt ->
            val artists = StarterArtists.forOption(opt)
            assertTrue("$opt has artists", artists.size >= 8)
            assertEquals("$opt has no repeats", artists.size, artists.toSet().size)
        }
    }

    @Test
    fun `both groups are offered, regions first`() {
        assertEquals(TasteGroup.REGIONS, TasteOption.entries.first().group)
        assertTrue(TasteOption.inGroup(TasteGroup.REGIONS).size >= 5)
        assertTrue(TasteOption.inGroup(TasteGroup.GENRES).size >= 10)
    }

    @Test
    fun `chips map to languages and Explore categories`() {
        val taste = MusicTaste(setOf(TasteOption.BOLLYWOOD, TasteOption.HIP_HOP, TasteOption.ENGLISH))
        assertEquals(setOf(SongCategory.HINDI, SongCategory.ENGLISH), taste.languages)
        assertEquals(listOf(ExploreCategory.HIP_HOP), taste.genres)
        assertEquals(listOf(ExploreCategory.BOLLYWOOD, ExploreCategory.HIP_HOP), taste.exploreCategories)
    }

    @Test
    fun `artists for several chips take turns, without repeats`() {
        val artists = StarterArtists.forTaste(listOf(TasteOption.PUNJABI, TasteOption.BOLLYWOOD), max = 6)
        assertEquals(listOf("Arijit Singh", "Diljit Dosanjh", "Shreya Ghoshal", "AP Dhillon", "Atif Aslam", "Sidhu Moose Wala"), artists)
        val overlap = StarterArtists.forTaste(listOf(TasteOption.BOLLYWOOD, TasteOption.ROMANCE))
        assertEquals(overlap.size, overlap.toSet().size)
    }

    @Test
    fun `taste survives being stored`() {
        val taste = MusicTaste(setOf(TasteOption.PUNJABI, TasteOption.LOFI), listOf("AP Dhillon", "KR\$NA"))
        assertEquals(taste, MusicTaste.decode(taste.encode()))
        assertTrue(MusicTaste.decode(null).isEmpty)
        assertTrue(MusicTaste.decode("|").isEmpty)
        assertEquals(setOf(TasteOption.PUNJABI), MusicTaste.decode("PUNJABI,NOT_A_CHIP|").options)
    }
}
