package com.velo.core.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.velo.core.designsystem.theme.VeloTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Verifies the product palette (spec §5.1, with the D-040 contrast adjustments) is what the theme provides. */
@RunWith(RobolectricTestRunner::class)
class ThemeTest {
    @get:Rule
    val compose = createComposeRule()

    private data class Captured(val background: Color, val surface: Color, val primary: Color, val text: Color, val secondary: Color, val warning: Color)

    private fun capture(dark: Boolean): Captured {
        lateinit var c: Captured
        compose.setContent {
            VeloTheme(darkTheme = dark) {
                val s = MaterialTheme.colorScheme
                c = Captured(s.background, s.surface, s.primary, VeloTheme.colors.textPrimary, VeloTheme.colors.textSecondary, VeloTheme.colors.warning)
            }
        }
        compose.waitForIdle()
        return c
    }

    @Test
    fun darkPaletteMatchesSpec() {
        assertEquals(
            Captured(Color(0xFF101A16), Color(0xFF1C2922), Color(0xFFA5E9B3), Color(0xFFFFFFFF), Color(0xFF919F95), Color(0xFFE6B85C)),
            capture(dark = true),
        )
    }

    @Test
    fun highContrastIsPureBlackOrWhite() {
        lateinit var dark: Captured
        lateinit var light: Captured
        compose.setContent {
            VeloTheme(darkTheme = true, highContrast = true) {
                val s = MaterialTheme.colorScheme
                dark = Captured(s.background, s.surface, s.primary, VeloTheme.colors.textPrimary, VeloTheme.colors.textSecondary, VeloTheme.colors.warning)
                VeloTheme(darkTheme = false, highContrast = true) {
                    val l = MaterialTheme.colorScheme
                    light = Captured(l.background, l.surface, l.primary, VeloTheme.colors.textPrimary, VeloTheme.colors.textSecondary, VeloTheme.colors.warning)
                }
            }
        }
        compose.waitForIdle()
        assertEquals(Color.Black, dark.background)
        assertEquals(Color.White, dark.text)
        assertEquals(Color.White, light.background)
        assertEquals(Color.Black, light.text)
    }

    @Test
    fun lightPaletteMatchesSpec() {
        assertEquals(
            Captured(Color(0xFFF5F8F5), Color(0xFFFFFFFF), Color(0xFF1C7347), Color(0xFF17241C), Color(0xFF616D65), Color(0xFF926119)),
            capture(dark = false),
        )
    }
}
