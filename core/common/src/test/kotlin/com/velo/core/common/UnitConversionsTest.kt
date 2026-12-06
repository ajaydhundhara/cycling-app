package com.velo.core.common

import com.velo.core.model.UnitSystem
import org.junit.Assert.assertEquals
import org.junit.Test

class UnitConversionsTest {
    private val eps = 1e-9

    @Test
    fun `metres per second converts to km per hour`() {
        assertEquals(36.0, UnitConversions.mpsToKmh(10.0), eps)
        assertEquals(0.0, UnitConversions.mpsToKmh(0.0), eps)
    }

    @Test
    fun `metres per second converts to miles per hour`() {
        // 10 m/s = 22.369362920544 mph
        assertEquals(22.369362920544, UnitConversions.mpsToMph(10.0), 1e-9)
    }

    @Test
    fun `distance round trips through both unit systems`() {
        for (system in UnitSystem.entries) {
            val meters = 12_345.678
            val display = UnitConversions.distanceFromMeters(meters, system)
            assertEquals(meters, UnitConversions.distanceToMeters(display, system), 1e-6)
        }
    }

    @Test
    fun `one mile is exactly 1609_344 metres`() {
        assertEquals(1.0, UnitConversions.metersToMiles(1_609.344), eps)
        assertEquals(1_609.344, UnitConversions.milesToMeters(1.0), eps)
    }
}
