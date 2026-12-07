package com.audiofy.app.data.home

import com.audiofy.app.data.local.PlaylistEntity
import com.audiofy.app.data.local.PlaylistUsage
import com.audiofy.app.data.recs.RecRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeSectionsTest {
    private fun pl(name: String, tracks: Int, lastPlayed: Long = 0, plays: Long = 0, updated: Long = 0) = PlaylistUsage(
        playlist = PlaylistEntity(playlistId = "id_$name", name = name, createdAt = 0, updatedAt = updated),
        trackCount = tracks, totalDurationMs = 0, lastPlayedAt = lastPlayed, playCount = plays
    )

    @Test
    fun `Liked Songs first, then most recently played, then most played, max six`() {
        val top = HomePlaylists.top(
            listOf(
                pl("Old Import", 50, lastPlayed = 10, plays = 99),
                pl("Workout", 20, lastPlayed = 500, plays = 3),
                pl("Liked Songs", 12, lastPlayed = 1),
                pl("Empty", 0, updated = 9_999),
                pl("Chill", 15, lastPlayed = 500, plays = 8),
                pl("Never Played", 5, updated = 50),
                pl("Party", 9, lastPlayed = 300),
                pl("Road Trip", 7, lastPlayed = 200)
            ),
            likedName = "Liked Songs"
        )
        assertEquals(listOf("Liked Songs", "Chill", "Workout", "Party", "Road Trip", "Old Import"), top.map { it.playlist.name })
    }

    @Test
    fun `an empty Liked Songs is not pinned`() {
        val top = HomePlaylists.top(listOf(pl("Liked Songs", 0), pl("Mix", 3, lastPlayed = 5)), likedName = "Liked Songs")
        assertEquals(listOf("Mix", "Liked Songs"), top.map { it.playlist.name })
    }

    private fun row(id: String) = RecRow(id, id, "", emptyList())

    @Test
    fun `home picks made-for-you rows, new songs and one similar row, each once`() {
        val recs = HomeRecs.of(
            listOf(row("now_x"), row("new_for_you"), row("cat_HINDI"), row("because_y"), row("genre_HIP_HOP"), row("more_cat_HINDI"))
        )
        assertEquals(listOf("cat_HINDI", "genre_HIP_HOP"), recs.madeForYou.map { it.id })
        assertEquals("new_for_you", recs.newSongs?.id)
        assertEquals("now_x", recs.similar?.id)
    }

    @Test
    fun `no rows, nothing to show`() {
        val recs = HomeRecs.of(emptyList())
        assertTrue(recs.isEmpty)
        assertNull(recs.newSongs)
    }
}
