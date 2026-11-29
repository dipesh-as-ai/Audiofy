package com.audiofy.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Every colour the UI uses. The legacy names below (ObsidianBg, PurplePrimary, …) read from the
 * active palette, so switching theme recolours every screen without touching call sites.
 */
@Immutable
data class AudiofyPalette(
    val id: String,
    val displayName: String,
    val isLight: Boolean,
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
    val error: Color
)

object AudiofyPalettes {
    val PurpleNight = AudiofyPalette(
        id = "purple_night", displayName = "Purple Night", isLight = false,
        bg = Color(0xFF09090B), surface = Color(0xFF121217), surfaceElevated = Color(0xFF1C1B24),
        border = Color(0xFF272732),
        accent = Color(0xFF7C3AED), accentGlow = Color(0xFFA855F7), accentSoft = Color(0xFFC084FC),
        accentDeep = Color(0xFF2E1065), headerGlow = Color(0xFF4C1D95), gradientMid = Color(0xFF1A0E33),
        badgeText = Color(0xFFDDD6FE), onAccent = Color(0xFFFFFFFF),
        textPrimary = Color(0xFFFAFAFA), textSecondary = Color(0xFFA1A1AA), textMuted = Color(0xFF71717A),
        error = Color(0xFFF87171)
    )

    val Midnight = AudiofyPalette(
        id = "midnight", displayName = "Midnight", isLight = false,
        bg = Color(0xFF000000), surface = Color(0xFF111111), surfaceElevated = Color(0xFF1C1C1C),
        border = Color(0xFF2A2A2A),
        accent = Color(0xFFFFFFFF), accentGlow = Color(0xFFFFFFFF), accentSoft = Color(0xFFD4D4D4),
        accentDeep = Color(0xFF262626), headerGlow = Color(0xFF2E2E2E), gradientMid = Color(0xFF141414),
        badgeText = Color(0xFFF5F5F5), onAccent = Color(0xFF000000),
        textPrimary = Color(0xFFFAFAFA), textSecondary = Color(0xFFA3A3A3), textMuted = Color(0xFF737373),
        error = Color(0xFFF87171)
    )

    val Paper = AudiofyPalette(
        id = "paper", displayName = "Paper", isLight = true,
        bg = Color(0xFFFFFFFF), surface = Color(0xFFF4F4F5), surfaceElevated = Color(0xFFEAEAEC),
        border = Color(0xFFD9D9DE),
        accent = Color(0xFF111111), accentGlow = Color(0xFF000000), accentSoft = Color(0xFF3F3F46),
        accentDeep = Color(0xFFE4E4E7), headerGlow = Color(0xFFE4E4E7), gradientMid = Color(0xFFF4F4F5),
        badgeText = Color(0xFF18181B), onAccent = Color(0xFFFFFFFF),
        textPrimary = Color(0xFF09090B), textSecondary = Color(0xFF52525B), textMuted = Color(0xFF71717A),
        error = Color(0xFFDC2626)
    )

    val Forest = AudiofyPalette(
        id = "forest", displayName = "Forest", isLight = false,
        bg = Color(0xFF060A07), surface = Color(0xFF0F1611), surfaceElevated = Color(0xFF17211A),
        border = Color(0xFF223026),
        accent = Color(0xFF22C55E), accentGlow = Color(0xFF4ADE80), accentSoft = Color(0xFF86EFAC),
        accentDeep = Color(0xFF0F3D22), headerGlow = Color(0xFF14532D), gradientMid = Color(0xFF0C2416),
        badgeText = Color(0xFFDCFCE7), onAccent = Color(0xFF03140A),
        textPrimary = Color(0xFFFAFAFA), textSecondary = Color(0xFFA1A1AA), textMuted = Color(0xFF71717A),
        error = Color(0xFFF87171)
    )

    val Mint = AudiofyPalette(
        id = "mint", displayName = "Mint", isLight = true,
        bg = Color(0xFFFFFFFF), surface = Color(0xFFF2FAF4), surfaceElevated = Color(0xFFE6F4EA),
        border = Color(0xFFCFE6D6),
        accent = Color(0xFF15803D), accentGlow = Color(0xFF15803D), accentSoft = Color(0xFF166534),
        accentDeep = Color(0xFFDCFCE7), headerGlow = Color(0xFFBBF7D0), gradientMid = Color(0xFFECFDF3),
        badgeText = Color(0xFF14532D), onAccent = Color(0xFFFFFFFF),
        textPrimary = Color(0xFF0A0A0A), textSecondary = Color(0xFF4B5563), textMuted = Color(0xFF6B7280),
        error = Color(0xFFDC2626)
    )

    val all: List<AudiofyPalette> = listOf(PurpleNight, Midnight, Paper, Forest, Mint)

    fun byId(id: String?): AudiofyPalette = all.firstOrNull { it.id == id } ?: PurpleNight
}

val LocalAudiofyPalette = staticCompositionLocalOf { AudiofyPalettes.PurpleNight }

// Legacy colour names, now theme-aware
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
