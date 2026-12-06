package com.velo.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

/**
 * VELO theme. Brand colours are fixed (no dynamic colour) so outdoor contrast
 * is predictable across devices.
 */
@Composable
fun VeloTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extended = if (darkTheme) DarkExtendedColors else LightExtendedColors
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
