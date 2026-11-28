package com.audiofy.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val AudiofyDarkColorScheme = darkColorScheme(
    primary = PurplePrimary,
    onPrimary = TextPrimary,
    primaryContainer = PurpleDeep,
    onPrimaryContainer = PurpleBadgeText,
    secondary = PurpleGlow,
    onSecondary = ObsidianBg,
    secondaryContainer = ObsidianSurfaceElevated,
    onSecondaryContainer = TextPrimary,
    tertiary = PurpleSoft,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = ObsidianBorder,
    error = StatusError,
    onError = ObsidianBg
)

@Composable
fun AudiofyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AudiofyDarkColorScheme,
        typography = AudiofyTypography,
        content = content
    )
}
