package com.velo.domain.analytics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.UUID

class PersonalRecordsTest {
    private fun records(vararg rides: com.velo.core.model.RideSession) =
        PersonalRecordFinder.find(DailyRideIndex.build(rides.toList(), BERLIN), DayOfWeek.MONDAY)

    @Test
    fun `no rides, no records`() {
        assertTrue(records().isEmpty)
    }

    @Test
    fun `ride records point at the ride that set them`() {
        val long = ride(local("2026-05-01T08:00:00"), 80_000.0, 200.0, maxSpeedMps = 14.0, elevationGain = 900.0)
        val fast = ride(local("2026-05-03T08:00:00"), 30_000.0, 50.0, maxSpeedMps = 16.5, elevationGain = 120.0)
        val r = records(long, fast)
        assertEquals(long.id, r.longestDistance!!.rideId)
        assertEquals(80_000.0, r.longestDistance!!.value, 0.0)
        assertEquals(long.id, r.longestMovingTime!!.rideId)
        assertEquals(fast.id, r.fastestAverageSpeed!!.rideId)
        assertEquals(10.0, r.fastestAverageSpeed!!.value, 1e-12)
        assertEquals(fast.id, r.topSpeed!!.rideId)
        assertEquals(long.id, r.mostElevationGain!!.rideId)
    }

    @Test
    fun `short rides cannot hold the average speed record`() {
        val sprint = ride(local("2026-05-01T08:00:00"), 2_000.0, 3.0) // 40 km/h for 2 km
        val tooQuick = ride(local("2026-05-01T09:00:00"), 6_000.0, 9.0) // 6 km but under 10 min
        assertNull(records(sprint, tooQuick).fastestAverageSpeed)
        val real = ride(local("2026-05-02T08:00:00"), 5_000.0, 10.0)
        assertEquals(real.id, records(sprint, tooQuick, real).fastestAverageSpeed!!.rideId)
    }

    @Test
    fun `the earlier ride keeps a tied record`() {
        val first = ride(local("2026-05-01T08:00:00"), 20_000.0, 60.0, id = UUID(0, 2))
        val second = ride(local("2026-05-02T08:00:00"), 20_000.0, 60.0, id = UUID(0, 1))
        assertEquals(first.id, records(second, first).longestDistance!!.rideId)
    }

    @Test
    fun `best day, week, month and streak use local dates`() {
        val r = records(
            ride(local("2026-05-04T08:00:00"), 10_000.0, 30.0), // Mon
            ride(local("2026-05-04T18:00:00"), 15_000.0, 40.0), // Mon again: best day 25 km
            ride(local("2026-05-05T08:00:00"), 20_000.0, 50.0), // Tue
            ride(local("2026-05-06T08:00:00"), 5_000.0, 20.0), // Wed: 3-day streak
            ride(local("2026-06-01T08:00:00"), 30_000.0, 80.0), // June
            ride(local("2026-06-01T23:30:00"), 1_000.0, 5.0), // still June 1 locally (21:30Z)
        )
        assertEquals(PeriodRecord(AnalyticsPeriod.DAY, LocalDate.of(2026, 6, 1), 31_000.0), r.bestDay)
        assertEquals(PeriodRecord(AnalyticsPeriod.WEEK, LocalDate.of(2026, 5, 4), 50_000.0), r.bestWeek)
        assertEquals(PeriodRecord(AnalyticsPeriod.MONTH, LocalDate.of(2026, 5, 1), 50_000.0), r.bestMonth)
        assertEquals(StreakRecord(3, LocalDate.of(2026, 5, 4), LocalDate.of(2026, 5, 6)), r.longestStreak)
    }

    @Test
    fun `rides without moving time or distance set no ride records`() {
        val empty = ride(local("2026-05-01T08:00:00"), 0.0, 0.0)
        val r = records(empty)
        assertNull(r.longestDistance)
        assertNull(r.fastestAverageSpeed)
        assertNull(r.topSpeed)
        assertNull(r.bestDay)
        assertEquals(1, r.longestStreak!!.days)
    }
}
