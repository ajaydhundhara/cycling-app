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
    // Spec 5.1 had 0xFF8C9B91: 4.43:1 on surfaceHigh, below WCAG AA (DECISIONS D-040).
    val DarkTextSecondary = Color(0xFF919F95)
    val DarkWarning = Color(0xFFE6B85C)
    val DarkError = Color(0xFFFFB4AB)
    val DarkOutline = Color(0xFF34463B)

    // Light theme (product spec 5.1)
    val LightBackground = Color(0xFFF5F8F5)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceHigh = Color(0xFFEAF0EB)
    // Spec 5.1 had 0xFF218653: 3.95:1 on surfaceHigh (dialogs) and 3.68:1 on primaryContainer (D-040).
    val LightPrimary = Color(0xFF1C7347)
    val LightOnPrimary = Color(0xFFFFFFFF)
    val LightPrimaryContainer = Color(0xFFCDEFD6)
    val LightTextPrimary = Color(0xFF17241C)
    // Spec 5.1 had 0xFF69776E: 4.07:1 on surfaceHigh, 4.40:1 on background (D-040).
    val LightTextSecondary = Color(0xFF616D65)
    // Spec 5.1 had 0xFFB7791F: 3.40:1 on background, too low for warning text (D-040).
    val LightWarning = Color(0xFF926119)
    val LightError = Color(0xFFBA1A1A)
    val LightOutline = Color(0xFFD5DED8)

    // High contrast (ride dashboard in sunlight): pure black or white, primary accent only.
    // Every text colour reaches at least 7:1 (WCAG AAA) on every surface (ContrastTest).
    val HcDarkBackground = Color(0xFF000000)
    val HcDarkSurfaceHigh = Color(0xFF1F1F1F)
    val HcDarkText = Color(0xFFFFFFFF)
    val HcDarkTextSecondary = Color(0xFFE6E6E6)
    val HcDarkWarning = Color(0xFFFFD27A)
    val HcLightBackground = Color(0xFFFFFFFF)
    val HcLightSurfaceHigh = Color(0xFFEDEDED)
    val HcLightText = Color(0xFF000000)
    val HcLightTextSecondary = Color(0xFF1F1F1F)
    val HcLightPrimary = Color(0xFF0F5A35)
    val HcLightWarning = Color(0xFF6B4500)
    val HcLightError = Color(0xFF8C0009)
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
    /** Whether this is a dark palette (lets a screen switch to high contrast in the same light/dark mode). */
    val isDark: Boolean,
    /** High-contrast palette: cards are outlined because surface and background are the same colour. */
    val highContrast: Boolean = false,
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
    isDark = true,
)

internal val LightExtendedColors = VeloExtendedColors(
    textPrimary = VeloPalette.LightTextPrimary,
    textSecondary = VeloPalette.LightTextSecondary,
    warning = VeloPalette.LightWarning,
    onWarning = VeloPalette.LightSurface,
    positive = VeloPalette.LightPrimary,
    surfaceHigh = VeloPalette.LightSurfaceHigh,
    isDark = false,
)

internal val HighContrastDarkColorScheme: ColorScheme = darkColorScheme(
    primary = VeloPalette.DarkPrimary,
    onPrimary = VeloPalette.HcDarkBackground,
    primaryContainer = VeloPalette.HcDarkSurfaceHigh,
    onPrimaryContainer = VeloPalette.HcDarkText,
    secondary = VeloPalette.DarkPrimary,
    onSecondary = VeloPalette.HcDarkBackground,
    background = VeloPalette.HcDarkBackground,
    onBackground = VeloPalette.HcDarkText,
    surface = VeloPalette.HcDarkBackground,
    onSurface = VeloPalette.HcDarkText,
    surfaceVariant = VeloPalette.HcDarkSurfaceHigh,
    onSurfaceVariant = VeloPalette.HcDarkTextSecondary,
    surfaceContainerLowest = VeloPalette.HcDarkBackground,
    surfaceContainerLow = VeloPalette.HcDarkBackground,
    surfaceContainer = VeloPalette.HcDarkBackground,
    surfaceContainerHigh = VeloPalette.HcDarkSurfaceHigh,
    surfaceContainerHighest = VeloPalette.HcDarkSurfaceHigh,
    outline = VeloPalette.HcDarkText,
    outlineVariant = VeloPalette.HcDarkTextSecondary,
    error = VeloPalette.DarkError,
)

internal val HighContrastLightColorScheme: ColorScheme = lightColorScheme(
    primary = VeloPalette.HcLightPrimary,
    onPrimary = VeloPalette.HcLightBackground,
    primaryContainer = VeloPalette.HcLightSurfaceHigh,
    onPrimaryContainer = VeloPalette.HcLightText,
    secondary = VeloPalette.HcLightPrimary,
    onSecondary = VeloPalette.HcLightBackground,
    background = VeloPalette.HcLightBackground,
    onBackground = VeloPalette.HcLightText,
    surface = VeloPalette.HcLightBackground,
    onSurface = VeloPalette.HcLightText,
    surfaceVariant = VeloPalette.HcLightSurfaceHigh,
    onSurfaceVariant = VeloPalette.HcLightTextSecondary,
    surfaceContainerLowest = VeloPalette.HcLightBackground,
    surfaceContainerLow = VeloPalette.HcLightBackground,
    surfaceContainer = VeloPalette.HcLightBackground,
    surfaceContainerHigh = VeloPalette.HcLightSurfaceHigh,
    surfaceContainerHighest = VeloPalette.HcLightSurfaceHigh,
    outline = VeloPalette.HcLightText,
    outlineVariant = VeloPalette.HcLightTextSecondary,
    error = VeloPalette.HcLightError,
)

internal val HighContrastDarkExtendedColors = VeloExtendedColors(
    textPrimary = VeloPalette.HcDarkText,
    textSecondary = VeloPalette.HcDarkTextSecondary,
    warning = VeloPalette.HcDarkWarning,
    onWarning = VeloPalette.HcDarkBackground,
    positive = VeloPalette.DarkPrimary,
    surfaceHigh = VeloPalette.HcDarkSurfaceHigh,
    isDark = true,
    highContrast = true,
)

internal val HighContrastLightExtendedColors = VeloExtendedColors(
    textPrimary = VeloPalette.HcLightText,
    textSecondary = VeloPalette.HcLightTextSecondary,
    warning = VeloPalette.HcLightWarning,
    onWarning = VeloPalette.HcLightBackground,
    positive = VeloPalette.HcLightPrimary,
    surfaceHigh = VeloPalette.HcLightSurfaceHigh,
    isDark = false,
    highContrast = true,
)

internal val LocalVeloColors = staticCompositionLocalOf { DarkExtendedColors }
