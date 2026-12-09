package com.audiofy.app.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.audiofy.app.R

/**
 * Every colour the UI uses: the two Aqua liquid-glass themes and the five calm glass themes.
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
    val onTag: Color,
    /**
     * true: Aqua liquid glass (flowing water, bubbles, glow, moving background).
     * false: calm glass, frosted panels with a crisp rim over a still backdrop, no water or motion.
     */
    val liquid: Boolean = true,
    /** Calm glass backdrop: soft colour orbs (alpha included) placed by AquaBackground. */
    val orbs: List<Color> = emptyList(),
    /** Flat colours only: no gradients, sheen or glow anywhere (Forest Solid, Midnight Solid). */
    val solid: Boolean = false
)

object AudiofyPalettes {
    // ---- Calm glass: the app's five looks, frosted glass with no water and no motion ----

    private fun calm(
        id: String, name: String, light: Boolean,
        bg: Color, surface: Color, surfaceElevated: Color, border: Color,
        accent: Color, accentGlow: Color, accentSoft: Color, accentDeep: Color,
        headerGlow: Color, gradientMid: Color, badgeText: Color, onAccent: Color,
        textPrimary: Color, textSecondary: Color, textMuted: Color, error: Color,
        pillTop: Color, pillBottom: Color, onPill: Color, tagBg: Color,
        rimBottom: Color, orbs: List<Color>
    ) = AudiofyPalette(
        id = id, displayName = name, isLight = light, backgroundRes = 0,
        bg = bg, surface = surface, surfaceElevated = surfaceElevated, border = border,
        accent = accent, accentGlow = accentGlow, accentSoft = accentSoft, accentDeep = accentDeep,
        headerGlow = headerGlow, gradientMid = gradientMid, badgeText = badgeText, onAccent = onAccent,
        textPrimary = textPrimary, textSecondary = textSecondary, textMuted = textMuted, error = error,
        glassTop = if (light) Color(0xBFFFFFFF) else Color(0x24FFFFFF),
        glassBottom = if (light) Color(0x94FFFFFF) else Color(0x0DFFFFFF),
        rimTop = if (light) Color(0xFFFFFFFF) else Color(0x73FFFFFF),
        rimBottom = rimBottom,
        highlight = if (light) Color(0xFFFFFFFF) else Color(0x59FFFFFF),
        glow = Color.Transparent,
        waterTop = Color.Transparent, waterBottom = Color.Transparent, waterCrest = Color.Transparent,
        bubble = Color.Transparent,
        pillTop = pillTop, pillBottom = pillBottom, onPill = onPill,
        divider = if (light) Color(0x1F000000) else Color(0x1FFFFFFF),
        tagBg = tagBg, onTag = Color(0xFFFFFFFF),
        liquid = false, orbs = orbs
    )

    val GlassPurple = calm(
        "glass_purple", "Purple", light = false,
        bg = Color(0xFF09090B), surface = Color(0xFF121217), surfaceElevated = Color(0xFF1C1B24), border = Color(0xFF272732),
        accent = Color(0xFF7C3AED), accentGlow = Color(0xFFA855F7), accentSoft = Color(0xFFC084FC), accentDeep = Color(0xFF2E1065),
        headerGlow = Color(0xFF4C1D95), gradientMid = Color(0xFF1A0E33), badgeText = Color(0xFFDDD6FE), onAccent = Color(0xFFFFFFFF),
        textPrimary = Color(0xFFFAFAFA), textSecondary = Color(0xFFA1A1AA), textMuted = Color(0xFF71717A), error = Color(0xFFF87171),
        pillTop = Color(0xFF8B5CF6), pillBottom = Color(0xFF6D28D9), onPill = Color(0xFFFFFFFF), tagBg = Color(0xB34C1D95),
        rimBottom = Color(0x29C4B5FD),
        orbs = listOf(Color(0x807C3AED), Color(0x994C1D95), Color(0x40A855F7))
    )

