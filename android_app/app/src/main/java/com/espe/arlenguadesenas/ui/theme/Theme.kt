package com.espe.arlenguadesenas.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LsecColors = darkColorScheme(
    primary = Color(0xFFD8CBFF),
    onPrimary = Color(0xFF141B31),
    primaryContainer = Color(0xFF353052),
    onPrimaryContainer = Color(0xFFEEE8FF),
    secondary = Color(0xFFFFB49C),
    onSecondary = Color(0xFF381A16),
    secondaryContainer = Color(0xFFFFB49C),
    onSecondaryContainer = Color(0xFF381A16),
    tertiary = Color(0xFF74E1BF),
    onTertiary = Color(0xFF0B3229),
    background = Color(0xFF141B31),
    onBackground = Color(0xFFFCF8F4),
    surface = Color(0xFF202943),
    onSurface = Color(0xFFFCF8F4),
    surfaceVariant = Color(0xFF2B3450),
    onSurfaceVariant = Color(0xFFD4D9E8),
    outline = Color(0xFF77839F),
    outlineVariant = Color(0xFF485571)
)

@Composable
fun ARLenguaDeSenasTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LsecColors, typography = AccessibleTypography, content = content)
}
