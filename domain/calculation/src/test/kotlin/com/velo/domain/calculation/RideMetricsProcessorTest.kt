package com.velo.domain.calculation

import com.velo.core.model.GpsSignal
import com.velo.core.model.MeasurementSource
import com.velo.core.model.TrackingMode
import com.velo.domain.calculation.Fixes.SEC
import com.velo.domain.calculation.Fixes.fix
import com.velo.domain.calculation.csc.CrankRevolutionData
import com.velo.domain.calculation.csc.CscMeasurement
import com.velo.domain.calculation.csc.WheelRevolutionData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val CIRC = 2.105

/** Ideal wheel sensor (test-only synthetic data): revolutions at a constant rate per phase. */
private class WheelSim(var revs: Long = 0) {
    private var phase = 0.0
    var lastEventSec = 0.0
        private set
    var totalRevs = 0L
        private set
    private var t = 0.0

    fun advanceTo(tSec: Double, speedMps: Double) {
        if (speedMps > 0) {
            val rate = speedMps / CIRC
            var now = t
            while (true) {
                val remaining = (1.0 - phase) / rate
                if (now + remaining > tSec + 1e-12) {
                    phase += (tSec - now) * rate
                    break
                }
                now += remaining
                phase = 0.0
                revs = (revs + 1) % 4_294_967_296L
                totalRevs++
                lastEventSec = now
            }
        }
        t = tSec
    }

    fun data() = WheelRevolutionData(revs, Math.floorMod(Math.round(lastEventSec * 1024), 65_536L).toInt())
}

class RideMetricsProcessorTest {

    private fun RideMetricsProcessor.sensor(key: String, sim: WheelSim, tSec: Double, epoch: Long = 1) =
        onSensorData(key, epoch, CscMeasurement(sim.data(), null), (tSec * SEC).toLong(), CIRC)

    private fun RideMetricsProcessor.gpsFix(meters: Double, tSec: Double, speed: Double) =
        onFix(fix(meters, tSec, speed = speed.toFloat()), (tSec * SEC).toLong())

    private fun at(tSec: Double) = (tSec * SEC).toLong()

    @Test
    fun `gps only delegates to the gps processor`() {
        val p = RideMetricsProcessor(TrackingMode.GPS_ONLY)
        (0..60).forEach { p.gpsFix(5.0 * it, it.toDouble(), 5.0) }
        assertEquals(300.0, p.totals.distanceMeters, 1e-3)
        assertEquals(p.gps.totals.distanceMeters, p.totals.distanceMeters, 0.0)
        assertEquals(60 * SEC, p.totals.movingNanos)
        assertEquals(MeasurementSource.GPS, p.speedSource(at(60.0)))
        assertEquals(5.0, p.currentSpeedMps(at(60.0)), 1e-6)
    }

    @Test
    fun `sensors only - distance, speed and moving time from the wheel`() {
        val p = RideMetricsProcessor(TrackingMode.SENSORS_ONLY)
        val wheel = WheelSim()
        (0..60).forEach { s ->
            wheel.advanceTo(s.toDouble(), 5.0)
            p.sensor("A", wheel, s.toDouble())
        }
        assertEquals(wheel.totalRevs * CIRC, p.totals.distanceMeters, 1e-6)
        assertEquals(300.0, p.totals.distanceMeters, CIRC)
        assertEquals(60 * SEC, p.totals.movingNanos)
        assertEquals(5.0, p.currentSpeedMps(at(60.0)), 0.1)
        assertEquals(MeasurementSource.BLUETOOTH_SENSOR, p.speedSource(at(60.0)))
        assertEquals(GpsSignal.OFF, p.gpsSignal(at(60.0)))
        assertEquals(0.0, p.totals.elevationGainMeters, 0.0)
        assertTrue(p.isMoving(at(60.0)))
    }

    @Test
    fun `sensors only - no source when the sensor is silent`() {
        val p = RideMetricsProcessor(TrackingMode.SENSORS_ONLY)
        assertNull(p.speedSource(0))
        assertEquals(0.0, p.currentSpeedMps(0), 0.0)
        assertFalse(p.isMoving(0))
    }

