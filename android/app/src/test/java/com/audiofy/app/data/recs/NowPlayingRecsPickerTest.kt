package com.audiofy.app.data.recs

import com.audiofy.app.playback.RadioCandidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NowPlayingRecsPickerTest {
    private var n = 0
    private fun c(title: String, artist: String) = RadioCandidate("vid%08d".format(++n).take(11), title, artist)

    private val seed = RecSeed("seedvideo01", "Moonlight", "XXXTENTACION")

    @Test
    fun `similar songs drop every version of the playing song and every re-upload`() {
        val picked = NowPlayingRecsPicker.similar(
            seed,
            listOf(
                c("Moonlight (Slowed + Reverb)", "Slowed Vibes"),
                c("Moonlight", "XXXTENTACION"),
                c("SAD!", "XXXTENTACION"),
                c("Lucid Dreams (Sped Up)", "Juice WRLD"),
                c("Lucid Dreams", "Juice WRLD"),
                c("Falling", "Some Nightcore Channel"),
                c("Jocelyn Flores", "XXXTENTACION")
            )
        )
        assertEquals(listOf("SAD!", "Lucid Dreams", "Jocelyn Flores"), picked.map { it.title })
    }

    @Test
    fun `similar songs keep one upload per song and two songs per artist`() {
        val picked = NowPlayingRecsPicker.similar(
            seed,
            listOf(
                c("SAD!", "XXXTENTACION"),
                c("SAD! (Official Audio)", "XXXTENTACION"),
                c("Jocelyn Flores", "XXXTENTACION"),
                c("Changes", "XXXTENTACION"),
                c("Lucid Dreams", "Juice WRLD")
            )
        )
        assertEquals(listOf("SAD!", "Jocelyn Flores", "Lucid Dreams"), picked.map { it.title })
    }

    @Test
    fun `not interested songs are skipped`() {
        val picked = NowPlayingRecsPicker.similar(
            seed,
            listOf(c("SAD!", "XXXTENTACION"), c("Lucid Dreams", "Juice WRLD")),
            notInterested = setOf(RecKeys.songKey("SAD!", "XXXTENTACION"))
        )
        assertEquals(listOf("Lucid Dreams"), picked.map { it.title })
    }

    @Test
    fun `other versions keep only this song, labelled, one per label`() {
        val versions = NowPlayingRecsPicker.versions(
            seed,
            listOf(
                c("Moonlight", "XXXTENTACION"), // the same thing that's playing
                c("Moonlight (Slowed + Reverb)", "Slowed Vibes"),
                c("Moonlight (Slowed + Reverb)", "Another Channel"),
                c("Moonlight (Slowed + Reverb)", "Third Channel"),
                c("XXXTENTACION - Moonlight (Sped Up)", "nightcore hub"),
                c("Moonlight (DJ Remix)", "XXXTENTACION"),
                c("Moonlight", "Ariana Grande"), // another artist's song with the same name
                c("SAD!", "XXXTENTACION")
            )
        )
        assertEquals(listOf("Slowed + Reverb", "Slowed + Reverb", "Sped up", "Remix"), versions.map { it.label })
        assertTrue(versions.none { it.candidate.artist == "Ariana Grande" })
    }

    @Test
    fun `when a re-upload is playing, the original comes first`() {
        val slowedSeed = RecSeed("seedvideo02", "Moonlight (Slowed)", "Slowed Vibes")
        val versions = NowPlayingRecsPicker.versions(
            slowedSeed,
            listOf(
                c("Moonlight (Sped Up)", "XXXTENTACION"),
                c("Moonlight", "XXXTENTACION")
            )
        )
        assertEquals(listOf("Original", "Sped up"), versions.map { it.label })
    }
}
