package com.velo.domain.analytics

import com.velo.core.model.RideStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RideTotalsTest {
    private val t = local("2026-06-01T08:00:00")

    @Test
    fun `average speed is weighted by moving time, not a mean of ride averages`() {
        // 10 km in 20 min (30 km/h) + 30 km in 120 min (15 km/h)
        val totals = RideTotals.of(listOf(ride(t, 10_000.0, 20.0), ride(t, 30_000.0, 120.0)))
        val kmh = totals.averageSpeedMps!! * 3.6
        assertEquals(40_000.0 / (140 * 60) * 3.6, kmh, 1e-9) // 17.14 km/h
        assertEquals(17.142857, kmh, 1e-5)
        // The naive mean of averages would be 22.5 km/h.
        assertEquals(2, totals.rideCount)
        assertEquals(20_000.0, totals.averageDistancePerRideMeters!!, 1e-9)
    }

    @Test
    fun `distance without moving time is counted but does not inflate the average`() {
        val totals = RideTotals.of(listOf(ride(t, 12_000.0, 30.0), ride(t, 500.0, 0.0, RideStatus.INTERRUPTED)))
        assertEquals(12_500.0, totals.distanceMeters, 1e-9)
        assertEquals(12_000.0 / 1_800, totals.averageSpeedMps!!, 1e-12)
    }

    @Test
    fun `no moving time means no average speed`() {
        assertNull(RideTotals.EMPTY.averageSpeedMps)
        assertNull(RideTotals.EMPTY.averageDistancePerRideMeters)
        assertNull(RideTotals.of(ride(t, 0.0, 0.0)).averageSpeedMps)
    }

    @Test
    fun `max speed and elevation combine correctly and bad stored values count as zero`() {
        val totals = RideTotals.of(
            listOf(
                ride(t, 1_000.0, 5.0, maxSpeedMps = 9.0, elevationGain = 40.0),
                ride(t, 1_000.0, 5.0, maxSpeedMps = 12.5, elevationGain = 15.0),
                ride(t, Double.NaN, 5.0, maxSpeedMps = Double.POSITIVE_INFINITY, elevationGain = -3.0),
            ),
        )
        assertEquals(12.5, totals.maxSpeedMps, 0.0)
        assertEquals(55.0, totals.elevationGainMeters, 1e-9)
        assertEquals(2_000.0, totals.distanceMeters, 1e-9)
    }

    @Test
    fun `interrupted rides count and rides still being recorded do not`() {
        val rides = listOf(
            ride(t, 1_000.0, 5.0, RideStatus.COMPLETED),
            ride(t, 2_000.0, 5.0, RideStatus.INTERRUPTED),
            ride(t, 4_000.0, 5.0, RideStatus.ACTIVE),
            ride(t, 8_000.0, 5.0, RideStatus.PAUSED),
        )
        val index = DailyRideIndex.build(rides, BERLIN)
        assertEquals(3_000.0, index.totalsOn(java.time.LocalDate.of(2026, 6, 1)).distanceMeters, 1e-9)
        assertEquals(2, index.rides.size)
    }
}
