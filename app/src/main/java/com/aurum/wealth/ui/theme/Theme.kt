package com.aurum.wealth.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val AurumColors = darkColorScheme(
    primary = Gold.Main, onPrimary = Ink.Base,
    background = Ink.Base, onBackground = Ivory.Primary,
    surface = Ink.Raised, onSurface = Ivory.Primary,
    surfaceVariant = Ink.Highest, onSurfaceVariant = Ivory.Secondary,
    outline = Ink.Hairline, error = Signal.Negative
)

@Composable
fun AurumTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = AurumColors, typography = AurumTypography, content = content)
}