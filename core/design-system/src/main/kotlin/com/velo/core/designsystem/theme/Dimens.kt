package com.velo.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 4dp-based spacing scale. */
@Immutable
data class VeloSpacing(
    val xxs: Dp = 2.dp,
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
    val xxxl: Dp = 48.dp,
    /** Horizontal padding for top-level screen content. */
    val screenHorizontal: Dp = 20.dp,
    /** Minimum touch target; larger than the 48dp guideline for use with gloves. */
    val largeTouchTarget: Dp = 64.dp,
)

/** Elevation tokens. Cards are mostly flat; elevation is reserved for floating UI. */
@Immutable
data class VeloElevation(
    val none: Dp = 0.dp,
    val card: Dp = 0.dp,
    val raised: Dp = 2.dp,
    val floating: Dp = 6.dp,
)

internal val VeloShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

internal val LocalVeloSpacing = staticCompositionLocalOf { VeloSpacing() }
internal val LocalVeloElevation = staticCompositionLocalOf { VeloElevation() }
