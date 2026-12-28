@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package com.aurum.wealth.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.aurum.wealth.R

private fun face(resource: Int, weight: Int) = Font(
    resource, FontWeight(weight), variationSettings = FontVariation.Settings(FontWeight(weight), FontStyle.Normal)
)

// Cormorant Garamond for figures and headings, Hanken Grotesk for reading. Both under the Open Font License.
val DisplayFont = FontFamily(face(R.font.cormorant_garamond, 500), face(R.font.cormorant_garamond, 600))
val BodyFont = FontFamily(face(R.font.hanken_grotesk, 400), face(R.font.hanken_grotesk, 500))

private fun display(weight: Int, size: Int, line: Int) = TextStyle(
    fontFamily = DisplayFont, fontWeight = FontWeight(weight),
    fontSize = size.sp, lineHeight = line.sp, fontFeatureSettings = "tnum, lnum"
)

private fun reading(size: Int, line: Int) = TextStyle(
    fontFamily = BodyFont, fontWeight = FontWeight.Normal,
    fontSize = size.sp, lineHeight = line.sp, fontFeatureSettings = "tnum"
)

val AurumTypography = Typography(
    displayMedium = display(500, 46, 50),
    headlineSmall = display(600, 24, 30),
    bodyLarge = reading(16, 22),
    bodyMedium = reading(14, 20),
    labelSmall = TextStyle(
        fontFamily = BodyFont, fontWeight = FontWeight.Medium,
        fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 1.4.sp
    )
)
