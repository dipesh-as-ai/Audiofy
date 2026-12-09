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

    // ---- 2.4.3: no more guessing English ----

    @Test
    fun `a romanized title nobody can place is unknown, not English`() {
        val g = SongCategories.classify("Pasoori Nu", "Some New Singer")
        assertFalse(g.strong)
        assertEquals(SongCategory.OTHER, g.category)
        // One English word in a long Hindi-looking title doesn't make it English
        assertFalse(SongCategories.classify("Love Mashup Kar Diya", "Someone").category == SongCategory.ENGLISH)
    }

    @Test
    fun `indian film songs and label channels are indian`() {
        assertEquals(SongCategory.HINDI, cat("Satranga (From \"Animal\")", "Some Singer"))
        assertEquals(SongCategory.HINDI, cat("Chaleya", "T-Series"))
        assertEquals(SongCategory.HINDI, cat("Some Song | Full Video Song", "Label"))
        assertEquals(SongCategory.PUNJABI, cat("New Track", "Speed Records"))
        assertEquals(SongCategory.SOUTH, cat("Mass Song", "Aditya Music"))
    }

    @Test
    fun `k-pop and japanese by label, artist and title`() {
        assertEquals(SongCategory.KPOP, cat("Comeback Stage", "HYBE LABELS"))
        assertEquals(SongCategory.JAPANESE, cat("Idol", "YOASOBI"))
        assertEquals(SongCategory.JAPANESE, cat("Song Name", "THE FIRST TAKE"))
        assertEquals(SongCategory.JAPANESE, cat("Unravel (TV Size)", "Someone"))
    }

    @Test
    fun `big international artists and clear english titles are English`() {
        assertEquals(SongCategory.ENGLISH, cat("Espresso", "Sabrina Carpenter"))
        assertEquals(SongCategory.ENGLISH, cat("Love Story", "Some Band"))
        // One-word title that is an English word counts; a lone common word inside a longer title doesn't
        assertEquals(SongCategory.ENGLISH, cat("Lover", "Some Band"))
    }

    @Test
    fun `featured artists in the title count`() {
        assertEquals(SongCategory.HINDI, cat("Heeriye (feat. Arijit Singh)", "Jasleen Royal Official"))
    }

    @Test
    fun `artists learned from earlier songs place unclear titles`() {
        try {
            SongCategories.learned = mapOf("new singer" to SongCategory.PUNJABI)
            assertEquals(SongCategory.PUNJABI, cat("Xyzzy", "New Singer"))
        } finally {
            SongCategories.learned = emptyMap()
        }
        assertEquals(SongCategory.OTHER, cat("Xyzzy", "New Singer"))
    }

    @Test
    fun `the learner needs three agreeing songs and ignores repeats`() {
        val l = ArtistLanguageLearner()
        l.observe("Tum Hi Ho", "New Singer")
        l.observe("Tum Hi Ho", "New Singer") // same song again: no new evidence
        l.observe("Mera Dil", "New Singer")
        assertTrue(l.learned().isEmpty())
        l.observe("Teri Yaadein", "New Singer")
        assertEquals(mapOf("new singer" to SongCategory.HINDI), l.learned())
        // Unclear songs teach nothing
        assertFalse(l.observe("Xyzzy", "Someone Else"))
        // Survives saving
        assertEquals(l.learned(), ArtistLanguageLearner(l.snapshot()).learned())
    }
}
