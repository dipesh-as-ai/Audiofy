package com.audiofy.app.data.search

import com.audiofy.app.data.model.OnlineSearchItem
import com.audiofy.app.data.model.OnlineSearchSource
import com.audiofy.app.data.model.SpotifyEntityType
import com.audiofy.app.data.recs.RecKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchRankerTest {
    private var n = 0
    private fun item(title: String, artist: String) = OnlineSearchItem(
        id = "yt_vid%07d".format(++n),
        title = title, subtitle = artist, coverUrl = "", entityType = SpotifyEntityType.TRACK,
        sourceUrl = "https://youtu.be/x", isSpotifyNative = false, source = OnlineSearchSource.CATALOG_FALLBACK
    )

    // What YouTube Music returned for "Peo" (the bug report), then the songs for its completion "people"
    private val rawPeo = listOf(
        item("Insane", "Black Gryph0n"),
        item("Impulse", "Some Artist"),
        item("You can call me PEO", "PEO"),
        item("Por Un peo Casi Te pi", "Someone")
    )
    private val people = listOf(
        item("People", "Libianca"),
        item("People (Remix)", "Libianca"),
        item("People Help the People", "Birdy"),
        item("People Are Strange", "The Doors"),
        item("Peoples", "Some Band")
    )

    @Test
    fun `half-typed word - the popular completion wins and unrelated results are dropped`() {
        val ranked = SearchRanker.rank("Peo", rawPeo + people, completion = "people")
        assertEquals("People", ranked.first().title)
        assertFalse(ranked.any { it.title == "Insane" || it.title == "Impulse" })
        assertTrue(ranked.indexOfFirst { it.title == "People" } < ranked.indexOfFirst { it.title == "You can call me PEO" })
    }

    @Test
    fun `with too few relevant results nothing is dropped`() {
        val ranked = SearchRanker.rank("Peo", rawPeo)
        assertEquals(4, ranked.size)
        assertEquals(setOf("Insane", "Impulse"), ranked.takeLast(2).map { it.title }.toSet())
    }

    @Test
    fun `a favourite artist and a past pick move up`() {
        val items = listOf(item("Moonlight", "Ariana Grande"), item("Moonlight", "XXXTENTACION"))
        assertEquals("Ariana Grande", SearchRanker.rank("moonlight", items).first().subtitle)
        val fan = SearchProfile(favouriteArtists = mapOf("xxxtentacion" to 1.0))
        assertEquals("XXXTENTACION", SearchRanker.rank("moonlight", items, fan).first().subtitle)
        val picker = SearchProfile(pickedArtists = mapOf("xxxtentacion" to 3))
        assertEquals("XXXTENTACION", SearchRanker.rank("moonlight", items, picker).first().subtitle)
    }

    @Test
    fun `songs you own get a boost`() {
        val items = listOf(item("Kesariya", "Someone Else"), item("Kesariya", "Arijit Singh"))
        val owner = SearchProfile(ownedSongKeys = setOf(RecKeys.songKey("Kesariya", "Arijit Singh")))
        assertEquals("Arijit Singh", SearchRanker.rank("kesariya", items, owner).first().subtitle)
    }

    @Test
    fun `slowed re-uploads sink unless the query asks for them`() {
        val items = listOf(item("Kesariya (Slowed + Reverb)", "Lofi Vibes"), item("Kesariya", "Arijit Singh"))
        assertEquals("Kesariya", SearchRanker.rank("kesariya", items).first().title)
        assertEquals("Kesariya (Slowed + Reverb)", SearchRanker.rank("kesariya slowed", items).first().title)
        assertEquals("Kesariya (Slowed + Reverb)", SearchRanker.rank("kesariya", items, penalizeReuploads = false).first().title)
    }

    @Test
    fun `completion prefers your own past search over the remote suggestion`() {
        assertEquals("peoples paradise", SearchRanker.completionFor("peo", listOf("peoples paradise"), listOf("people")))
        assertEquals("people", SearchRanker.completionFor("Peo", emptyList(), listOf("peo", "people", "people libianca")))
        assertNull(SearchRanker.completionFor("people", emptyList(), listOf("people")))
    }

    @Test
    fun `suggestions list past searches, then library names, then remote, without the query`() {
        val profile = SearchProfile(
            recentSearches = listOf("people libianca", "moonlight"),
            libraryNames = listOf("Peon Song", "Arijit Singh")
        )
        assertEquals(
            listOf("people libianca", "Peon Song", "people", "peoples"),
            SearchRanker.suggestions("peo", profile, listOf("peo", "people", "People Libianca", "peoples"))
        )
    }

    @Test
    fun `karaoke and Shorts sink unless the query asks for karaoke`() {
        val items = listOf(item("Kesariya Karaoke", "Sing Along"), item("Kesariya", "Arijit Singh"))
        assertEquals("Kesariya", SearchRanker.rank("kesariya", items).first().title)
        assertEquals("Kesariya Karaoke", SearchRanker.rank("kesariya karaoke", items).first().title)
        val short = items[1].copy(id = "yt_short00001", isShort = true)
        assertEquals("Arijit Singh", SearchRanker.rank("kesariya", listOf(short, items[1].copy(subtitle = "Arijit Singh"))).first().subtitle)
        assertTrue(!SearchRanker.rank("kesariya", listOf(short, items[1])).first().isShort)
    }

    @Test
    fun `results in your languages get a small boost`() {
        val items = listOf(item("Tera Hua", "Some Singer"), item("Tera Hua", "Diljit Dosanjh"))
        assertEquals("Some Singer", SearchRanker.rank("tera hua", items).first().subtitle)
        val punjabi = SearchProfile(languages = setOf(com.audiofy.app.data.recs.SongCategory.PUNJABI))
        assertEquals("Diljit Dosanjh", SearchRanker.rank("tera hua", items, punjabi).first().subtitle)
    }

    @Test
    fun `hinglish spellings and small typos still match`() {
        assertTrue(SearchRanker.fuzzyMatch("pyar", "pyaar"))
        assertTrue(SearchRanker.fuzzyMatch("kesaria", "kesariya"))
        assertTrue(SearchRanker.fuzzyMatch("arjit", "arijit"))
        assertTrue(SearchRanker.fuzzyMatch("ishaq", "ishq"))
        assertFalse(SearchRanker.fuzzyMatch("love", "live"))
        assertFalse(SearchRanker.fuzzyMatch("peo", "pie"))
        val items = listOf(item("Insane", "Someone"), item("Kesariya", "Arijit Singh"))
        assertEquals("Kesariya", SearchRanker.rank("kesaria arjit", items).first().title)
    }
}
