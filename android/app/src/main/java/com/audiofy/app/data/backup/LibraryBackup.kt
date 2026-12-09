package com.audiofy.app.data.backup

import com.audiofy.app.data.local.AudiofyPreferences
import com.audiofy.app.data.local.PlaylistDao
import com.audiofy.app.data.local.TrackDao
import com.audiofy.app.data.local.TrackEntity
import com.audiofy.app.data.recs.RecKeys
import com.audiofy.app.data.repository.AudiofyRepository
import com.audiofy.app.data.stream.StreamTracks
import com.audiofy.app.data.taste.MusicTaste
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** One song in a backup: enough to find it again (on the phone, or as a stream by its video). */
@Serializable
data class BackupSong(
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    /** YouTube video id when known: the song can come back as a stream even if the file is gone. */
    val videoId: String? = null,
    val coverUrl: String? = null
)

@Serializable
data class BackupPlaylist(val name: String, val description: String = "", val songs: List<BackupSong> = emptyList())

/** A whole library in one file: playlists (Liked Songs included) and the taste picker's choices. */
@Serializable
data class LibraryBackupFile(
    val format: Int = FORMAT,
    val exportedAt: Long = 0L,
    val playlists: List<BackupPlaylist> = emptyList(),
    /** [MusicTaste.encode]. */
    val taste: String = ""
) {
    companion object {
        const val FORMAT = 1
    }
}

/** What a restore did (shown to the user). */
data class RestoreSummary(val playlists: Int, val songs: Int, val missing: Int)

/**
 * Backs up the library to a JSON file the user keeps (Settings → Back up library) and restores it,
 * for a new phone or after a reinstall. Songs are matched to the library by title + artist; songs not
 * on the phone come back as streams when the backup knows their video.
 */
@Singleton
class LibraryBackupManager @Inject constructor(
    private val repository: AudiofyRepository,
    private val playlistDao: PlaylistDao,
    private val trackDao: TrackDao,
    private val preferences: AudiofyPreferences,
    private val json: Json
) {
    suspend fun export(nowMs: Long = System.currentTimeMillis()): String {
        val playlists = repository.allPlaylists.first().map { pw ->
            val tracks = playlistDao.observeTracksForPlaylist(pw.playlist.playlistId).first()
            BackupPlaylist(pw.playlist.name, pw.playlist.description, tracks.map(::toBackupSong))
        }
        return json.encodeToString(
            LibraryBackupFile.serializer(),
            LibraryBackupFile(exportedAt = nowMs, playlists = playlists, taste = preferences.taste.value.encode())
        )
    }

    suspend fun restore(text: String): RestoreSummary {
        val backup = parse(text)
        val library = trackDao.getAllOnce() + trackDao.getStreamTracks()
        val byKey = library.associateBy { RecKeys.songKey(it.title, it.artist) }
        var songs = 0
        var missing = 0
        for (pl in backup.playlists) {
            val playlistId = playlistDao.findPlaylistByName(pl.name)?.playlistId ?: repository.createPlaylist(pl.name, pl.description)
            val ids = pl.songs.mapNotNull { s ->
                val found = byKey[RecKeys.songKey(s.title, s.artist)]
                    ?: s.videoId?.let { vid ->
                        StreamTracks.fromVideo(vid, s.title, s.artist, s.coverUrl.orEmpty(), s.durationMs).also { trackDao.upsertTrack(it) }
                    }
                if (found == null) missing++ else songs++
                found?.trackId
            }
            playlistDao.addTracksToPlaylist(playlistId, ids)
        }
        if (backup.taste.isNotBlank() && preferences.taste.value.isEmpty) {
            preferences.setTaste(MusicTaste.decode(backup.taste))
        }
        return RestoreSummary(backup.playlists.size, songs, missing)
    }

    /** Reads a backup; throws [IllegalArgumentException] for a file that isn't one. */
    fun parse(text: String): LibraryBackupFile {
        val file = runCatching { json.decodeFromString(LibraryBackupFile.serializer(), text) }
            .getOrElse { throw IllegalArgumentException("That file isn't an Audiofy backup.") }
        if (file.format > LibraryBackupFile.FORMAT) throw IllegalArgumentException("This backup is from a newer Audiofy. Update the app first.")
        return file
    }

    companion object {
        fun toBackupSong(t: TrackEntity) = BackupSong(
            title = t.title,
            artist = t.artist,
            album = t.album,
            durationMs = t.durationMs,
            videoId = StreamTracks.videoIdOf(t.trackId, t.sourceUrl),
            coverUrl = t.artworkUri?.takeIf { it.startsWith("http") }
        )
    }
}
