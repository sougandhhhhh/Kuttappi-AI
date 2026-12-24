package com.daykeeper.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Centralized 4-point spacing grid for Kuttappi's iOS-inspired UI.
 */
object KuttappiSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val section = 32.dp
    val large = 40.dp
    val huge = 48.dp
}

/**
 * Consistent corner-radius tokens across every surface and control.
 */
object KuttappiRadius {
    val control = 12.dp
    val card = 18.dp
    val sheet = 24.dp
    val pill = 999.dp
}

/**
 * Restrained iOS-inspired light, dark, and semantic color palette.
 */
object KuttappiColors {
    // Light theme
    val LightBackground = Color(0xFFF2F2F7)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceSecondary = Color(0xFFEFEFF4)
    val LightPrimaryText = Color(0xFF1C1C1E)
    val LightSecondaryText = Color(0xFF6C6C70)
    val LightSeparator = Color(0xFFE5E5EA)
    val LightAccent = Color(0xFF007AFF)

    // Dark theme
    val DarkBackground = Color(0xFF000000)
    val DarkSurface = Color(0xFF1C1C1E)
    val DarkSurfaceSecondary = Color(0xFF2C2C2E)
    val DarkPrimaryText = Color(0xFFF2F2F7)
    val DarkSecondaryText = Color(0xFF98989D)
    val DarkSeparator = Color(0xFF38383A)
    val DarkAccent = Color(0xFF0A84FF)

    // Semantic colors
    val Success = Color(0xFF34C759)
    val Warning = Color(0xFFFF9500)
    val Error = Color(0xFFFF3B30)
    val Info = Color(0xFF007AFF)
    val Listening = Color(0xFFE85A3D)
    val Speaking = Color(0xFF28A745)
}

/**
 * Reusable typography tokens balanced for English and Malayalam scripts.
 */
object KuttappiType {
    private val safePlatformStyle = PlatformTextStyle(includeFontPadding = true)

    val display = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.5).sp,
        platformStyle = safePlatformStyle
    )
    val pageTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.3).sp,
        platformStyle = safePlatformStyle
    )
    val sectionHeading = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.4.sp,
        platformStyle = safePlatformStyle
    )
    val cardHeading = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        platformStyle = safePlatformStyle
    )
    val body = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 24.sp,
        platformStyle = safePlatformStyle
    )
    val secondary = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 20.sp,
        platformStyle = safePlatformStyle
    )
    val caption = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        platformStyle = safePlatformStyle
    )
    val buttonLabel = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        platformStyle = safePlatformStyle
    )
    val metadata = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
        platformStyle = safePlatformStyle
    )
}
