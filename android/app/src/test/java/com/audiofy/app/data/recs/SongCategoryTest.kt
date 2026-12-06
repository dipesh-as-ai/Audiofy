package com.audiofy.app.data.recs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SongCategoryTest {
    private fun cat(title: String, artist: String) = SongCategories.classify(title, artist).category

    @Test
    fun `hindi by artist, by words and by script`() {
        assertEquals(SongCategory.HINDI, cat("Kesariya", "Arijit Singh"))
        assertEquals(SongCategory.HINDI, cat("Tum Hi Ho", "Unknown Uploader"))
        assertEquals(SongCategory.HINDI, cat("Main Hoon Na", "Someone"))
        assertEquals(SongCategory.HINDI, cat("केसरिया", "Someone"))
        assertEquals(SongCategory.HINDI, cat("Heeriye (From \"Bollywood Film\")", "Jasleen Royal"))
    }

    @Test
    fun `punjabi, south indian, k-pop`() {
        assertEquals(SongCategory.PUNJABI, cat("Brown Munde", "AP Dhillon"))
        assertEquals(SongCategory.PUNJABI, cat("Mainu Tera Pyaar", "New Singer"))
        assertEquals(SongCategory.SOUTH, cat("Hukum", "Anirudh Ravichander"))
        assertEquals(SongCategory.KPOP, cat("Dynamite", "BTS"))
        assertEquals(SongCategory.KPOP, cat("사랑", "Someone"))
    }

    @Test
    fun `phonk wins over language`() {
        assertEquals(SongCategory.PHONK, cat("Murder In My Mind", "Kordhell"))
        assertEquals(SongCategory.PHONK, cat("MONTAGEM CORAL", "Some DJ"))
        assertEquals(SongCategory.PHONK, cat("Kesariya Phonk Remix", "Arijit Singh"))
    }

    @Test
    fun `english songs`() {
        assertEquals(SongCategory.ENGLISH, cat("Blinding Lights", "The Weeknd"))
        assertEquals(SongCategory.ENGLISH, cat("Shape of You", "Ed Sheeran"))
        // "Uptown Funk" is not phonk
        assertEquals(SongCategory.ENGLISH, cat("Uptown Funk", "Mark Ronson"))
    }

    @Test
    fun `unclear titles take the category they were suggested from`() {
        val guess = SongCategories.classify("Pasoori", "Ali Sethi")
        assertFalse(guess.strong)
        assertEquals(SongCategory.HINDI, SongCategories.resolve("Pasoori", "Ali Sethi", SongCategory.HINDI))
        // ...but a clear song keeps its own
        assertEquals(SongCategory.ENGLISH, SongCategories.resolve("Shape of You", "Ed Sheeran", SongCategory.HINDI))
        assertTrue(SongCategories.classify("Shape of You", "Ed Sheeran").strong)
    }

    @Test
    fun `every category except the catch-all has searches`() {
        SongCategory.entries.filter { it != SongCategory.OTHER }.forEach { assertTrue(it.label, it.searches.isNotEmpty()) }
    }
}
