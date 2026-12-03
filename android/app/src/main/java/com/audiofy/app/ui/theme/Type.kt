package com.audiofy.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.audiofy.app.R

/** Figtree (OFL), one variable font file covering every weight the design uses. */
@OptIn(ExperimentalTextApi::class)
private fun figtree(weight: FontWeight) = Font(
    R.font.figtree,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
)

val Figtree = FontFamily(
    figtree(FontWeight.Normal),
    figtree(FontWeight.Medium),
    figtree(FontWeight.SemiBold),
    figtree(FontWeight.Bold),
    figtree(FontWeight.ExtraBold)
)

/** Type scale measured from the Aqua Glass mockups. */
fun audiofyTypography(palette: AudiofyPalette) = Typography(
    // Screen titles: "Good evening", "Explore", "Search", "Your Library"
    displaySmall = TextStyle(
        fontFamily = Figtree, fontWeight = FontWeight.ExtraBold,
        fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.6).sp, color = palette.textPrimary
    ),
    headlineLarge = TextStyle(
        fontFamily = Figtree, fontWeight = FontWeight.ExtraBold,
        fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.5).sp, color = palette.textPrimary
    ),
    // Section headers: "Imported Playlists", "Made for you", "Trending Searches"
    headlineMedium = TextStyle(
        fontFamily = Figtree, fontWeight = FontWeight.Bold,
        fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.3).sp, color = palette.textPrimary
    ),
    titleLarge = TextStyle(
        fontFamily = Figtree, fontWeight = FontWeight.Bold,
        fontSize = 17.sp, lineHeight = 22.sp, color = palette.textPrimary
    ),
    // Card and row titles
    titleMedium = TextStyle(
        fontFamily = Figtree, fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp, lineHeight = 20.sp, color = palette.textPrimary
    ),
    titleSmall = TextStyle(
        fontFamily = Figtree, fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp, lineHeight = 18.sp, color = palette.textPrimary
    ),
    bodyLarge = TextStyle(
        fontFamily = Figtree, fontWeight = FontWeight.Normal,
        fontSize = 15.sp, lineHeight = 21.sp, color = palette.textPrimary
    ),
    // Subtitles: "Picked for you from what you listen to", "291 songs • Imported"
    bodyMedium = TextStyle(
        fontFamily = Figtree, fontWeight = FontWeight.Normal,
        fontSize = 13.sp, lineHeight = 18.sp, color = palette.textSecondary
    ),
    bodySmall = TextStyle(
        fontFamily = Figtree, fontWeight = FontWeight.Normal,
        fontSize = 12.sp, lineHeight = 16.sp, color = palette.textSecondary
    ),
    labelLarge = TextStyle(
        fontFamily = Figtree, fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp, lineHeight = 19.sp, color = palette.textPrimary
    ),
    labelMedium = TextStyle(
        fontFamily = Figtree, fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp, color = palette.textPrimary
    ),
    labelSmall = TextStyle(
        fontFamily = Figtree, fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.4.sp, color = palette.textPrimary
    )
)