    @Test
    fun `hybrid with a live sensor never adds gps distance`() {
        val p = RideMetricsProcessor(TrackingMode.HYBRID)
        val wheel = WheelSim()
        var baselineRevs = -1L
        (0..60).forEach { s ->
            val t = s.toDouble()
            p.gpsFix(6.0 * s, t, 6.0) // GPS over-reads on purpose
            wheel.advanceTo(t + 0.5, 5.0)
            p.sensor("A", wheel, t + 0.5)
            if (baselineRevs < 0) baselineRevs = wheel.totalRevs // the first reading is only a baseline
        }
        assertEquals((wheel.totalRevs - baselineRevs) * CIRC, p.totals.distanceMeters, 1e-6)
        assertEquals(MeasurementSource.BLUETOOTH_SENSOR, p.speedSource(at(60.5)))
        assertEquals(5.0, p.currentSpeedMps(at(60.5)), 0.1)
    }

    @Test
    fun `hybrid falls back to gps when the sensor stops and loses no gps interval`() {
        val p = RideMetricsProcessor(TrackingMode.HYBRID)
        val wheel = WheelSim()
        (0..30).forEach { s ->
            val t = s.toDouble()
            p.gpsFix(6.0 * s, t, 6.0)
            wheel.advanceTo(t, 5.0)
            p.sensor("A", wheel, t) // last sensor reading at t = 30
        }
        val sensorDistance = wheel.totalRevs * CIRC
        assertEquals(sensorDistance, p.totals.distanceMeters, 1e-6)

        (31..60).forEach { s -> p.gpsFix(6.0 * s, s.toDouble(), 6.0) }
        p.settlePending(at(60.0))
        // Every GPS interval after the last sensor reading is credited exactly once (30 × 6 m).
        assertEquals(sensorDistance + 180.0, p.totals.distanceMeters, 1e-3)
        assertEquals(MeasurementSource.GPS, p.speedSource(at(60.0)))
        assertEquals(6.0, p.currentSpeedMps(at(60.0)), 1e-6)
    }

    @Test
    fun `hybrid pending gps is discarded when the sensor resumes in time`() {
        val p = RideMetricsProcessor(TrackingMode.HYBRID)
        val wheel = WheelSim()
        (0..10).forEach { s ->
            p.gpsFix(5.0 * s, s.toDouble(), 5.0)
            wheel.advanceTo(s.toDouble(), 5.0)
            p.sensor("A", wheel, s.toDouble())
        }
        // Sensor misses three notifications (radio dropout shorter than the live timeout).
        (11..13).forEach { s -> p.gpsFix(5.0 * s, s.toDouble(), 5.0) }
        wheel.advanceTo(14.0, 5.0)
        p.sensor("A", wheel, 14.0)
        // The revolution delta covers 10..14 s; the held GPS increments must not be added on top.
        assertEquals(wheel.totalRevs * CIRC, p.totals.distanceMeters, 1e-6)
    }

    @Test
    fun `hybrid sensor returning after a gap only sets a baseline`() {
        val p = RideMetricsProcessor(TrackingMode.HYBRID)
        val wheel = WheelSim()
        (0..10).forEach { s ->
            p.gpsFix(5.0 * s, s.toDouble(), 5.0)
            wheel.advanceTo(s.toDouble(), 5.0)
            p.sensor("A", wheel, s.toDouble())
        }
        val atTen = wheel.totalRevs
        (11..30).forEach { s ->
            p.gpsFix(5.0 * s, s.toDouble(), 5.0)
            wheel.advanceTo(s.toDouble(), 5.0) // wheel keeps turning, notifications lost
        }
        p.settlePending(at(30.0))
        val beforeReturn = p.totals.distanceMeters
        assertEquals(atTen * CIRC + 100.0, beforeReturn, 1e-3)
        p.sensor("A", wheel, 30.5)
        assertEquals("returning reading must not re-add the gap", beforeReturn, p.totals.distanceMeters, 1e-9)
        wheel.advanceTo(31.5, 5.0)
        p.sensor("A", wheel, 31.5)
        assertTrue(p.totals.distanceMeters > beforeReturn)
    }

