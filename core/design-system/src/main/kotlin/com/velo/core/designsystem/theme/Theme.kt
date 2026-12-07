package com.velo.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

/**
 * VELO theme. Brand colours are fixed (no dynamic colour) so outdoor contrast
 * is predictable across devices. [highContrast] switches to the pure black / white palette
 * used by the ride dashboard in sunlight (DECISIONS D-040).
 */
@Composable
fun VeloTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    highContrast: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        highContrast -> if (darkTheme) HighContrastDarkColorScheme else HighContrastLightColorScheme
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }
    val extended = when {
        highContrast -> if (darkTheme) HighContrastDarkExtendedColors else HighContrastLightExtendedColors
        darkTheme -> DarkExtendedColors
        else -> LightExtendedColors
    }
    CompositionLocalProvider(
        LocalVeloColors provides extended,
        LocalVeloMetricTypography provides DefaultMetricTypography,
        LocalVeloSpacing provides VeloSpacing(),
        LocalVeloElevation provides VeloElevation(),
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = VeloTypography,
            shapes = VeloShapes,
            content = content,
        )
    }
}

/** Accessors for VELO-specific design tokens. */
object VeloTheme {
    val colors: VeloExtendedColors
        @Composable @ReadOnlyComposable get() = LocalVeloColors.current
    val metricTypography: VeloMetricTypography
        @Composable @ReadOnlyComposable get() = LocalVeloMetricTypography.current
    val spacing: VeloSpacing
        @Composable @ReadOnlyComposable get() = LocalVeloSpacing.current
    val elevation: VeloElevation
        @Composable @ReadOnlyComposable get() = LocalVeloElevation.current
}
