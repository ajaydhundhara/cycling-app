package com.velo.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.velo.core.designsystem.theme.DarkColorScheme
import com.velo.core.designsystem.theme.DarkExtendedColors
import com.velo.core.designsystem.theme.HighContrastDarkColorScheme
import com.velo.core.designsystem.theme.HighContrastDarkExtendedColors
import com.velo.core.designsystem.theme.HighContrastLightColorScheme
import com.velo.core.designsystem.theme.HighContrastLightExtendedColors
import com.velo.core.designsystem.theme.LightColorScheme
import com.velo.core.designsystem.theme.LightExtendedColors
import com.velo.core.designsystem.theme.VeloExtendedColors
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

/**
 * WCAG 2.x contrast of every text colour on every surface it is drawn on (DECISIONS D-040).
 * Normal palettes: at least 4.5:1 (AA, normal text). High-contrast palettes: at least 7:1 (AAA).
 */
class ContrastTest {

    private fun ratio(a: Color, b: Color): Double {
        val la = a.luminance().toDouble()
        val lb = b.luminance().toDouble()
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    /** (description, foreground, background) for every text-on-surface pair the UI uses. */
    private fun textPairs(s: ColorScheme, x: VeloExtendedColors): List<Triple<String, Color, Color>> {
        val surfaces = listOf("background" to s.background, "surface" to s.surface, "surfaceHigh" to x.surfaceHigh, "dialog" to s.surfaceContainerHigh)
        val texts = listOf(
            "textPrimary" to x.textPrimary,
            "textSecondary" to x.textSecondary,
            "primary (text buttons, links)" to s.primary,
            "warning" to x.warning,
            "error" to s.error,
        )
        return texts.flatMap { (tn, t) -> surfaces.map { (sn, sc) -> Triple("$tn on $sn", t, sc) } } + listOf(
            Triple("onPrimary on primary", s.onPrimary, s.primary),
            Triple("textPrimary on primaryContainer", x.textPrimary, s.primaryContainer),
            Triple("primary on primaryContainer (active ride bar)", s.primary, s.primaryContainer),
            Triple("onWarning on warning", x.onWarning, x.warning),
        )
    }

    private fun assertAll(name: String, s: ColorScheme, x: VeloExtendedColors, minimum: Double) {
        val failures = textPairs(s, x).map { (d, fg, bg) -> d to ratio(fg, bg) }.filter { it.second < minimum }
        assertTrue(
            "$name below $minimum:1: " + failures.joinToString { "${it.first} ${"%.2f".format(it.second)}" },
            failures.isEmpty(),
        )
    }

    @Test
    fun darkPaletteMeetsAA() = assertAll("dark", DarkColorScheme, DarkExtendedColors, 4.5)

    @Test
    fun lightPaletteMeetsAA() = assertAll("light", LightColorScheme, LightExtendedColors, 4.5)

    @Test
    fun highContrastDarkMeetsAAA() = assertAll("high-contrast dark", HighContrastDarkColorScheme, HighContrastDarkExtendedColors, 7.0)

    @Test
    fun highContrastLightMeetsAAA() = assertAll("high-contrast light", HighContrastLightColorScheme, HighContrastLightExtendedColors, 7.0)

    @Test
    fun highContrastBackgroundsArePureBlackAndWhite() {
        assertTrue(HighContrastDarkColorScheme.background == Color.Black && HighContrastDarkColorScheme.surface == Color.Black)
        assertTrue(HighContrastLightColorScheme.background == Color.White && HighContrastLightColorScheme.surface == Color.White)
    }
}
