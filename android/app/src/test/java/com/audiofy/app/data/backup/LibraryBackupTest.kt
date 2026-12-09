package com.audiofy.app.data.backup

import com.audiofy.app.data.stream.StreamTracks
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryBackupTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `a streamed song keeps its video so it can come back as a stream`() {
        val song = LibraryBackupManager.toBackupSong(StreamTracks.fromVideo("abcdefghijk", "Kesariya", "Arijit Singh", "https://img/x.jpg", 268_000))
        assertEquals("abcdefghijk", song.videoId)
        assertEquals("Kesariya", song.title)
        assertEquals(268_000L, song.durationMs)
    }

    @Test
    fun `a backup survives being written and read`() {
        val file = LibraryBackupFile(
            exportedAt = 1L,
            playlists = listOf(BackupPlaylist("Liked Songs", songs = listOf(BackupSong("Kesariya", "Arijit Singh", videoId = "abcdefghijk")))),
            taste = "BOLLYWOOD|Arijit Singh"
        )
        val text = json.encodeToString(LibraryBackupFile.serializer(), file)
        assertEquals(file, json.decodeFromString(LibraryBackupFile.serializer(), text))
    }
}
