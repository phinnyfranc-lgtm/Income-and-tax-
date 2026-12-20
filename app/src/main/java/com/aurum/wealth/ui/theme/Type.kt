package com.aurum.wealth.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Stage 1 uses system serif and sans. Bundled fonts (Cormorant Garamond, Hanken Grotesk) come later.
val DisplayFont = FontFamily.Serif
val BodyFont = FontFamily.SansSerif

val AurumTypography = Typography(
    displayMedium = TextStyle(
        fontFamily = DisplayFont, fontWeight = FontWeight.Normal,
        fontSize = 40.sp, lineHeight = 44.sp, fontFeatureSettings = "tnum, lnum"
    ),
    headlineSmall = TextStyle(
        fontFamily = DisplayFont, fontWeight = FontWeight.Normal,
        fontSize = 22.sp, lineHeight = 28.sp, fontFeatureSettings = "tnum, lnum"
    ),
    bodyLarge = TextStyle(
        fontFamily = BodyFont, fontWeight = FontWeight.Normal,
        fontSize = 16.sp, lineHeight = 22.sp, fontFeatureSettings = "tnum"
    ),
    bodyMedium = TextStyle(
        fontFamily = BodyFont, fontWeight = FontWeight.Normal,
        fontSize = 14.sp, lineHeight = 20.sp, fontFeatureSettings = "tnum"
    ),
    labelSmall = TextStyle(
        fontFamily = BodyFont, fontWeight = FontWeight.Medium,
        fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 1.4.sp
    )
)