package com.velo.domain.calculation

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeedCalculatorTest {
    private val config = GpsFilterConfig()

    @Test
    fun `speed from distance and monotonic interval`() {
        assertEquals(5.0, SpeedCalculator.fromDistance(5.0, Fixes.SEC), 1e-9)
        assertEquals(2.5, SpeedCalculator.fromDistance(5.0, 2 * Fixes.SEC), 1e-9)
        assertEquals(0.0, SpeedCalculator.fromDistance(5.0, 0), 0.0)
        assertEquals(0.0, SpeedCalculator.fromDistance(5.0, -1), 0.0)
    }

    @Test
    fun `doppler speed preferred when accurate`() {
        assertEquals(7.0, SpeedCalculator.speedFor(Fixes.fix(0.0, 0.0, speed = 7f, speedAccuracy = 0.5f), 6.0, config), 1e-6)
        assertEquals(7.0, SpeedCalculator.speedFor(Fixes.fix(0.0, 0.0, speed = 7f), 6.0, config), 1e-6)
    }

    @Test
    fun `derived speed used when doppler missing or unreliable`() {
        assertEquals(6.0, SpeedCalculator.speedFor(Fixes.fix(0.0, 0.0, speed = null), 6.0, config), 0.0)
        assertEquals(6.0, SpeedCalculator.speedFor(Fixes.fix(0.0, 0.0, speed = 7f, speedAccuracy = 5f), 6.0, config), 0.0)
        assertEquals(6.0, SpeedCalculator.speedFor(Fixes.fix(0.0, 0.0, speed = Float.NaN), 6.0, config), 0.0)
        assertEquals(6.0, SpeedCalculator.speedFor(Fixes.fix(0.0, 0.0, speed = -1f), 6.0, config), 0.0)
        assertEquals(0.0, SpeedCalculator.speedFor(Fixes.fix(0.0, 0.0, speed = null), null, config), 0.0)
    }

    @Test
    fun `speed is clamped to plausible range`() {
        assertEquals(30.0, SpeedCalculator.speedFor(Fixes.fix(0.0, 0.0, speed = 90f), null, config), 0.0)
    }

    @Test
    fun `average speed is distance over moving time`() {
        assertEquals(5.0, SpeedCalculator.averageSpeed(18_000.0, 3_600_000), 1e-9)
        assertEquals(0.0, SpeedCalculator.averageSpeed(100.0, 0), 0.0)
    }
}
