package com.audiofy.app.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.audiofy.app.R

/**
 * Every colour the UI uses: the two Aqua Glass themes of Audiofy 2.0.
 *
 * The base tokens (bg, surface, accent, text…) feed Material components; the glass/water tokens
 * drive the hand-drawn glass surfaces in `ui/glass`. Glass is faked with gradients and rims (no
 * real-time blur), so these colours carry most of the look.
 */
@Immutable
data class AudiofyPalette(
    val id: String,
    val displayName: String,
    val isLight: Boolean,
    @DrawableRes val backgroundRes: Int,
    val bg: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val accent: Color,
    val accentGlow: Color,
    val accentSoft: Color,
    val accentDeep: Color,
    val headerGlow: Color,
    val gradientMid: Color,
    val badgeText: Color,
    val onAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val error: Color,
    // Glass surfaces
    val glassTop: Color,
    val glassBottom: Color,
    val rimTop: Color,
    val rimBottom: Color,
    val highlight: Color,
    /** Luminous halo (dark) or soft coloured drop shadow (light). */
    val glow: Color,
    // Water inside glass
    val waterTop: Color,
    val waterBottom: Color,
    val waterCrest: Color,
    val bubble: Color,
    // Selected / primary pill ("Songs", "Imported", "Sign in")
    val pillTop: Color,
    val pillBottom: Color,
    val onPill: Color,
    val divider: Color,
    /** Small dark tag behind light text, e.g. the PREVIEW and "For you" badges. */
    val tagBg: Color,
    val onTag: Color
)

object AudiofyPalettes {
    /** Aqua Glass: the default, light, aqua water theme. */
    val AquaLight = AudiofyPalette(
        id = "aqua_light", displayName = "Aqua Glass", isLight = true,
        backgroundRes = R.drawable.aqua_bg_light,
        bg = Color(0xFFDDF4FA), surface = Color(0xFFEAF8FC), surfaceElevated = Color(0xFFF5FCFE),
        border = Color(0xFFB9E1ED),
        accent = Color(0xFF0F7A99), accentGlow = Color(0xFF0F7A99), accentSoft = Color(0xFF0B6683),
        accentDeep = Color(0xFFCDEDF6), headerGlow = Color(0xFFBDE9F5), gradientMid = Color(0xFFD7F2F9),
        badgeText = Color(0xFF0B3446), onAccent = Color(0xFFFFFFFF),
        textPrimary = Color(0xFF0B3446), textSecondary = Color(0xFF2B596C), textMuted = Color(0xFF4F7686),
        error = Color(0xFFB42318),
        glassTop = Color(0xA6FFFFFF), glassBottom = Color(0x47FFFFFF),
        rimTop = Color(0xF2FFFFFF), rimBottom = Color(0x8C7FCFE6),
        highlight = Color(0xE6FFFFFF), glow = Color(0x332A9BC0),
        waterTop = Color(0x668FDDF2), waterBottom = Color(0xB33AB3DB), waterCrest = Color(0xD9FFFFFF),
        bubble = Color(0xCCFFFFFF),
        pillTop = Color(0xFF1B8FB2), pillBottom = Color(0xFF0B6D8A), onPill = Color(0xFFFFFFFF),
        divider = Color(0x335B9DB2),
        tagBg = Color(0xCC0F4D62), onTag = Color(0xFFFFFFFF)
    )

