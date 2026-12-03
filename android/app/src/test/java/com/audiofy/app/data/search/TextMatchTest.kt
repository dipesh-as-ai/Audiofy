package com.audiofy.app.data.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextMatchTest {

    @Test
    fun `blank query matches everything`() {
        assertTrue(TextMatch.matches("", "Anything"))
        assertTrue(TextMatch.matches("   ", "Anything"))
    }

    @Test
    fun `case, accents and punctuation are ignored`() {
        assertTrue(TextMatch.matches("beyonce", "Beyoncé"))
        assertTrue(TextMatch.matches("DONT", "Don't Stop Me Now"))
        assertTrue(TextMatch.matches("ac dc", "AC/DC"))
    }

    @Test
    fun `every word must match some field, across title and artist`() {
        assertTrue(TextMatch.matches("arijit kesariya", "Kesariya", "Arijit Singh", "Brahmastra"))
        assertTrue(TextMatch.matches("kes", "Kesariya", "Arijit Singh"))
        assertFalse(TextMatch.matches("arijit tum", "Kesariya", "Arijit Singh", "Brahmastra"))
        assertFalse(TextMatch.matches("x", null, ""))
    }

    @Test
    fun `filter keeps order and only matching items`() {
        data class S(val title: String, val artist: String)
        val songs = listOf(S("Kesariya", "Arijit Singh"), S("Tum Hi Ho", "Arijit Singh"), S("Levitating", "Dua Lipa"))
        assertEquals(listOf("Kesariya", "Tum Hi Ho"), TextMatch.filter(songs, "arijit") { listOf(it.title, it.artist) }.map { it.title })
        assertEquals(listOf("Levitating"), TextMatch.filter(songs, "lipa lev") { listOf(it.title, it.artist) }.map { it.title })
        assertEquals(songs, TextMatch.filter(songs, "") { listOf(it.title) })
    }
}
