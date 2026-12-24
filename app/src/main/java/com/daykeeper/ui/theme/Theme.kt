package com.daykeeper.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography as MaterialTypography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = KuttappiColors.DarkAccent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0A2E52),
    onPrimaryContainer = Color(0xFFD6E9FF),
    secondary = KuttappiColors.Success,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF12301C),
    onSecondaryContainer = Color(0xFFCFF7D8),
    tertiary = KuttappiColors.Warning,
    onTertiary = Color.White,
    error = KuttappiColors.Error,
    onError = Color.White,
    errorContainer = Color(0xFF3E1512),
    onErrorContainer = Color(0xFFFFDAD6),
    background = KuttappiColors.DarkBackground,
    onBackground = KuttappiColors.DarkPrimaryText,
    surface = KuttappiColors.DarkSurface,
    onSurface = KuttappiColors.DarkPrimaryText,
    surfaceVariant = KuttappiColors.DarkSurfaceSecondary,
    onSurfaceVariant = KuttappiColors.DarkSecondaryText,
    outline = KuttappiColors.DarkSeparator,
    outlineVariant = KuttappiColors.DarkSeparator
)

private val LightColorScheme = lightColorScheme(
    primary = KuttappiColors.LightAccent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE5F1FF),
    onPrimaryContainer = Color(0xFF004999),
    secondary = KuttappiColors.Success,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE8F8EC),
    onSecondaryContainer = Color(0xFF145A28),
    tertiary = KuttappiColors.Warning,
    onTertiary = Color.White,
    error = KuttappiColors.Error,
    onError = Color.White,
    errorContainer = Color(0xFFFFECEA),
    onErrorContainer = Color(0xFF9E1C13),
    background = KuttappiColors.LightBackground,
    onBackground = KuttappiColors.LightPrimaryText,
    surface = KuttappiColors.LightSurface,
    onSurface = KuttappiColors.LightPrimaryText,
    surfaceVariant = KuttappiColors.LightSurfaceSecondary,
    onSurfaceVariant = KuttappiColors.LightSecondaryText,
    outline = KuttappiColors.LightSeparator,
    outlineVariant = KuttappiColors.LightSeparator
)

enum class ThemeMode(val value: Int) {
    System(0), Light(1), Dark(2)
}

@Composable
fun DayKeeperTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}

val Typography = MaterialTypography(
    displayLarge = KuttappiType.display,
    headlineMedium = KuttappiType.pageTitle,
    headlineSmall = KuttappiType.pageTitle,
    titleLarge = KuttappiType.pageTitle,
    titleMedium = KuttappiType.cardHeading,
    titleSmall = KuttappiType.cardHeading,
    bodyLarge = KuttappiType.body,
    bodyMedium = KuttappiType.body,
    bodySmall = KuttappiType.secondary,
    labelLarge = KuttappiType.buttonLabel,
    labelMedium = KuttappiType.caption,
    labelSmall = KuttappiType.metadata
)
