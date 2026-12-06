package com.velo.domain.calculation.csc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val S = 1_000_000_000L
private const val CIRC = 2.105

class RevolutionProcessorTest {

    private val wheel = WheelRevolutionProcessor()
    private val crank = CrankRevolutionProcessor()

    private fun w(revs: Long, time: Int, atSeconds: Double) =
        wheel.onData(WheelRevolutionData(revs, time), (atSeconds * S).toLong(), CIRC)

    private fun c(revs: Int, time: Int, atSeconds: Double) =
        crank.onData(CrankRevolutionData(revs, time), (atSeconds * S).toLong())

    @Test
    fun `first reading is only a baseline`() {
        assertEquals(WheelUpdate.Baseline(BaselineReason.FIRST_READING), w(100, 0, 0.0))
        assertEquals(0.0, wheel.speedAt(0)!!, 0.0)
    }

    @Test
    fun `no data yet gives null speed and cadence`() {
        assertNull(wheel.speedAt(0))
        assertNull(crank.cadenceAt(0))
    }

    @Test
    fun `speed is revolutions times circumference over event time`() {
        w(100, 0, 0.0)
        val update = w(103, 1024, 1.0) as WheelUpdate.Revolutions
        assertEquals(3L, update.revolutions)
        assertEquals(3 * CIRC, update.distanceMeters, 1e-9)
        assertEquals(3 * CIRC, update.speedMps!!, 1e-9)
    }

    @Test
    fun `repeated event is not new data and speed decays to zero after the timeout`() {
        w(100, 0, 0.0)
        w(103, 1024, 1.0)
        assertEquals(WheelUpdate.NoNewEvent, w(103, 1024, 2.0))
        assertEquals(3 * CIRC, wheel.speedAt((3.9 * S).toLong())!!, 1e-9)
        assertEquals(0.0, wheel.speedAt((4.1 * S).toLong())!!, 0.0)
    }

    @Test
    fun `event time rollover at 64 seconds`() {
        w(100, 65_000, 0.0)
        // 65000 -> 488 is 1024 units (1 s) across the wrap.
        val update = w(102, 488, 1.0) as WheelUpdate.Revolutions
        assertEquals(2 * CIRC, update.speedMps!!, 1e-9)
    }

    @Test
    fun `uint32 wheel counter rollover`() {
        w(4_294_967_294L, 0, 0.0)
        val update = w(1, 1024, 1.0) as WheelUpdate.Revolutions
        assertEquals(3L, update.revolutions)
    }

    @Test
    fun `uint16 crank counter rollover`() {
        c(65_534, 0, 0.0)
        val update = c(0, 1365, 1.0) as CrankUpdate.Revolutions // 2 revs in 1.333 s = 90 rpm
        assertEquals(2, update.revolutions)
        assertEquals(90.0, update.cadenceRpm!!, 0.1)
    }

    @Test
    fun `counter going backwards is treated as a sensor reset`() {
        w(5_000, 1000, 0.0)
        assertEquals(WheelUpdate.Baseline(BaselineReason.IMPLAUSIBLE), w(3, 1500, 1.0))
        // The new values are the baseline from now on.
        val next = w(5, 2524, 2.0) as WheelUpdate.Revolutions
        assertEquals(2L, next.revolutions)
    }

    @Test
    fun `revolutions with unchanged event time are invalid`() {
        w(100, 1000, 0.0)
        assertEquals(WheelUpdate.Baseline(BaselineReason.INVALID_EVENT_TIME), w(105, 1000, 1.0))
    }

    @Test
    fun `implausible speed is dropped`() {
        w(100, 0, 0.0)
        // 20 revolutions in one second = 42 m/s.
        assertEquals(WheelUpdate.Baseline(BaselineReason.IMPLAUSIBLE), w(120, 1024, 1.0))
    }

    @Test
    fun `implausible cadence is dropped`() {
        c(10, 0, 0.0)
        // 5 revolutions in one second = 300 rpm.
        assertEquals(CrankUpdate.Baseline(BaselineReason.IMPLAUSIBLE), c(15, 1024, 1.0))
    }

    @Test
    fun `long gap between notifications re-baselines because event time may have wrapped`() {
        w(100, 0, 0.0)
        assertEquals(WheelUpdate.Baseline(BaselineReason.GAP), w(110, 2048, 61.0))
    }

    @Test
    fun `first revolution after a stop longer than the wrap counts distance but no speed`() {
        w(100, 0, 0.0)
        w(101, 1024, 1.0)
        // Stationary for 70 s: the sensor repeats its last event every second.
        var t = 2.0
        while (t < 71.0) {
            assertEquals(WheelUpdate.NoNewEvent, w(101, 1024, t))
            t += 1.0
        }
        val update = w(102, 1024 + 70 * 1024 % 65_536, 71.0) as WheelUpdate.Revolutions
        assertEquals(CIRC, update.distanceMeters, 1e-9)
        assertNull(update.speedMps)
    }

    @Test
    fun `reset forgets the baseline`() {
        w(100, 0, 0.0)
        wheel.reset()
        assertEquals(WheelUpdate.Baseline(BaselineReason.FIRST_READING), w(200, 1024, 1.0))
        assertTrue(wheel.speedAt(S) == 0.0)
    }

    @Test
    fun `cadence decays to zero after the timeout`() {
        c(10, 0, 0.0)
        c(11, 683, 1.0) // ~90 rpm
        assertEquals(90.0, crank.cadenceAt((2.0 * S).toLong())!!, 0.2)
        assertEquals(0.0, crank.cadenceAt((4.5 * S).toLong())!!, 0.0)
    }
}
