package com.velo.domain.calculation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MovementAndElevationTest {
    private val sec = Fixes.SEC

    @Test
    fun `movement starts at threshold and stops only after sustained low speed`() {
        val d = MovementDetector()
        assertFalse(d.update(0.9, 0))
        assertTrue(d.update(1.0, 1 * sec))
        assertTrue("brief dip is ignored", d.update(0.2, 2 * sec))
        assertTrue(d.update(0.2, 4 * sec))
        assertFalse("3 s below stop speed", d.update(0.2, 5 * sec))
    }

    @Test
    fun `speed between stop and start thresholds keeps current state`() {
        val d = MovementDetector()
        assertFalse(d.update(0.7, 0))
        d.update(2.0, sec)
        assertTrue(d.update(0.7, 2 * sec))
        assertTrue(d.update(0.7, 10 * sec))
    }

    @Test
    fun `recovering speed cancels pending stop`() {
        val d = MovementDetector()
        d.update(3.0, 0)
        d.update(0.1, 1 * sec)
        d.update(2.0, 2 * sec)
        assertTrue(d.update(0.1, 4 * sec))
        assertTrue(d.update(0.1, 6 * sec))
        assertFalse(d.update(0.1, 7 * sec))
    }

    @Test
    fun `elevation gain ignores jitter below threshold`() {
        val e = ElevationGainCalculator(3.0)
        listOf(100.0, 101.5, 99.0, 102.0, 100.5, 101.9).forEach(e::add)
        assertEquals(0.0, e.gainMeters, 0.0)
    }

    @Test
    fun `elevation gain counts sustained climbs and descents reset the reference`() {
        val e = ElevationGainCalculator(3.0)
        listOf(100.0, 104.0, 110.0, 105.0, 101.0, 106.0, null, Double.NaN).forEach(e::add)
        // +4 (104) +6 (110); descend to 105 → ref 105; 101 → ref 101; +5 (106)
        assertEquals(15.0, e.gainMeters, 1e-9)
    }

    @Test
    fun `max speed is the largest median of three suppressing single spikes`() {
        val m = MaxSpeedTracker(3)
        listOf(5.0, 6.0, 25.0, 6.5, 7.0).forEach(m::add)
        assertEquals(7.0, m.maxSpeedMps, 0.0) // medians: 6, 6.5, 7
    }

    @Test
    fun `max speed needs a full window`() {
        val m = MaxSpeedTracker(3)
        m.add(10.0); m.add(10.0)
        assertEquals(0.0, m.maxSpeedMps, 0.0)
        m.add(10.0)
        assertEquals(10.0, m.maxSpeedMps, 0.0)
    }
}
