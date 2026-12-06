package com.velo.domain.analytics

import com.velo.core.model.RideStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ProgressReportTest {
    private val calendar = calendarAt("2026-06-10T18:00:00") // Wednesday

    @Test
    fun `buckets end with the current period, oldest first, and empty periods are real zeros`() {
        val rides = listOf(ride(local("2026-06-08T08:00:00"), 5_000.0, 15.0), ride(local("2026-06-10T08:00:00"), 7_000.0, 20.0))
        val report = ProgressReportBuilder.build(rides, AnalyticsPeriod.DAY, calendar, 10_000.0, 50_000.0)
        assertEquals(7, report.buckets.size)
        assertEquals(LocalDate.of(2026, 6, 4), report.buckets.first().start)
        assertEquals(LocalDate.of(2026, 6, 10), report.current.start)
        assertEquals(listOf(0.0, 0.0, 0.0, 0.0, 5_000.0, 0.0, 7_000.0), report.buckets.map { it.totals.distanceMeters })
        assertEquals(0, report.buckets[5].totals.rideCount)
        assertNull("a day without rides has no average speed, not 0", report.buckets[5].totals.averageSpeedMps)
        assertEquals(LocalDate.of(2026, 6, 9), report.previous!!.start)
    }

    @Test
    fun `weekly and monthly bucket counts and goals`() {
        val week = ProgressReportBuilder.build(emptyList(), AnalyticsPeriod.WEEK, calendar, 10_000.0, 50_000.0)
        assertEquals(8, week.buckets.size)
        assertEquals(LocalDate.of(2026, 6, 8), week.current.start)
        assertEquals(50_000.0, week.bucketGoalMeters!!, 0.0)
        val month = ProgressReportBuilder.build(emptyList(), AnalyticsPeriod.MONTH, calendar, 10_000.0, 50_000.0)
        assertEquals(12, month.buckets.size)
        assertEquals(LocalDate.of(2025, 7, 1), month.buckets.first().start)
        assertNull("no monthly goal exists", month.bucketGoalMeters)
        assertNull(month.bucketsMeetingGoal)
        assertFalse(month.hasRides)
    }

    @Test
    fun `period average speed is weighted across the rides in the bucket`() {
        val rides = listOf(ride(local("2026-06-09T08:00:00"), 10_000.0, 20.0), ride(local("2026-06-10T08:00:00"), 30_000.0, 120.0))
        val report = ProgressReportBuilder.build(rides, AnalyticsPeriod.WEEK, calendar, 10_000.0, 50_000.0)
        assertEquals(40_000.0 / 8_400, report.current.totals.averageSpeedMps!!, 1e-12)
    }

    @Test
    fun `interrupted rides count towards periods, goals and records`() {
        val rides = listOf(
            ride(local("2026-06-10T07:00:00"), 6_000.0, 15.0, RideStatus.INTERRUPTED),
            ride(local("2026-06-10T17:00:00"), 9_000.0, 20.0, RideStatus.ACTIVE), // still recording: excluded
        )
        val report = ProgressReportBuilder.build(rides, AnalyticsPeriod.DAY, calendar, 5_000.0, 50_000.0)
        assertEquals(6_000.0, report.current.totals.distanceMeters, 0.0)
        assertTrue(report.goals.today.isMet)
        assertEquals(6_000.0, report.records.longestDistance!!.value, 0.0)
        assertEquals(1, report.allTime.rideCount)
    }

    @Test
    fun `goal status, streaks and days met`() {
        val daily = 10_000.0
        val rides = listOf(
            ride(local("2026-06-06T08:00:00"), 12_000.0, 30.0), // Sat (previous week)
            ride(local("2026-06-07T08:00:00"), 11_000.0, 30.0), // Sun
            ride(local("2026-06-08T08:00:00"), 10_000.0, 30.0), // Mon — exactly the goal
            ride(local("2026-06-09T08:00:00"), 6_000.0, 20.0), // Tue — missed
            ride(local("2026-06-09T18:00:00"), 5_000.0, 15.0), // Tue — second ride makes 11 km
            ride(local("2026-06-10T08:00:00"), 4_000.0, 10.0), // Wed (today) — not met yet
        )
        val goals = ProgressReportBuilder.build(rides, AnalyticsPeriod.DAY, calendar, daily, 30_000.0).goals
        assertEquals(4_000.0, goals.today.achievedMeters, 0.0)
        assertEquals(0.4, goals.today.progress, 1e-12)
        assertFalse(goals.today.isMet)
        assertEquals(6_000.0, goals.today.remainingMeters, 1e-9)
        assertEquals("today is not over, so the streak runs to yesterday", 4, goals.dailyStreakDays)
        assertEquals(2, goals.daysMetThisWeek)
        assertEquals(25_000.0, goals.thisWeek.achievedMeters, 0.0)
        assertFalse(goals.thisWeek.isMet)
        assertEquals("previous week had 23 km < 30 km", 0, goals.weeklyStreakWeeks)
    }

    @Test
    fun `a met current period extends the streak`() {
        val rides = listOf(
            ride(local("2026-06-09T08:00:00"), 10_000.0, 30.0),
            ride(local("2026-06-10T08:00:00"), 10_000.0, 30.0),
            ride(local("2026-06-01T08:00:00"), 20_000.0, 60.0), // previous week: 20 km
        )
        val goals = ProgressReportBuilder.build(rides, AnalyticsPeriod.WEEK, calendar, 10_000.0, 20_000.0).goals
        assertEquals(2, goals.dailyStreakDays)
        assertTrue(goals.thisWeek.isMet)
        assertEquals(2, goals.weeklyStreakWeeks)
        val report = ProgressReportBuilder.build(rides, AnalyticsPeriod.WEEK, calendar, 10_000.0, 20_000.0)
        assertEquals(2, report.bucketsMeetingGoal)
    }

    @Test
    fun `no rides means no streaks and zero progress`() {
        val goals = ProgressReportBuilder.build(emptyList(), AnalyticsPeriod.DAY, calendar, 10_000.0, 50_000.0).goals
        assertEquals(0, goals.dailyStreakDays)
        assertEquals(0, goals.weeklyStreakWeeks)
        assertEquals(0.0, goals.today.progress, 0.0)
    }

    @Test
    fun `a goal of zero is never met`() {
        val rides = listOf(ride(local("2026-06-10T08:00:00"), 10_000.0, 30.0))
        val goals = ProgressReportBuilder.build(rides, AnalyticsPeriod.DAY, calendar, 0.0, 0.0).goals
        assertFalse(goals.today.isMet)
        assertEquals(0, goals.dailyStreakDays)
        assertEquals(0.0, goals.today.progress, 0.0)
    }
}
