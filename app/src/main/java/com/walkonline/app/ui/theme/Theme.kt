package com.walkonline.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Legacy named brand accents kept for convenience where static brand hue is desired
val BrandTeal = Color(0xFF0E7490)
val BrandCyan = Color(0xFF06B6D4)
val BrandDark = Color(0xFF0F172A)
val BrandGreen = Color(0xFF10B981)
val BrandAmber = Color(0xFFF59E0B)
val BrandRed = Color(0xFFEF4444)
val SurfaceLight = Color(0xFFF4F6F9)
val CardWhite = Color(0xFFFFFFFF)
val TextMuted = Color(0xFF64748B)

/**
 * Semantic design tokens for WalkOnline ("开疆") supporting refined Light ("晨雾素雅")
 * and Dark ("深邃夜幕") palettes with hairline borders and elevated glass overlays.
 */
@Immutable
data class WalkColors(
    val isDark: Boolean,
    val canvas: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceOverlay: Color,
    val border: Color,
    val borderSubtle: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentStrong: Color,
    val accentSoft: Color,
    val accentOnSoft: Color,
    val onAccent: Color,
    val positive: Color,
    val positiveSoft: Color,
    val warning: Color,
    val warningSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val pin: Color,
    val pinSoft: Color,
    val replay: Color,
    val replaySoft: Color,
    val navDockBg: Color,
    val navDockBorder: Color,
    val heroStart: Color,
    val heroMid: Color,
    val heroEnd: Color
)

val LightWalkColors = WalkColors(
    isDark = false,
    canvas = Color(0xFFF3F6FA),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFF1F5F9),
    surfaceOverlay = Color(0xF2FFFFFF),
    border = Color(0xFFE2E8F0),
    borderSubtle = Color(0xFFEEF2F6),
    textPrimary = Color(0xFF0B1220),
    textSecondary = Color(0xFF334155),
    textMuted = Color(0xFF64748B),
    accent = Color(0xFF0E7490),
    accentStrong = Color(0xFF0891B2),
    accentSoft = Color(0xFFE0F6FA),
    accentOnSoft = Color(0xFF0E7490),
    onAccent = Color(0xFFFFFFFF),
    positive = Color(0xFF10B981),
    positiveSoft = Color(0xFFDCFCE7),
    warning = Color(0xFFD97706),
    warningSoft = Color(0xFFFEF3C7),
    danger = Color(0xFFEF4444),
    dangerSoft = Color(0xFFFEE2E2),
    pin = Color(0xFFDB2777),
    pinSoft = Color(0xFFFCE7F3),
    replay = Color(0xFF7C3AED),
    replaySoft = Color(0xFFEDE9FE),
    navDockBg = Color(0xF5FFFFFF),
    navDockBorder = Color(0xFFE2E8F0),
    heroStart = Color(0xFF0B1324),
    heroMid = Color(0xFF0E5369),
    heroEnd = Color(0xFF0891B2)
)

val DarkWalkColors = WalkColors(
    isDark = true,
    canvas = Color(0xFF070C16),
    surface = Color(0xFF101827),
    surfaceElevated = Color(0xFF182336),
    surfaceOverlay = Color(0xEB0E1626),
    border = Color(0xFF1F2D45),
    borderSubtle = Color(0xFF172235),
    textPrimary = Color(0xFFF1F5F9),
    textSecondary = Color(0xFFCBD5E1),
    textMuted = Color(0xFF8A9BB5),
    accent = Color(0xFF22D3EE),
    accentStrong = Color(0xFF06B6D4),
    accentSoft = Color(0xFF0F2D3D),
    accentOnSoft = Color(0xFF38BDF8),
    onAccent = Color(0xFF041A24),
    positive = Color(0xFF34D399),
    positiveSoft = Color(0xFF0C2E26),
    warning = Color(0xFFFBBF24),
    warningSoft = Color(0xFF33240C),
    danger = Color(0xFFF87171),
    dangerSoft = Color(0xFF36141A),
    pin = Color(0xFFF472B6),
    pinSoft = Color(0xFF351326),
    replay = Color(0xFFA78BFA),
    replaySoft = Color(0xFF23183E),
    navDockBg = Color(0xF20D1525),
    navDockBorder = Color(0xFF22314A),
    heroStart = Color(0xFF0C1526),
    heroMid = Color(0xFF0E394E),
    heroEnd = Color(0xFF0C5670)
)

val LocalWalkColors = staticCompositionLocalOf { LightWalkColors }

object WalkTheme {
    val colors: WalkColors
        @Composable
        @ReadOnlyComposable
        get() = LocalWalkColors.current
}

private val WalkOnlineLightColorScheme = lightColorScheme(
    primary = Color(0xFF0E7490),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F6FA),
    onPrimaryContainer = Color(0xFF083344),
    secondary = Color(0xFF10B981),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCFCE7),
    onSecondaryContainer = Color(0xFF064E3B),
    tertiary = Color(0xFFD97706),
    onTertiary = Color.White,
    background = Color(0xFFF3F6FA),
    onBackground = Color(0xFF0B1220),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0B1220),
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = Color(0xFF64748B),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFEF4444),
    onError = Color.White
)

private val WalkOnlineDarkColorScheme = darkColorScheme(
    primary = Color(0xFF22D3EE),
    onPrimary = Color(0xFF041A24),
    primaryContainer = Color(0xFF0F2D3D),
    onPrimaryContainer = Color(0xFFBAE6FD),
    secondary = Color(0xFF34D399),
    onSecondary = Color(0xFF052E1F),
    secondaryContainer = Color(0xFF0C2E26),
    onSecondaryContainer = Color(0xFFA7F3D0),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF291A03),
    background = Color(0xFF070C16),
    onBackground = Color(0xFFF1F5F9),
    surface = Color(0xFF101827),
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = Color(0xFF182336),
    onSurfaceVariant = Color(0xFF8A9BB5),
    outline = Color(0xFF334766),
    outlineVariant = Color(0xFF1F2D45),
    error = Color(0xFFF87171),
    onError = Color(0xFF36141A)
)

private val WalkTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.1).sp
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal
    ),
    bodySmall = TextStyle(
        fontSize = 12.5.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.3.sp
    )
)

@Composable
fun WalkOnlineTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val walkColors = if (darkTheme) DarkWalkColors else LightWalkColors
    val colorScheme = if (darkTheme) WalkOnlineDarkColorScheme else WalkOnlineLightColorScheme

    CompositionLocalProvider(LocalWalkColors provides walkColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = WalkTypography,
            content = content
        )
    }
}
