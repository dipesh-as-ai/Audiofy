package com.audiofy.app.data.finder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SongVariantsTest {

    @Test
    fun `slowed, reverb, sped up, nightcore, 8D and bass boosted uploads are re-uploads`() {
        listOf(
            "Moonlight (Slowed + Reverb)",
            "Moonlight slowed and reverb",
            "Moonlight - Super Slowed",
            "Moonlight slowed down",
            "Moonlight (Sped Up)",
            "Moonlight speed up",
            "Nightcore - Moonlight",
            "Moonlight 8D Audio",
            "Moonlight [Bass Boosted]",
            "Moonlight slowed+reverb"
        ).forEach { assertTrue(it, SongVariants.isSpeedVariant(it)) }
    }

    @Test
    fun `lo-fi flips of a song are variants, lo-fi genre tracks are not`() {
        assertTrue(SongVariants.isSpeedVariant("Kesariya (Lofi)"))
        assertTrue(SongVariants.isSpeedVariant("Tum Hi Ho - Lofi"))
        assertTrue(SongVariants.isSpeedVariant("Kesariya lofi mix"))
        assertTrue(SongVariants.isSpeedVariant("Kesariya Lofi"))
        assertFalse(SongVariants.isSpeedVariant("lofi hip hop beats to study to"))
        assertFalse(SongVariants.isSpeedVariant("Lofi Girl beats"))
    }

    @Test
    fun `ordinary titles are not variants`() {
        listOf("Moonlight", "Live Forever", "Speed of Light", "Slow Dancing in the Dark", "Remember the Name")
            .forEach { assertFalse(it, SongVariants.isSpeedVariant(it)) }
    }

    @Test
    fun `re-upload channels are recognised, real artists are not`() {
        assertTrue(SongVariants.isUploaderChannel("Slowed Vibes"))
        assertTrue(SongVariants.isUploaderChannel("Nightcore Hub"))
        assertTrue(SongVariants.isUploaderChannel("8D Tunes"))
        assertFalse(SongVariants.isUploaderChannel("XXXTENTACION"))
        assertFalse(SongVariants.isUploaderChannel("Lofi Girl"))
    }

    @Test
    fun `every version of a song shares a title key, other songs do not`() {
        val base = SongVariants.baseTitleKey("Moonlight")
        assertEquals("moonlight", base)
        listOf(
            "Moonlight (Slowed + Reverb)",
            "Moonlight - Sped Up",
            "XXXTENTACION - Moonlight (Slowed)",
            "Moonlight (Official Audio)",
            "Moonlight (feat. Someone)",
            "Moonlight lofi"
        ).forEach { assertTrue(it, SongVariants.sameSong("Moonlight", it)) }
        assertFalse(SongVariants.sameSong("Moonlight", "SAD!"))
        assertFalse(SongVariants.sameSong("Kesariya - From \"Brahmastra\"", "Deva Deva - From \"Brahmastra\""))
    }

    @Test
    fun `version labels name the version`() {
        assertEquals("Original", SongVariants.versionLabel("Moonlight"))
        assertEquals("Slowed + Reverb", SongVariants.versionLabel("Moonlight (Slowed + Reverb)"))
        assertEquals("Sped up", SongVariants.versionLabel("Moonlight (Sped Up)"))
        assertEquals("Remix", SongVariants.versionLabel("Moonlight (DJ Remix)"))
        assertEquals("Live", SongVariants.versionLabel("Moonlight (Live)"))
        assertEquals("Lo-fi", SongVariants.versionLabel("Kesariya (Lofi)"))
    }

    @Test
    fun `asking for a variant in the query turns the filter off`() {
        assertTrue(SongVariants.queryWantsVariant("kesariya slowed"))
        assertTrue(SongVariants.queryWantsVariant("nightcore songs"))
        assertFalse(SongVariants.queryWantsVariant("kesariya"))
    }
}
