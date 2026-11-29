package com.audiofy.app.data.share

import com.audiofy.app.data.local.AudiofyDatabase
import com.audiofy.app.data.model.SpotifyEntityType
import com.audiofy.app.data.update.UpdateChecker
import com.audiofy.app.ui.components.releaseNoteLines
import com.audiofy.app.ui.screens.PlaylistReorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareAndUpdateTest {

    private val songs = listOf(
        SharedSong("Blinding Lights", "The Weeknd", 200_000, "4NRXx6U8ABQ"),
        SharedSong("नैना ✨ (Lo-fi)", "Arijit Singh", 245_000, null),
        SharedSong("Crown", "NEFFEX", 235_000, "dQw4w9WgXcQ")
    )

    @Test
    fun `share link round-trips playlist with unicode and optional video ids`() {
        val link = ShareLinkCodec.encode(SharedCollection(isPlaylist = true, name = "Road Trip 🚗", songs = songs))
        assertTrue(link.startsWith("https://dipesh-as-ai.github.io/Audiofy/s/#"))
        assertTrue(ShareLinkCodec.isShareLink(link))

        val decoded = ShareLinkCodec.decode(link)!!
        assertTrue(decoded.isPlaylist)
        assertEquals("Road Trip 🚗", decoded.name)
        assertEquals(songs, decoded.songs)
    }

    @Test
    fun `app scheme links and links inside shared text decode too`() {
        val link = ShareLinkCodec.encode(SharedCollection(isPlaylist = false, name = "Crown", songs = songs.takeLast(1)))
        val payload = link.substringAfter('#')
        assertEquals("Crown", ShareLinkCodec.decode("audiofy://s/$payload")!!.name)
        val text = "🎧 Crown by NEFFEX. Open it in Audiofy: $link"
        assertEquals(link, ShareLinkCodec.extractLink(text))
    }

    @Test
    fun `metadata uses exact video when known and searches otherwise`() {
        val link = ShareLinkCodec.encode(SharedCollection(true, "Mix", songs))
        val meta = ShareLinkCodec.toMetadata(ShareLinkCodec.decode(link)!!, link)
        assertEquals(SpotifyEntityType.PLAYLIST, meta.type)
        assertTrue(meta.id.startsWith("share_"))
        assertEquals("https://www.youtube.com/watch?v=4NRXx6U8ABQ", meta.tracks[0].trackUrl)
        assertEquals("yt_4NRXx6U8ABQ", meta.tracks[0].trackId)
        assertEquals("", meta.tracks[1].trackUrl) // no video id: recipient's app searches by title/artist
        assertEquals("4:05", meta.tracks[1].durationStr)
        assertEquals(listOf(1, 2, 3), meta.tracks.map { it.index })
    }

    @Test
    fun `share links cap at 300 songs`() {
        val many = (1..450).map { SharedSong("Song $it", "Artist", 180_000) }
        val decoded = ShareLinkCodec.decode(ShareLinkCodec.encode(SharedCollection(true, "Huge", many)))!!
        assertEquals(ShareLinkCodec.MAX_SONGS, decoded.songs.size)
    }

    @Test
    fun `tampered, truncated or foreign links are rejected`() {
        val link = ShareLinkCodec.encode(SharedCollection(true, "Mix", songs))
        assertNull(ShareLinkCodec.decode(link.dropLast(12)))
        assertNull(ShareLinkCodec.decode("https://dipesh-as-ai.github.io/Audiofy/s/#not-base64!!"))
        assertNull(ShareLinkCodec.decode("https://dipesh-as-ai.github.io/Audiofy/s/"))
        assertNull(ShareLinkCodec.extractLink("https://open.spotify.com/playlist/abc"))
    }

    @Test
    fun `reorder moves one song and keeps the rest in order`() {
        val list = listOf("a", "b", "c", "d", "e")
        assertEquals(listOf("b", "c", "d", "a", "e"), PlaylistReorder.move(list, 0, 3))
        assertEquals(listOf("a", "e", "b", "c", "d"), PlaylistReorder.move(list, 4, 1))
        assertEquals(list, PlaylistReorder.move(list, 2, 2))
        assertEquals(list, PlaylistReorder.move(list, 9, 1))
    }

    @Test
    fun `github digest parsing accepts only sha256 hex`() {
        val hex = "dc7cc5690689c3257080f3db116cf784822dbaacc524b0edec8d35a5d12cb1e3"
        assertEquals(hex, UpdateChecker.parseDigest("sha256:$hex"))
        assertEquals(hex, UpdateChecker.parseDigest("SHA256:${hex.uppercase()}"))
        assertEquals("", UpdateChecker.parseDigest("sha1:abc"))
        assertEquals("", UpdateChecker.parseDigest(null))
    }

    @Test
    fun `whats new shows the changes and skips install boilerplate`() {
        val notes = """
            ## What's new in 1.2.0

            - **Share playlists** with a link
            - Drag songs to [reorder](https://example.com)

            ## Install
            1. Download
        """.trimIndent()
        val lines = releaseNoteLines(notes).map { it.text }
        assertEquals(listOf("What's new in 1.2.0", "•  Share playlists with a link", "•  Drag songs to reorder"), lines)
    }

    @Test
    fun `migration 2 to 3 only adds the nullable sourceUrl column`() {
        assertEquals("ALTER TABLE tracks ADD COLUMN sourceUrl TEXT", AudiofyDatabase.MIGRATION_2_3_SQL)
        assertEquals(2, AudiofyDatabase.MIGRATION_2_3.startVersion)
        assertEquals(3, AudiofyDatabase.MIGRATION_2_3.endVersion)
    }
}
