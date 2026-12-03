package com.audiofy.app.ui.screens

import com.audiofy.app.data.local.PlaylistEntity
import com.audiofy.app.data.local.PlaylistWithCount
import com.audiofy.app.data.model.PlaylistSource
import org.junit.Assert.assertEquals
import org.junit.Test

class LibrarySorterTest {

    private fun pl(id: String, name: String, source: PlaylistSource, created: Long, updated: Long, count: Int = 3) =
        PlaylistWithCount(
            playlist = PlaylistEntity(playlistId = id, name = name, source = source, createdAt = created, updatedAt = updated),
            trackCount = count,
            totalDurationMs = 0L
        )

    private val playlists = listOf(
        pl("sp_pl_1", "Bollywood Hits", PlaylistSource.SPOTIFY_IMPORT, created = 10, updated = 50),
        pl("user_pl_a", "Gym", PlaylistSource.USER_CREATED, created = 30, updated = 40),
        pl("yt_pl_2", "lofi beats", PlaylistSource.YOUTUBE_IMPORT, created = 20, updated = 60)
    )

    @Test
    fun `library lists only playlists, tagged imported or made by you`() {
        val entries = LibrarySorter.build(playlists)
        assertEquals(3, entries.size)
        assertEquals(
            mapOf("Bollywood Hits" to LibraryKind.IMPORTED, "Gym" to LibraryKind.MINE, "lofi beats" to LibraryKind.IMPORTED),
            entries.associate { it.title to it.kind }
        )
        assertEquals("Playlist • Imported • 3 songs", entries.first { it.title == "Bollywood Hits" }.subtitle)
        assertEquals("Playlist • 3 songs", entries.first { it.title == "Gym" }.subtitle)
        assertEquals("playlist:user_pl_a", entries.first { it.title == "Gym" }.key)
    }

    @Test
    fun `chips filter by origin and search matches the title`() {
        val entries = LibrarySorter.build(playlists)
        assertEquals(listOf("Gym"), LibrarySorter.filterAndSort(entries, LibraryKind.MINE, "", LibrarySort.AZ).map { it.title })
        assertEquals(
            listOf("Bollywood Hits", "lofi beats"),
            LibrarySorter.filterAndSort(entries, LibraryKind.IMPORTED, "", LibrarySort.AZ).map { it.title }
        )
        assertEquals(listOf("lofi beats"), LibrarySorter.filterAndSort(entries, null, "LOFI", LibrarySort.AZ).map { it.title })
    }

    @Test
    fun `sorts by recent activity, date added or name`() {
        val entries = LibrarySorter.build(playlists)
        assertEquals(listOf("lofi beats", "Bollywood Hits", "Gym"), LibrarySorter.filterAndSort(entries, null, "", LibrarySort.RECENTS).map { it.title })
        assertEquals(listOf("Gym", "lofi beats", "Bollywood Hits"), LibrarySorter.filterAndSort(entries, null, "", LibrarySort.ADDED).map { it.title })
        assertEquals(listOf("Bollywood Hits", "Gym", "lofi beats"), LibrarySorter.filterAndSort(entries, null, "", LibrarySort.AZ).map { it.title })
    }
}
