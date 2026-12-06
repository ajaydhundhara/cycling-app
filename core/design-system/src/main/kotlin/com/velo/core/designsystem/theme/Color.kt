package com.velo.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Raw brand palette. Do not reference these directly from features; use [VeloTheme.colors] or MaterialTheme. */
internal object VeloPalette {
    // Dark theme (product spec 5.1)
    val DarkBackground = Color(0xFF101A16)
    val DarkSurface = Color(0xFF1C2922)
    val DarkSurfaceHigh = Color(0xFF26352D)
    val DarkPrimary = Color(0xFFA5E9B3)
    val DarkOnPrimary = Color(0xFF0B3A1E)
    val DarkPrimaryContainer = Color(0xFF2C4A37)
    val DarkTextPrimary = Color(0xFFFFFFFF)
    val DarkTextSecondary = Color(0xFF8C9B91)
    val DarkWarning = Color(0xFFE6B85C)
    val DarkError = Color(0xFFFFB4AB)
    val DarkOutline = Color(0xFF34463B)

    // Light theme (product spec 5.1)
    val LightBackground = Color(0xFFF5F8F5)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceHigh = Color(0xFFEAF0EB)
    val LightPrimary = Color(0xFF218653)
    val LightOnPrimary = Color(0xFFFFFFFF)
    val LightPrimaryContainer = Color(0xFFCDEFD6)
    val LightTextPrimary = Color(0xFF17241C)
    val LightTextSecondary = Color(0xFF69776E)
    val LightWarning = Color(0xFFB7791F)
    val LightError = Color(0xFFBA1A1A)
    val LightOutline = Color(0xFFD5DED8)
}

/** Semantic colours not covered by Material 3's [ColorScheme]. */
@Immutable
data class VeloExtendedColors(
    val textPrimary: Color,
    val textSecondary: Color,
    val warning: Color,
    val onWarning: Color,
    val positive: Color,
    val surfaceHigh: Color,
)

internal val DarkColorScheme: ColorScheme = darkColorScheme(
    primary = VeloPalette.DarkPrimary,
    onPrimary = VeloPalette.DarkOnPrimary,
    primaryContainer = VeloPalette.DarkPrimaryContainer,
    onPrimaryContainer = VeloPalette.DarkPrimary,
    secondary = VeloPalette.DarkPrimary,
    onSecondary = VeloPalette.DarkOnPrimary,
    background = VeloPalette.DarkBackground,
    onBackground = VeloPalette.DarkTextPrimary,
    surface = VeloPalette.DarkSurface,
    onSurface = VeloPalette.DarkTextPrimary,
    surfaceVariant = VeloPalette.DarkSurfaceHigh,
    onSurfaceVariant = VeloPalette.DarkTextSecondary,
    surfaceContainerLowest = VeloPalette.DarkBackground,
    surfaceContainerLow = VeloPalette.DarkSurface,
    surfaceContainer = VeloPalette.DarkSurface,
    surfaceContainerHigh = VeloPalette.DarkSurfaceHigh,
    surfaceContainerHighest = VeloPalette.DarkSurfaceHigh,
    outline = VeloPalette.DarkOutline,
    outlineVariant = VeloPalette.DarkOutline,
    error = VeloPalette.DarkError,
)

internal val LightColorScheme: ColorScheme = lightColorScheme(
    primary = VeloPalette.LightPrimary,
    onPrimary = VeloPalette.LightOnPrimary,
    primaryContainer = VeloPalette.LightPrimaryContainer,
    onPrimaryContainer = VeloPalette.LightTextPrimary,
    secondary = VeloPalette.LightPrimary,
    onSecondary = VeloPalette.LightOnPrimary,
    background = VeloPalette.LightBackground,
    onBackground = VeloPalette.LightTextPrimary,
    surface = VeloPalette.LightSurface,
    onSurface = VeloPalette.LightTextPrimary,
    surfaceVariant = VeloPalette.LightSurfaceHigh,
    onSurfaceVariant = VeloPalette.LightTextSecondary,
    surfaceContainerLowest = VeloPalette.LightSurface,
    surfaceContainerLow = VeloPalette.LightSurface,
    surfaceContainer = VeloPalette.LightSurface,
    surfaceContainerHigh = VeloPalette.LightSurfaceHigh,
    surfaceContainerHighest = VeloPalette.LightSurfaceHigh,
    outline = VeloPalette.LightOutline,
    outlineVariant = VeloPalette.LightOutline,
    error = VeloPalette.LightError,
)

internal val DarkExtendedColors = VeloExtendedColors(
    textPrimary = VeloPalette.DarkTextPrimary,
    textSecondary = VeloPalette.DarkTextSecondary,
    warning = VeloPalette.DarkWarning,
    onWarning = VeloPalette.DarkBackground,
    positive = VeloPalette.DarkPrimary,
    surfaceHigh = VeloPalette.DarkSurfaceHigh,
)

internal val LightExtendedColors = VeloExtendedColors(
    textPrimary = VeloPalette.LightTextPrimary,
    textSecondary = VeloPalette.LightTextSecondary,
    warning = VeloPalette.LightWarning,
    onWarning = VeloPalette.LightSurface,
    positive = VeloPalette.LightPrimary,
    surfaceHigh = VeloPalette.LightSurfaceHigh,
)

internal val LocalVeloColors = staticCompositionLocalOf { DarkExtendedColors }
