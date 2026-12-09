package com.audiofy.app.data.taste

import com.audiofy.app.data.recs.ExploreCategory
import com.audiofy.app.data.recs.SongCategory
import com.audiofy.app.data.recs.TasteLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicTasteTest {

    @Test
    fun `the picker offers the six languages only, no genres or moods`() {
        assertEquals(
            listOf("Hindi / Bollywood", "Punjabi", "South Indian", "International / English", "K-Pop", "Japanese / Anime"),
            TasteOption.entries.map { it.label }
        )
        assertEquals(TasteLanguage.entries.toSet(), TasteOption.entries.map { it.tasteLanguage }.toSet())
    }

    @Test
    fun `every language has starter artists, with no repeats inside a language`() {
        TasteOption.entries.forEach { opt ->
            val artists = StarterArtists.forOption(opt)
            assertTrue("$opt has artists", artists.size >= 8)
            assertEquals("$opt has no repeats", artists.size, artists.toSet().size)
        }
    }

    @Test
    fun `picks map to languages and Explore chips`() {
        val taste = MusicTaste(setOf(TasteOption.BOLLYWOOD, TasteOption.ENGLISH, TasteOption.JAPANESE))
        assertEquals(setOf(SongCategory.HINDI, SongCategory.ENGLISH, SongCategory.JAPANESE), taste.languages)
        assertEquals(setOf(TasteLanguage.HINDI, TasteLanguage.INTERNATIONAL, TasteLanguage.JAPANESE), taste.tasteLanguages)
        assertEquals(listOf(ExploreCategory.BOLLYWOOD, ExploreCategory.POP), taste.exploreCategories)
    }

    @Test
    fun `artists for several languages take turns, without repeats`() {
        val artists = StarterArtists.forTaste(listOf(TasteOption.PUNJABI, TasteOption.BOLLYWOOD), max = 6)
        assertEquals(listOf("Arijit Singh", "Diljit Dosanjh", "Shreya Ghoshal", "AP Dhillon", "Atif Aslam", "Sidhu Moose Wala"), artists)
        val all = StarterArtists.forTaste(TasteOption.entries)
        assertEquals(all.size, all.toSet().size)
    }

    @Test
    fun `taste survives being stored, and old genre picks from 2_4_0 are dropped`() {
        val taste = MusicTaste(setOf(TasteOption.PUNJABI, TasteOption.KPOP), listOf("AP Dhillon", "KR\$NA"))
        assertEquals(taste, MusicTaste.decode(taste.encode()))
        assertTrue(MusicTaste.decode(null).isEmpty)
        assertTrue(MusicTaste.decode("|").isEmpty)
        val old = MusicTaste.decode("BOLLYWOOD,HIP_HOP,LOFI,ENGLISH|Arijit Singh")
        assertEquals(setOf(TasteOption.BOLLYWOOD, TasteOption.ENGLISH), old.options)
        assertEquals(listOf("Arijit Singh"), old.artists)
    }

    @Test
    fun `every starter artist is placed in the language it is offered under`() {
        // Otherwise picking that artist in the taste picker gets their songs filtered out
        TasteOption.entries.forEach { opt ->
            StarterArtists.forOption(opt).forEach { artist ->
                val guess = com.audiofy.app.data.recs.SongCategories.classify("Song", artist)
                assertTrue("$artist ($opt) was ${guess.category}", guess.strong)
                assertEquals("$artist ($opt)", opt.language, guess.category)
            }
        }
    }
}