    /** Aqua Glass Black + White: dark, silver liquid glass with luminous rims. */
    val AquaDark = AudiofyPalette(
        id = "aqua_dark", displayName = "Black + White", isLight = false,
        backgroundRes = R.drawable.aqua_bg_dark,
        bg = Color(0xFF040506), surface = Color(0xFF101214), surfaceElevated = Color(0xFF1A1D20),
        border = Color(0xFF3A3F44),
        accent = Color(0xFFFFFFFF), accentGlow = Color(0xFFFFFFFF), accentSoft = Color(0xFFE6EBEF),
        accentDeep = Color(0xFF24282C), headerGlow = Color(0xFF2A2E33), gradientMid = Color(0xFF111315),
        badgeText = Color(0xFFF2F4F6), onAccent = Color(0xFF0A0A0A),
        textPrimary = Color(0xFFFFFFFF), textSecondary = Color(0xFFC9CED3), textMuted = Color(0xFF9AA0A6),
        error = Color(0xFFF87171),
        glassTop = Color(0x2EFFFFFF), glassBottom = Color(0x0AFFFFFF),
        rimTop = Color(0xF2FFFFFF), rimBottom = Color(0x66FFFFFF),
        highlight = Color(0xF2FFFFFF), glow = Color(0x59FFFFFF),
        waterTop = Color(0x14FFFFFF), waterBottom = Color(0x5CFFFFFF), waterCrest = Color(0xD9FFFFFF),
        bubble = Color(0xB3FFFFFF),
        pillTop = Color(0xFFFFFFFF), pillBottom = Color(0xFFC9D0D6), onPill = Color(0xFF0A0A0A),
        divider = Color(0x33FFFFFF),
        tagBg = Color(0x99000000), onTag = Color(0xFFFFFFFF)
    )

    val all: List<AudiofyPalette> = listOf(AquaLight, AquaDark)

    /** Ids from 1.x themes map to the closest Aqua theme so nobody's choice is lost. */
    fun migrateId(id: String?): String = when (id) {
        AquaLight.id, AquaDark.id -> id
        "purple_night", "midnight", "forest" -> AquaDark.id
        else -> AquaLight.id // null, "paper", "mint", unknown
    }

    fun byId(id: String?): AudiofyPalette = migrateId(id).let { m -> all.first { it.id == m } }
}

val LocalAudiofyPalette = staticCompositionLocalOf { AudiofyPalettes.AquaLight }

/** Shorthand for the active palette inside composables. */
val Aqua: AudiofyPalette @Composable @ReadOnlyComposable get() = LocalAudiofyPalette.current

// Legacy colour names (1.x call sites), now reading the Aqua palette
val ObsidianBg: Color @Composable @ReadOnlyComposable get() = LocalAudiofyPalette.current.bg
val ObsidianSurface: Color @Composable @ReadOnlyComposable get() = LocalAudiofyPalette.current.surface
val ObsidianSurfaceElevated: Color @Composable @ReadOnlyComposable get() = LocalAudiofyPalette.current.surfaceElevated
val ObsidianBorder: Color @Composable @ReadOnlyComposable get() = LocalAudiofyPalette.current.border

val PurplePrimary: Color @Composable @ReadOnlyComposable get() = LocalAudiofyPalette.current.accent
val PurpleGlow: Color @Composable @ReadOnlyComposable get() = LocalAudiofyPalette.current.accentGlow
val PurpleSoft: Color @Composable @ReadOnlyComposable get() = LocalAudiofyPalette.current.accentSoft
val PurpleDeep: Color @Composable @ReadOnlyComposable get() = LocalAudiofyPalette.current.accentDeep
val PurpleHeaderGlow: Color @Composable @ReadOnlyComposable get() = LocalAudiofyPalette.current.headerGlow
val PurpleBadgeText: Color @Composable @ReadOnlyComposable get() = LocalAudiofyPalette.current.badgeText
val GradientMid: Color @Composable @ReadOnlyComposable get() = LocalAudiofyPalette.current.gradientMid

/** Text and icons drawn on an accent-filled surface (buttons, selected chips, play FAB). */
val OnAccent: Color @Composable @ReadOnlyComposable get() = LocalAudiofyPalette.current.onAccent

val TextPrimary: Color @Composable @ReadOnlyComposable get() = LocalAudiofyPalette.current.textPrimary
val TextSecondary: Color @Composable @ReadOnlyComposable get() = LocalAudiofyPalette.current.textSecondary
val TextMuted: Color @Composable @ReadOnlyComposable get() = LocalAudiofyPalette.current.textMuted

val StatusError: Color @Composable @ReadOnlyComposable get() = LocalAudiofyPalette.current.error
val StatusCached = Color(0xFF38BDF8)
