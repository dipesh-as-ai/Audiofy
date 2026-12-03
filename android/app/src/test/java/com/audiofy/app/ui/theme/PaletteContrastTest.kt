package com.audiofy.app.ui.theme

import androidx.compose.ui.graphics.Color
import com.audiofy.app.ui.glass.Effects
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class PaletteContrastTest {

    private fun channel(c: Float): Double =
        if (c <= 0.03928f) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

    private fun luminance(c: Color) = 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)

    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(luminance(a), luminance(b)).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    @Test
    fun `every theme keeps text readable`() {
        AudiofyPalettes.all.forEach { p ->
            assertTrue("${p.id}: text on background", contrast(p.textPrimary, p.bg) >= 7.0)
            assertTrue("${p.id}: secondary text on background", contrast(p.textSecondary, p.bg) >= 4.5)
            assertTrue("${p.id}: secondary text on surface", contrast(p.textSecondary, p.surface) >= 4.5)
            assertTrue("${p.id}: button text on accent", contrast(p.onAccent, p.accent) >= 4.5)
            assertTrue("${p.id}: accent icons on background", contrast(p.accentGlow, p.bg) >= 3.0)
            assertTrue("${p.id}: soft accent text on background", contrast(p.accentSoft, p.bg) >= 4.5)
            assertTrue("${p.id}: badge text on deep accent", contrast(p.badgeText, p.accentDeep) >= 4.5)
        }
    }

    @Test
    fun `pill labels and tags stay readable`() {
        AudiofyPalettes.all.forEach { p ->
            assertTrue("${p.id}: pill text (top)", contrast(p.onPill, p.pillTop) >= 3.0)
            assertTrue("${p.id}: pill text (bottom)", contrast(p.onPill, p.pillBottom) >= 4.5)
        }
    }

    @Test
    fun `theme ids are unique and unknown ids fall back to the default`() {
        assertEquals(AudiofyPalettes.all.size, AudiofyPalettes.all.map { it.id }.toSet().size)
        assertEquals(AudiofyPalettes.AquaLight, AudiofyPalettes.byId("does-not-exist"))
        assertEquals(AudiofyPalettes.AquaLight, AudiofyPalettes.byId(null))
        assertEquals(AudiofyPalettes.AquaDark, AudiofyPalettes.byId("aqua_dark"))
    }

    @Test
    fun `1x theme choices move to the closest Aqua theme`() {
        assertEquals("aqua_light", AudiofyPalettes.migrateId("paper"))
        assertEquals("aqua_light", AudiofyPalettes.migrateId("mint"))
        assertEquals("aqua_dark", AudiofyPalettes.migrateId("purple_night"))
        assertEquals("aqua_dark", AudiofyPalettes.migrateId("midnight"))
        assertEquals("aqua_dark", AudiofyPalettes.migrateId("forest"))
        assertEquals("aqua_light", AudiofyPalettes.migrateId(null))
    }

    @Test
    fun `effects drop to lite on weak phones, battery saver or by choice`() {
        val gb = 1024L * 1024 * 1024
        assertTrue(Effects.decide(userReduce = false, lowRamDevice = false, totalRamBytes = 8 * gb, powerSave = false).full)
        assertTrue(Effects.decide(false, false, totalRamBytes = 4 * gb - 300L * 1024 * 1024, powerSave = false).full) // "4 GB"
        assertFalse(Effects.decide(false, false, totalRamBytes = 3 * gb, powerSave = false).full)
        assertFalse(Effects.decide(false, lowRamDevice = true, totalRamBytes = 8 * gb, powerSave = false).full)
        assertFalse(Effects.decide(false, false, 8 * gb, powerSave = true).full)
        assertFalse(Effects.decide(userReduce = true, lowRamDevice = false, totalRamBytes = 8 * gb, powerSave = false).full)
        assertTrue(Effects.decide(false, false, totalRamBytes = 0L, powerSave = false).full) // unknown RAM: trust the phone
    }
}
