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
        assertEquals(AudiofyPalettes.GlassPurple, AudiofyPalettes.byId("does-not-exist"))
        assertEquals(AudiofyPalettes.GlassPurple, AudiofyPalettes.byId(null))
        assertEquals(AudiofyPalettes.GlassPurple, AudiofyPalettes.Default)
    }

    @Test
    fun `older theme choices move to the closest calm theme`() {
        // 1.x looks
        assertEquals("glass_purple", AudiofyPalettes.migrateId("purple_night"))
        assertEquals("glass_midnight", AudiofyPalettes.migrateId("midnight"))
        assertEquals("glass_paper", AudiofyPalettes.migrateId("paper"))
        assertEquals("glass_forest", AudiofyPalettes.migrateId("forest"))
        assertEquals("glass_mint", AudiofyPalettes.migrateId("mint"))
        // 2.0 Aqua themes (removed in 2.1)
        assertEquals("glass_paper", AudiofyPalettes.migrateId("aqua_light"))
        assertEquals("glass_midnight", AudiofyPalettes.migrateId("aqua_dark"))
        assertEquals("glass_purple", AudiofyPalettes.migrateId(null))
    }

    @Test
    fun `five calm glass themes and two solid ones, none with water`() {
        assertEquals(
            listOf("glass_purple", "glass_midnight", "glass_paper", "glass_forest", "glass_mint", "solid_forest", "solid_midnight"),
            AudiofyPalettes.all.map { it.id }
        )
        AudiofyPalettes.all.forEach { p ->
            assertEquals(p, AudiofyPalettes.byId(p.id))
            assertFalse(p.liquid)
            assertEquals(if (p.solid) 0 else 3, p.orbs.size)
        }
    }

    @Test
    fun `solid themes use flat colours only`() {
        listOf(AudiofyPalettes.SolidForest, AudiofyPalettes.SolidMidnight).forEach { p ->
            assertTrue(p.solid)
            assertEquals(p.glassTop, p.glassBottom)
            assertEquals(p.pillTop, p.pillBottom)
            assertEquals(p.rimTop, p.rimBottom)
            assertEquals(p.bg, p.headerGlow)
            assertEquals(p.bg, p.gradientMid)
            assertEquals(p.accent, p.accentGlow)
        }
        // Forest Solid: green first, black second. Midnight Solid: white first, black second.
        assertFalse(AudiofyPalettes.SolidForest.isLight)
        assertTrue(AudiofyPalettes.SolidMidnight.isLight)
        assertEquals(androidx.compose.ui.graphics.Color.Black, AudiofyPalettes.SolidMidnight.pillTop)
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
