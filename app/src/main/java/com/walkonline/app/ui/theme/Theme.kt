package com.walkonline.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BrandTeal = Color(0xFF0E7490)
val BrandCyan = Color(0xFF06B6D4)
val BrandDark = Color(0xFF0F172A)
val BrandGreen = Color(0xFF10B981)
val BrandAmber = Color(0xFFF59E0B)
val BrandRed = Color(0xFFEF4444)
val SurfaceLight = Color(0xFFF8FAFC)
val CardWhite = Color(0xFFFFFFFF)
val TextMuted = Color(0xFF64748B)

private val WalkOnlineLightColorScheme = lightColorScheme(
    primary = BrandTeal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFFAFE),
    onPrimaryContainer = Color(0xFF083344),
    secondary = BrandGreen,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = Color(0xFF064E3B),
    tertiary = BrandAmber,
    onTertiary = Color.White,
    background = SurfaceLight,
    onBackground = BrandDark,
    surface = CardWhite,
    onSurface = BrandDark,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = TextMuted,
    error = BrandRed,
    onError = Color.White
)

@Composable
fun WalkOnlineTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = WalkOnlineLightColorScheme,
        content = content
    )
}
