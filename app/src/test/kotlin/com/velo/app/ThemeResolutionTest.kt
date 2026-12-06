package com.velo.app

import com.velo.core.model.ThemePreference
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeResolutionTest {
    @Test
    fun `system follows device, explicit choices override it`() {
        for (systemDark in listOf(true, false)) {
            assertEquals(systemDark, resolveDarkTheme(ThemePreference.SYSTEM, systemDark))
            assertEquals(false, resolveDarkTheme(ThemePreference.LIGHT, systemDark))
            assertEquals(true, resolveDarkTheme(ThemePreference.DARK, systemDark))
        }
    }
}
