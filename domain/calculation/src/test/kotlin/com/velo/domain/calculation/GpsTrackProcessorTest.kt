package com.velo.domain.calculation

import com.velo.core.model.GpsSignal
import com.velo.domain.calculation.Fixes.SEC
import com.velo.domain.calculation.Fixes.feed
import com.velo.domain.calculation.Fixes.fix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GpsTrackProcessorTest {
    private val p = GpsTrackProcessor()

    /** Rides north at [speed] m/s for [seconds], 1 Hz, starting at [startSec]/[startMeters]. */
    private fun ride(speed: Double, seconds: Int, startSec: Double = 0.0, startMeters: Double = 0.0) =
        (0..seconds).map { i -> p.feed(fix(startMeters + speed * i, startSec + i, speed = speed.toFloat())) }

    @Test
    fun `steady ride accumulates distance, moving time and average speed`() {
        ride(speed = 5.0, seconds = 60)
        assertEquals(300.0, p.distanceMeters, 1e-3)
        assertEquals(60 * SEC, p.movingNanos)
        assertEquals(5.0, SpeedCalculator.averageSpeed(p.distanceMeters, p.movingNanos / 1_000_000), 1e-3)
        assertEquals(5.0, p.totals.maxSpeedMps, 1e-3)
        assertEquals(0, p.segment)
    }

    @Test
    fun `first fix anchors segment without distance`() {
        val r = p.feed(fix(0.0, 0.0, speed = 5f)) as FixResult.Accepted
        assertTrue(r.startsNewSegment)
        assertEquals(0.0, r.distanceAddedMeters, 0.0)
        assertEquals(0, r.segment)
    }

    @Test
    fun `stationary jitter adds no distance or moving time`() {
        val jitter = listOf(0.0, 2.0, -1.5, 1.0, -2.0, 0.5, 1.8, -0.7)
        jitter.forEachIndexed { i, m -> p.feed(fix(m, i.toDouble(), accuracy = 6f, speed = 0.2f)) }
        assertEquals(0.0, p.distanceMeters, 0.0)
        assertEquals(0L, p.movingNanos)
        assertFalse(p.isMoving)
    }

    @Test
    fun `stopping halts moving time after the stop delay`() {
        ride(speed = 5.0, seconds = 10)
        // stand still at 50 m for 10 s
        (11..20).forEach { t -> p.feed(fix(50.0, t.toDouble(), speed = 0f)) }
        // moving through t=13 (stop confirmed 3 s after the first slow fix at t=11 → stops at t=14)
        assertEquals(13 * SEC, p.movingNanos)
        assertFalse(p.isMoving)
        assertEquals(50.0, p.distanceMeters, 1e-3)
    }

    @Test
    fun `inaccurate fixes are rejected`() {
        p.feed(fix(0.0, 0.0))
        val r = p.feed(fix(5.0, 1.0, accuracy = 40f))
        assertEquals(FixResult.Rejected(RejectionReason.INACCURATE), r)
        assertEquals(FixResult.Rejected(RejectionReason.INACCURATE), p.feed(fix(5.0, 2.0, accuracy = null)))
    }

    @Test
    fun `first fix needs stricter accuracy`() {
        assertEquals(FixResult.Rejected(RejectionReason.INACCURATE), p.feed(fix(0.0, 0.0, accuracy = 22f)))
        assertTrue(p.feed(fix(0.0, 1.0, accuracy = 15f)) is FixResult.Accepted)
        assertTrue("later fixes may be up to 25 m", p.feed(fix(5.0, 2.0, accuracy = 22f, speed = 5f)) is FixResult.Accepted)
    }

    @Test
    fun `invalid coordinates are rejected`() {
        assertEquals(FixResult.Rejected(RejectionReason.INVALID_COORDINATE), p.feed(fix(0.0, 0.0, lat = 0.0, lon = 0.0)))
        assertEquals(FixResult.Rejected(RejectionReason.INVALID_COORDINATE), p.feed(fix(0.0, 0.0, lat = 95.0)))
        assertEquals(FixResult.Rejected(RejectionReason.INVALID_COORDINATE), p.feed(fix(0.0, 0.0, lat = Double.NaN)))
    }

    @Test
    fun `duplicate and out of order fixes are rejected`() {
        p.feed(fix(0.0, 0.0, speed = 5f))
        p.feed(fix(5.0, 1.0, speed = 5f))
        assertEquals(FixResult.Rejected(RejectionReason.DUPLICATE), p.feed(fix(5.0, 1.0, speed = 5f)))
        assertEquals(FixResult.Rejected(RejectionReason.DUPLICATE), p.feed(fix(5.5, 1.1, speed = 5f)))
        assertEquals(FixResult.Rejected(RejectionReason.OUT_OF_ORDER), p.feed(fix(2.0, 0.5, speed = 5f)))
        assertEquals(5.0, p.distanceMeters, 1e-6)
    }

    @Test
    fun `stale fixes are rejected`() {
        val stale = fix(0.0, 0.0)
        assertEquals(FixResult.Rejected(RejectionReason.STALE), p.onFix(stale, nowNanos = 11 * SEC))
        assertTrue(p.onFix(stale, nowNanos = 9 * SEC) is FixResult.Accepted)
    }

    @Test
    fun `single gps jump is rejected and distance is unaffected`() {
        ride(speed = 5.0, seconds = 5) // at 25 m, t=5
        assertEquals(FixResult.Rejected(RejectionReason.JUMP), p.feed(fix(525.0, 6.0, speed = 5f)))
        p.feed(fix(30.0, 7.0, speed = 5f)) // back on track: 5 m in 2 s
        assertEquals(30.0, p.distanceMeters, 1e-3)
    }

    @Test
    fun `persistent jump re-anchors without adding the jump distance`() {
        ride(speed = 5.0, seconds = 5) // 25 m
        p.feed(fix(1025.0, 6.0, speed = 5f))
        p.feed(fix(1030.0, 7.0, speed = 5f))
        val r = p.feed(fix(1035.0, 8.0, speed = 5f))
        assertTrue(r is FixResult.Accepted && r.startsNewSegment)
        assertEquals(1, p.segment)
        assertEquals(25.0, p.distanceMeters, 1e-3)
        p.feed(fix(1040.0, 9.0, speed = 5f))
        assertEquals(30.0, p.distanceMeters, 1e-3)
    }

    @Test
    fun `small displacement within accuracy is not a jump even at short interval`() {
        p.feed(fix(0.0, 0.0, accuracy = 10f, speed = 5f))
        // 12 m in 0.3 s = 40 m/s implied, but within combined accuracy (20 m): not a jump
        assertTrue(p.feed(fix(12.0, 0.3, accuracy = 10f, speed = 5f)) is FixResult.Accepted)
    }

    @Test
    fun `signal gap starts a new segment and is not bridged`() {
        ride(speed = 5.0, seconds = 10) // 50 m at t=10
        val r = p.feed(fix(150.0, 30.0, speed = 5f)) // 20 s gap
        assertTrue(r is FixResult.Accepted && r.startsNewSegment)
        assertEquals(1, p.segment)
        assertEquals(50.0, p.distanceMeters, 1e-3)
        assertEquals(10 * SEC, p.movingNanos)
    }

    @Test
    fun `break segment after pause does not bridge distance`() {
        ride(speed = 5.0, seconds = 4) // 20 m
        p.breakSegment()
        p.feed(fix(200.0, 10.0, speed = 5f))
        p.feed(fix(205.0, 11.0, speed = 5f))
        assertEquals(25.0, p.distanceMeters, 1e-3)
        assertEquals(1, p.segment)
    }

    @Test
    fun `derived speed is used when the receiver reports none`() {
        (0..10).forEach { i -> p.feed(fix(i * 6.0, i.toDouble(), speed = null)) }
        assertEquals(6.0, p.currentSpeedMps, 1e-3)
        assertEquals(60.0, p.distanceMeters, 1e-3)
    }

    @Test
    fun `speed spike does not set max speed`() {
        ride(speed = 5.0, seconds = 3)
        p.feed(fix(20.0, 4.0, speed = 29f)) // doppler spike, position consistent
        p.feed(fix(25.0, 5.0, speed = 5f))
        p.feed(fix(30.0, 6.0, speed = 5f))
        assertEquals(5.0, p.totals.maxSpeedMps, 1e-3)
    }

    @Test
    fun `elevation gain from accepted fixes`() {
        (0..10).forEach { i -> p.feed(fix(i * 5.0, i.toDouble(), speed = 5f, altitude = 100.0 + i)) }
        assertEquals(9.0, p.totals.elevationGainMeters, 1e-9) // 100→103→106→109 (threshold 3 m)
    }

    @Test
    fun `restore continues totals and starts a new segment`() {
        p.restore(GpsTotals(1_000.0, 200 * SEC, 9.0, 12.0), lastSegment = 2)
        val r = p.feed(fix(0.0, 0.0, speed = 5f))
        assertTrue(r is FixResult.Accepted && r.startsNewSegment)
        assertEquals(3, p.segment)
        p.feed(fix(5.0, 1.0, speed = 5f))
        assertEquals(1_005.0, p.distanceMeters, 1e-3)
        assertEquals(9.0, p.totals.maxSpeedMps, 0.0)
        assertEquals(12.0, p.totals.elevationGainMeters, 0.0)
    }

    @Test
    fun `signal states`() {
        assertEquals(GpsSignal.ACQUIRING, p.signal(0))
        p.onFix(fix(0.0, 0.0, accuracy = 50f), 0)
        assertEquals(GpsSignal.WEAK, p.signal(0))
        p.feed(fix(0.0, 1.0, speed = 0f))
        assertEquals(GpsSignal.GOOD, p.signal(2 * SEC))
        p.onFix(fix(1.0, 2.0, accuracy = 60f), 2 * SEC)
        assertEquals(GpsSignal.WEAK, p.signal(3 * SEC))
        assertEquals(GpsSignal.LOST, p.signal(20 * SEC))
    }
}
