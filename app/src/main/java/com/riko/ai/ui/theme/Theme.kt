package com.riko.ai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val RikoObsidian = Color(0xFF040507)
val RikoDeepSpace = Color(0xFF0A0D16)
val RikoCardGlass = Color(0xFF121726)
val RikoCardBorder = Color(0xFF232C47)
val RikoCyan = Color(0xFF47E8FF)
val RikoViolet = Color(0xFF9E6BFF)
val RikoMagenta = Color(0xFFFF5CE1)
val RikoTextPrimary = Color(0xFFF5F8FF)
val RikoTextSecondary = Color(0xFFA2B0CF)

private val RikoDarkColorScheme = darkColorScheme(
    primary = RikoCyan,
    secondary = RikoViolet,
    tertiary = RikoMagenta,
    background = RikoObsidian,
    surface = RikoDeepSpace,
    surfaceVariant = RikoCardGlass,
    onPrimary = RikoObsidian,
    onSecondary = Color.White,
    onTertiary = Color.White,
    onBackground = RikoTextPrimary,
    onSurface = RikoTextPrimary,
    onSurfaceVariant = RikoTextSecondary
)

@Composable
fun RikoAITheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RikoDarkColorScheme,
        content = content
    )
}
