package com.audiofy.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import com.audiofy.app.ui.glass.Effects
import com.audiofy.app.ui.glass.LocalEffects
import com.audiofy.app.ui.glass.LocalWaterClock
import com.audiofy.app.ui.glass.rememberWaterClock

private fun AudiofyPalette.toColorScheme(): ColorScheme {
    val base = if (isLight) lightColorScheme() else darkColorScheme()
    return base.copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = accentDeep,
        onPrimaryContainer = badgeText,
        secondary = accentGlow,
        onSecondary = onAccent,
        secondaryContainer = surfaceElevated,
        onSecondaryContainer = textPrimary,
        tertiary = accentSoft,
        background = bg,
        onBackground = textPrimary,
        surface = surface,
        onSurface = textPrimary,
        surfaceVariant = surfaceElevated,
        onSurfaceVariant = textSecondary,
        surfaceContainer = surface,
        surfaceContainerHigh = surfaceElevated,
        surfaceContainerHighest = surfaceElevated,
        surfaceContainerLow = surface,
        outline = border,
        outlineVariant = border,
        error = error,
        onError = bg
    )
}

@Composable
fun AudiofyTheme(
    palette: AudiofyPalette = AudiofyPalettes.Default,
    effects: Effects = Effects.Full,
    content: @Composable () -> Unit
) {
    val scheme = remember(palette) { palette.toColorScheme() }
    val typography = remember(palette) { audiofyTypography(palette) }
    val waterClock = rememberWaterClock(running = effects.motion && palette.liquid)
    CompositionLocalProvider(
        LocalAudiofyPalette provides palette,
        LocalEffects provides effects,
        LocalWaterClock provides waterClock
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = typography,
            content = content
        )
    }
}