    @Test
    fun `reconnect resets the counter baseline`() {
        val p = RideMetricsProcessor(TrackingMode.SENSORS_ONLY)
        val wheel = WheelSim()
        (0..10).forEach { s ->
            wheel.advanceTo(s.toDouble(), 5.0)
            p.sensor("A", wheel, s.toDouble(), epoch = 1)
        }
        val before = p.totals.distanceMeters
        wheel.advanceTo(20.0, 5.0) // disconnected for 10 s while riding
        p.sensor("A", wheel, 20.0, epoch = 2)
        assertEquals(before, p.totals.distanceMeters, 1e-9)
    }

    @Test
    fun `pause does not credit revolutions made while paused`() {
        val p = RideMetricsProcessor(TrackingMode.SENSORS_ONLY)
        val wheel = WheelSim()
        (0..10).forEach { s ->
            wheel.advanceTo(s.toDouble(), 5.0)
            p.sensor("A", wheel, s.toDouble())
        }
        val before = p.totals.distanceMeters
        p.breakSegment()
        wheel.advanceTo(12.0, 5.0)
        p.sensor("A", wheel, 12.0)
        assertEquals(before, p.totals.distanceMeters, 1e-9)
    }

    @Test
    fun `restore keeps totals and starts from a fresh baseline`() {
        val p = RideMetricsProcessor(TrackingMode.SENSORS_ONLY)
        p.restore(RideTotals(1_000.0, 200 * SEC, 9.0, 0.0), lastSegment = -1)
        val wheel = WheelSim(revs = 5_000)
        wheel.advanceTo(1.0, 5.0)
        p.sensor("A", wheel, 1.0)
        assertEquals(1_000.0, p.totals.distanceMeters, 0.0)
        assertEquals(9.0, p.totals.maxSpeedMps, 0.0)
    }

    @Test
    fun `only one wheel sensor is credited`() {
        val p = RideMetricsProcessor(TrackingMode.SENSORS_ONLY)
        val a = WheelSim()
        val b = WheelSim(revs = 9_000)
        (0..20).forEach { s ->
            a.advanceTo(s.toDouble(), 5.0)
            b.advanceTo(s.toDouble(), 5.0)
            p.sensor("A", a, s.toDouble())
            p.sensor("B", b, s + 0.2)
        }
        assertEquals(a.totalRevs * CIRC, p.totals.distanceMeters, 1e-6)
    }

    @Test
    fun `second wheel sensor takes over when the first goes silent`() {
        val p = RideMetricsProcessor(TrackingMode.SENSORS_ONLY)
        val a = WheelSim()
        val b = WheelSim()
        (0..10).forEach { s ->
            a.advanceTo(s.toDouble(), 5.0)
            p.sensor("A", a, s.toDouble())
        }
        val fromA = p.totals.distanceMeters
        (17..30).forEach { s ->
            b.advanceTo(s.toDouble(), 5.0)
            p.sensor("B", b, s.toDouble())
        }
        assertTrue(p.totals.distanceMeters > fromA)
        assertEquals(MeasurementSource.BLUETOOTH_SENSOR, p.speedSource(at(30.0)))
    }

    @Test
    fun `cadence comes from the crank sensor and disappears when it goes silent`() {
        val p = RideMetricsProcessor(TrackingMode.HYBRID)
        assertNull(p.cadenceRpm(0))
        // 90 rpm: one revolution every 2/3 s.
        p.onSensorData("C", 1, CscMeasurement(null, CrankRevolutionData(10, 0)), at(0.0), CIRC)
        val reading = p.onSensorData("C", 1, CscMeasurement(null, CrankRevolutionData(11, 683)), at(1.0), CIRC)
        assertEquals(90, reading.cadenceRpm)
        assertNull(reading.speedMps)
        assertEquals(90, p.cadenceRpm(at(2.0)))
        assertNull(p.cadenceRpm(at(7.0)))
        // A cadence-only sensor never makes the wheel "live": GPS stays the speed source.
        assertEquals(MeasurementSource.GPS, p.speedSource(at(1.0)))
    }
}