    val GlassMidnight = calm(
        "glass_midnight", "Midnight", light = false,
        bg = Color(0xFF000000), surface = Color(0xFF111111), surfaceElevated = Color(0xFF1C1C1C), border = Color(0xFF2A2A2A),
        accent = Color(0xFFFFFFFF), accentGlow = Color(0xFFFFFFFF), accentSoft = Color(0xFFD4D4D4), accentDeep = Color(0xFF262626),
        headerGlow = Color(0xFF2E2E2E), gradientMid = Color(0xFF141414), badgeText = Color(0xFFF5F5F5), onAccent = Color(0xFF000000),
        textPrimary = Color(0xFFFAFAFA), textSecondary = Color(0xFFA3A3A3), textMuted = Color(0xFF737373), error = Color(0xFFF87171),
        pillTop = Color(0xFFFFFFFF), pillBottom = Color(0xFFD4D4D4), onPill = Color(0xFF000000), tagBg = Color(0x99000000),
        rimBottom = Color(0x1FFFFFFF),
        orbs = listOf(Color(0x2EFFFFFF), Color(0x26A3A3A3), Color(0x14FFFFFF))
    )

    val GlassPaper = calm(
        "glass_paper", "Paper", light = true,
        bg = Color(0xFFF5F5F4), surface = Color(0xFFF4F4F5), surfaceElevated = Color(0xFFEAEAEC), border = Color(0xFFD9D9DE),
        accent = Color(0xFF111111), accentGlow = Color(0xFF000000), accentSoft = Color(0xFF3F3F46), accentDeep = Color(0xFFE4E4E7),
        headerGlow = Color(0xFFE4E4E7), gradientMid = Color(0xFFF4F4F5), badgeText = Color(0xFF18181B), onAccent = Color(0xFFFFFFFF),
        textPrimary = Color(0xFF09090B), textSecondary = Color(0xFF52525B), textMuted = Color(0xFF71717A), error = Color(0xFFDC2626),
        pillTop = Color(0xFF3F3F46), pillBottom = Color(0xFF111111), onPill = Color(0xFFFFFFFF), tagBg = Color(0xCC18181B),
        rimBottom = Color(0x24000000),
        orbs = listOf(Color(0xCCD6D3D1), Color(0x99E7E5E4), Color(0x59A8A29E))
    )

    val GlassForest = calm(
        "glass_forest", "Forest", light = false,
        bg = Color(0xFF060A07), surface = Color(0xFF0F1611), surfaceElevated = Color(0xFF17211A), border = Color(0xFF223026),
        accent = Color(0xFF22C55E), accentGlow = Color(0xFF4ADE80), accentSoft = Color(0xFF86EFAC), accentDeep = Color(0xFF0F3D22),
        headerGlow = Color(0xFF14532D), gradientMid = Color(0xFF0C2416), badgeText = Color(0xFFDCFCE7), onAccent = Color(0xFF03140A),
        textPrimary = Color(0xFFFAFAFA), textSecondary = Color(0xFFA1A1AA), textMuted = Color(0xFF71717A), error = Color(0xFFF87171),
        pillTop = Color(0xFF4ADE80), pillBottom = Color(0xFF22C55E), onPill = Color(0xFF03140A), tagBg = Color(0xB3052E16),
        rimBottom = Color(0x2986EFAC),
        orbs = listOf(Color(0x5922C55E), Color(0xB314532D), Color(0x400D9488))
    )

    val GlassMint = calm(
        "glass_mint", "Mint", light = true,
        bg = Color(0xFFF7FCF8), surface = Color(0xFFF2FAF4), surfaceElevated = Color(0xFFE6F4EA), border = Color(0xFFCFE6D6),
        accent = Color(0xFF15803D), accentGlow = Color(0xFF15803D), accentSoft = Color(0xFF166534), accentDeep = Color(0xFFDCFCE7),
        headerGlow = Color(0xFFBBF7D0), gradientMid = Color(0xFFECFDF3), badgeText = Color(0xFF14532D), onAccent = Color(0xFFFFFFFF),
        textPrimary = Color(0xFF0A0A0A), textSecondary = Color(0xFF4B5563), textMuted = Color(0xFF6B7280), error = Color(0xFFDC2626),
        pillTop = Color(0xFF16A34A), pillBottom = Color(0xFF15803D), onPill = Color(0xFFFFFFFF), tagBg = Color(0xCC14532D),
        rimBottom = Color(0x3315803D),
        orbs = listOf(Color(0xE6BBF7D0), Color(0xB3A7F3D0), Color(0x6686EFAC))
    )

    // ---- Solid: Forest and Midnight with their two colours swapped, flat fills, no gradients ----

