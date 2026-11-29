package com.audiofy.app.data.storage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackTextHeuristicsTest {

    @Test
    fun `splits artist and title from video style names`() {
        assertEquals("SAINt JHN" to "Roses (Imanbek Remix)", TrackTextHeuristics.splitArtistTitle("SAINt JHN - Roses (Imanbek Remix)"))
        assertEquals("Ryanded and HVREM" to "paradise", TrackTextHeuristics.splitArtistTitle("Ryanded and HVREM - paradise"))
        assertEquals("Alan Walker" to "Faded", TrackTextHeuristics.splitArtistTitle("「Nightcore」 → Alan Walker - Faded (Lyrics)"))
    }

    @Test
    fun `returns null when there is no separator`() {
        assertNull(TrackTextHeuristics.splitArtistTitle("FASHION"))
        assertNull(TrackTextHeuristics.splitArtistTitle("Hyphen-ated-word"))
    }

    @Test
    fun `cleans nightcore and lyric video noise`() {
        assertEquals("Enemy", TrackTextHeuristics.cleanTitle("Nightcore - Enemy - (Lyrics)"))
        assertEquals("Die Young", TrackTextHeuristics.cleanTitle("Nightcore - Die Young"))
        assertEquals("Blinding Lights", TrackTextHeuristics.cleanTitle("Blinding Lights [Official Music Video]"))
        assertEquals("Song", TrackTextHeuristics.cleanTitle("Song (sped up)"))
    }

    @Test
    fun `resolves artist from title only when the artist is unknown`() {
        assertEquals("The Weeknd" to "Starboy", TrackTextHeuristics.resolveArtistTitle("The Weeknd", "Starboy (Official Audio)"))
        assertEquals("darkvidez" to "The Hills", TrackTextHeuristics.resolveArtistTitle("Unknown Artist", "darkvidez - The Hills"))
        assertEquals("" to "FASHION", TrackTextHeuristics.resolveArtistTitle("<unknown>", "FASHION"))
    }

    @Test
    fun `recognises Audiofy download folders`() {
        assertTrue(TrackTextHeuristics.isAudiofyPath("/storage/emulated/0/Music/Audiofy/Singles/a.m4a"))
        assertTrue(TrackTextHeuristics.isAudiofyPath("Download/Audiofy/Mix/b.mp4"))
        assertFalse(TrackTextHeuristics.isAudiofyPath("/storage/emulated/0/Music/Other/c.mp3"))
    }

    @Test
    fun `lookup strips edits, remixes and speed tags but display split keeps them`() {
        val raw = "Sickick - Infected (Edit by me) Slowed + Reverb"
        assertEquals("Sickick" to "Infected", TrackTextHeuristics.lookupCandidates("xenya", raw).first())
        assertEquals("xenya" to "Sickick - Infected", TrackTextHeuristics.lookupCandidates("xenya", raw)[1])
        assertEquals("Roses", TrackTextHeuristics.searchTitle("Roses (Imanbek Remix)"))
        assertEquals("SAINt JHN" to "Roses (Imanbek Remix)", TrackTextHeuristics.splitArtistTitle("SAINt JHN - Roses (Imanbek Remix)"))
        assertEquals(listOf("NEFFEX" to "Crown", "" to "Crown"), TrackTextHeuristics.lookupCandidates("NEFFEX", "Crown"))
    }
}
