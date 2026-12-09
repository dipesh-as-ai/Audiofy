package com.audiofy.app.data.recs

import com.audiofy.app.playback.RadioCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExploreCategoryTest {
    private var n = 0
    private fun c(title: String, artist: String) = RadioCandidate("vid%08d".format(++n).take(11), title, artist)

    @Test
    fun `chips put For you first, then the languages you play, then the rest`() {
        val chips = ExploreCategory.ordered(listOf(SongCategory.PUNJABI, SongCategory.HINDI))
        assertEquals(ExploreCategory.FOR_YOU, chips[0])
        assertEquals(listOf(ExploreCategory.PUNJABI, ExploreCategory.BOLLYWOOD), chips.subList(1, 3))
        assertEquals(ExploreCategory.entries.size, chips.size)
        assertEquals(ExploreCategory.entries.toSet(), chips.toSet())
    }

    @Test
    fun `category songs take searches in turns and leave out re-uploads and repeats`() {
        val picked = CategoryPicker.pick(
            ExploreCategory.POP,
            listOf(
                listOf(c("Blinding Lights", "The Weeknd"), c("Blinding Lights (Slowed + Reverb)", "Slowed Vibes"), c("Levitating", "Dua Lipa")),
                listOf(c("Flowers", "Miley Cyrus"), c("Blinding Lights", "The Weeknd"), c("Anti-Hero (Sped Up)", "Taylor Swift"))
            ),
            notInterested = emptySet(),
            favouriteArtists = emptyList(),
            max = 10
        )
        assertEquals(listOf("Blinding Lights", "Flowers", "Levitating"), picked.map { it.title })
    }

    @Test
    fun `your favourite artists move up, two songs per artist at most`() {
        val picked = CategoryPicker.pick(
            ExploreCategory.HIP_HOP,
            listOf(
                listOf(
                    c("Song A", "Artist A"), c("Song B", "Artist B"), c("Song C", "Artist C"),
                    c("Fav 1", "Drake"), c("Fav 2", "Drake"), c("Fav 3", "Drake")
                )
            ),
            notInterested = emptySet(),
            favouriteArtists = listOf("Drake"),
            max = 10
        )
        assertEquals(2, picked.count { it.artist == "Drake" })
        assertTrue(picked.indexOfFirst { it.artist == "Drake" } < picked.indexOfFirst { it.title == "Song C" })
    }

    @Test
    fun `the Lo-fi chip keeps lo-fi takes but not slowed ones`() {
        val picked = CategoryPicker.pick(
            ExploreCategory.LOFI,
            listOf(listOf(c("Kesariya (Lofi)", "Lofi Studio"), c("Kesariya (Slowed + Reverb)", "Lofi Studio"), c("lofi hip hop beats", "Lofi Girl"))),
            notInterested = emptySet(),
            favouriteArtists = emptyList(),
            max = 10
        )
        assertEquals(listOf("Kesariya (Lofi)", "lofi hip hop beats"), picked.map { it.title })
    }

    @Test
    fun `explore feed shows one upload of a song, never its slowed or sped-up copies`() {
        val picked = ExploreFeedPicker.pick(
            listOf(
                c("Moonlight", "XXXTENTACION"),
                c("Moonlight (Slowed + Reverb)", "Slowed Vibes"),
                c("XXXTENTACION - Moonlight (Sped Up)", "Some Channel"),
                c("Moonlight", "XXXTENTACION - Topic"),
                c("SAD!", "XXXTENTACION")
            ),
            shownVideos = emptySet(),
            shownSongs = emptySet(),
            owned = OwnedSongs(emptySet(), emptySet()),
            notInterested = emptySet(),
            max = 10
        )
        assertEquals(listOf("Moonlight", "SAD!"), picked.map { it.title })
    }

    @Test
    fun `explore feed skips a song already shown by another uploader`() {
        val picked = ExploreFeedPicker.pick(
            listOf(
                c("Moonlight (Official Audio)", "XXXTENTACION - Topic"),
                c("Moonlight", "Ariana Grande"), // a different song with the same name stays
                c("SAD!", "XXXTENTACION")
            ),
            shownVideos = emptySet(),
            shownSongs = emptySet(),
            owned = OwnedSongs(emptySet(), emptySet()),
            notInterested = emptySet(),
            max = 10,
            shownTitles = com.audiofy.app.data.finder.SongVariants.songKeys("Moonlight", "XXXTENTACION")
        )
        assertEquals(listOf("Moonlight", "SAD!"), picked.map { it.title })
        assertEquals("Ariana Grande", picked.first().artist)
    }

    @Test
    fun `chips put what you picked in the taste picker right after For you`() {
        val chips = ExploreCategory.ordered(
            listened = listOf(SongCategory.HINDI, SongCategory.PUNJABI),
            chosen = listOf(ExploreCategory.HIP_HOP, ExploreCategory.PUNJABI)
        )
        assertEquals(
            listOf(ExploreCategory.FOR_YOU, ExploreCategory.HIP_HOP, ExploreCategory.PUNJABI, ExploreCategory.BOLLYWOOD),
            chips.take(4)
        )
        assertEquals(ExploreCategory.entries.size, chips.toSet().size)
    }

    @Test
    fun `junk never makes a category list, but Focus keeps instrumentals`() {
        val focus = CategoryPicker.pick(
            ExploreCategory.FOCUS,
            listOf(listOf(c("Interstellar Main Theme Instrumental", "Hans Zimmer"), c("Deep Focus 3 Hours", "Study Channel"))),
            notInterested = emptySet(), favouriteArtists = emptyList(), max = 10
        )
        assertEquals(listOf("Interstellar Main Theme Instrumental"), focus.map { it.title })
        val pop = CategoryPicker.pick(
            ExploreCategory.POP,
            listOf(listOf(c("Flowers Karaoke", "Sing King"), c("Flowers", "Miley Cyrus"), c("Pop Type Beat", "Beats"))),
            notInterested = emptySet(), favouriteArtists = emptyList(), max = 10
        )
        assertEquals(listOf("Flowers"), pop.map { it.title })
    }
}