    private fun solid(
        id: String, name: String, light: Boolean,
        bg: Color, surface: Color, surfaceElevated: Color, card: Color, border: Color, rim: Color,
        accent: Color, accentSoft: Color, accentDeep: Color, badgeText: Color, onAccent: Color,
        textPrimary: Color, textSecondary: Color, textMuted: Color, error: Color,
        pill: Color, onPill: Color, tagBg: Color, divider: Color
    ) = AudiofyPalette(
        id = id, displayName = name, isLight = light, backgroundRes = 0,
        bg = bg, surface = surface, surfaceElevated = surfaceElevated, border = border,
        accent = accent, accentGlow = accent, accentSoft = accentSoft, accentDeep = accentDeep,
        headerGlow = bg, gradientMid = bg, badgeText = badgeText, onAccent = onAccent,
        textPrimary = textPrimary, textSecondary = textSecondary, textMuted = textMuted, error = error,
        glassTop = card, glassBottom = card, rimTop = rim, rimBottom = rim,
        highlight = Color.Transparent, glow = Color.Transparent,
        waterTop = Color.Transparent, waterBottom = Color.Transparent, waterCrest = Color.Transparent,
        bubble = Color.Transparent,
        pillTop = pill, pillBottom = pill, onPill = onPill,
        divider = divider, tagBg = tagBg, onTag = Color(0xFFFFFFFF),
        liquid = false, orbs = emptyList(), solid = true
    )

    /** Dark green first, black second: green background, black cards and buttons. */
    val SolidForest = solid(
        "solid_forest", "Forest Solid", light = false,
        bg = Color(0xFF0B3D22), surface = Color(0xFF050806), surfaceElevated = Color(0xFF0A120D),
        card = Color(0xFF050806), border = Color(0xFF1F5A38), rim = Color(0xFF1F5A38),
        accent = Color(0xFF4ADE80), accentSoft = Color(0xFF86EFAC), accentDeep = Color(0xFF0B3D22),
        badgeText = Color(0xFFDCFCE7), onAccent = Color(0xFF03140A),
        textPrimary = Color(0xFFFAFAFA), textSecondary = Color(0xFFCFE3D6), textMuted = Color(0xFFA9C7B4), error = Color(0xFFFCA5A5),
        pill = Color(0xFF000000), onPill = Color(0xFF4ADE80), tagBg = Color(0xE6000000), divider = Color(0x29FFFFFF)
    )

    /** White first, jet black second: white background, solid black buttons, black outlines. */
    val SolidMidnight = solid(
        "solid_midnight", "Mono Light", light = true,
        bg = Color(0xFFFFFFFF), surface = Color(0xFFFFFFFF), surfaceElevated = Color(0xFFF2F2F2),
        card = Color(0xFFFFFFFF), border = Color(0xFF000000), rim = Color(0xFF000000),
        accent = Color(0xFF000000), accentSoft = Color(0xFF262626), accentDeep = Color(0xFFEDEDED),
        badgeText = Color(0xFF000000), onAccent = Color(0xFFFFFFFF),
        textPrimary = Color(0xFF000000), textSecondary = Color(0xFF333333), textMuted = Color(0xFF555555), error = Color(0xFFB91C1C),
        pill = Color(0xFF000000), onPill = Color(0xFFFFFFFF), tagBg = Color(0xE6000000), divider = Color(0x24000000)
    )

    val calmThemes: List<AudiofyPalette> get() = all

    val all: List<AudiofyPalette> = listOf(GlassPurple, GlassMidnight, GlassPaper, GlassForest, GlassMint, SolidForest, SolidMidnight)

    /** New installs. */
    val Default: AudiofyPalette get() = GlassPurple

    /**
     * Older saved ids map to the closest calm theme: the 1.x looks to their glass versions, and the
     * 2.0 Aqua themes (removed in 2.1) to Paper (light) and Midnight (black and white).
     */
    fun migrateId(id: String?): String = when {
        id != null && all.any { it.id == id } -> id
        id == "purple_night" -> GlassPurple.id
        id == "midnight" || id == "aqua_dark" -> GlassMidnight.id
        id == "paper" || id == "aqua_light" -> GlassPaper.id
        id == "forest" -> GlassForest.id
        id == "mint" -> GlassMint.id
        else -> Default.id
    }

    fun byId(id: String?): AudiofyPalette = migrateId(id).let { m -> all.first { it.id == m } }
}

val LocalAudiofyPalette = staticCompositionLocalOf { AudiofyPalettes.Default }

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
