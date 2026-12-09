package com.audiofy.app.data.recs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageRuleTest {

    @Test
    fun `allowed languages are the picked ones plus the playing song's`() {
        val picked = setOf(TasteLanguage.HINDI, TasteLanguage.PUNJABI)
        assertEquals(picked, LanguageRule.allowed(picked))
        assertEquals(picked + TasteLanguage.INTERNATIONAL, LanguageRule.allowed(picked, TasteLanguage.INTERNATIONAL))
    }

    @Test
    fun `a language you mostly listen to counts even if you didn't pick it`() {
        assertEquals(
            setOf(TasteLanguage.HINDI, TasteLanguage.INTERNATIONAL),
            LanguageRule.allowed(setOf(TasteLanguage.HINDI), listened = listOf(SongCategory.ENGLISH))
        )
    }

    @Test
    fun `with nothing picked, the languages you listen to (or just the playing song's)`() {
        assertEquals(setOf(TasteLanguage.HINDI, TasteLanguage.INTERNATIONAL), LanguageRule.allowed(emptySet(), listened = listOf(SongCategory.HINDI, SongCategory.ENGLISH)))
        assertEquals(setOf(TasteLanguage.KPOP), LanguageRule.allowed(emptySet(), TasteLanguage.KPOP))
        assertTrue(LanguageRule.allowed(emptySet()).isEmpty())
    }

    @Test
    fun `phonk and english are International, unknown is no language`() {
        assertEquals(TasteLanguage.INTERNATIONAL, TasteLanguage.of(SongCategory.PHONK))
        assertEquals(TasteLanguage.INTERNATIONAL, TasteLanguage.of(SongCategory.ENGLISH))
        assertNull(TasteLanguage.of(SongCategory.OTHER))
    }

    @Test
    fun `songs that can't be told take the language of the song they came from`() {
        val hindiOnly = setOf(TasteLanguage.HINDI)
        assertTrue(LanguageRule.keep("Xyzzy", "New Singer", SongCategory.HINDI, hindiOnly))
        assertFalse(LanguageRule.keep("Xyzzy", "New Singer", SongCategory.ENGLISH, hindiOnly))
        // No context: songs that can't be told are kept (they are like a song that can't be told either)
        assertTrue(LanguageRule.keep("Xyzzy", "New Singer", null, emptySet()))
        assertTrue(LanguageRule.keep("Xyzzy", "New Singer", null, hindiOnly))
        // A clear song keeps its own language whatever the context says
        assertFalse(LanguageRule.keep("Blinding Lights", "The Weeknd", SongCategory.HINDI, hindiOnly))
    }
}
