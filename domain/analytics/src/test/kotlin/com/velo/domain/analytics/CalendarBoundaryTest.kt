package com.velo.domain.analytics

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Local-calendar boundaries: midnight, week start, month and year ends, leap day, DST and zone changes. */
class CalendarBoundaryTest {

    private fun dayTotals(vararg rides: Pair<Instant, Double>, zone: ZoneId = BERLIN) =
        DailyRideIndex.build(rides.map { ride(it.first, it.second, 10.0) }, zone)

    @Test
    fun `local midnight, not UTC midnight, separates days`() {
        // Berlin is UTC+2 in June: 21:59:59Z is 23:59:59 on June 1, 22:00:00Z is 00:00 on June 2.
        val index = dayTotals(Instant.parse("2026-06-01T21:59:59Z") to 1_000.0, Instant.parse("2026-06-01T22:00:00Z") to 2_000.0)
        assertEquals(1_000.0, index.totalsOn(LocalDate.of(2026, 6, 1)).distanceMeters, 0.0)
        assertEquals(2_000.0, index.totalsOn(LocalDate.of(2026, 6, 2)).distanceMeters, 0.0)
    }

    @Test
    fun `a ride crossing midnight belongs to the day it started`() {
        val index = DailyRideIndex.build(listOf(ride(local("2026-06-01T23:30:00"), 30_000.0, 90.0)), BERLIN)
        assertEquals(30_000.0, index.totalsOn(LocalDate.of(2026, 6, 1)).distanceMeters, 0.0)
        assertEquals(0.0, index.totalsOn(LocalDate.of(2026, 6, 2)).distanceMeters, 0.0)
    }

    @Test
    fun `week boundaries follow the locale's first day of week`() {
        // Sunday 2026-06-07 and Monday 2026-06-08.
        val index = dayTotals(local("2026-06-07T10:00:00") to 1_000.0, local("2026-06-08T10:00:00") to 2_000.0)
        val monday = RideAnalytics.buckets(index, AnalyticsPeriod.WEEK, calendarAt("2026-06-08T12:00:00", firstDay = DayOfWeek.MONDAY), 2)
        assertEquals(LocalDate.of(2026, 6, 8), monday.last().start)
        assertEquals(2_000.0, monday.last().totals.distanceMeters, 0.0)
        assertEquals(1_000.0, monday.first().totals.distanceMeters, 0.0)

        val sunday = RideAnalytics.buckets(index, AnalyticsPeriod.WEEK, calendarAt("2026-06-08T12:00:00", firstDay = DayOfWeek.SUNDAY), 2)
        assertEquals(LocalDate.of(2026, 6, 7), sunday.last().start)
        assertEquals(3_000.0, sunday.last().totals.distanceMeters, 0.0)
        assertEquals(0.0, sunday.first().totals.distanceMeters, 0.0)
    }

    @Test
    fun `month and leap-day boundaries`() {
        val index = dayTotals(
            local("2028-02-29T23:59:00") to 1_000.0, // leap day
            local("2028-03-01T00:01:00") to 2_000.0,
        )
        val months = RideAnalytics.buckets(index, AnalyticsPeriod.MONTH, calendarAt("2028-03-15T09:00:00"), 2)
        assertEquals(LocalDate.of(2028, 2, 1), months[0].start)
        assertEquals(LocalDate.of(2028, 3, 1), months[0].endExclusive)
        assertEquals(1_000.0, months[0].totals.distanceMeters, 0.0)
        assertEquals(2_000.0, months[1].totals.distanceMeters, 0.0)
    }

    @Test
    fun `a week spanning new year is one week`() {
        val index = dayTotals(local("2026-12-31T10:00:00") to 1_000.0, local("2027-01-02T10:00:00") to 2_000.0)
        val week = RideAnalytics.buckets(index, AnalyticsPeriod.WEEK, calendarAt("2027-01-03T10:00:00"), 1).single()
        assertEquals(LocalDate.of(2026, 12, 28), week.start)
        assertEquals(LocalDate.of(2027, 1, 4), week.endExclusive)
        assertEquals(3_000.0, week.totals.distanceMeters, 0.0)
    }

    @Test
    fun `spring-forward day is 23 hours long and keeps its rides`() {
        // Berlin 2026-03-29: clocks jump from 02:00 to 03:00.
        val (from, to) = CalendarPeriods.instantRange(LocalDate.of(2026, 3, 29), LocalDate.of(2026, 3, 30), BERLIN)
        assertEquals(Duration.ofHours(23), Duration.between(from, to))
        val index = dayTotals(
            Instant.parse("2026-03-28T23:30:00Z") to 1_000.0, // 00:30 CET on the 29th
            Instant.parse("2026-03-29T21:30:00Z") to 2_000.0, // 23:30 CEST on the 29th
            Instant.parse("2026-03-29T22:00:00Z") to 4_000.0, // 00:00 CEST on the 30th
        )
        assertEquals(3_000.0, index.totalsOn(LocalDate.of(2026, 3, 29)).distanceMeters, 0.0)
        assertEquals(4_000.0, index.totalsOn(LocalDate.of(2026, 3, 30)).distanceMeters, 0.0)
    }

    @Test
    fun `fall-back day is 25 hours long and the repeated hour is not double-assigned`() {
        // Berlin 2026-10-25: 03:00 CEST becomes 02:00 CET, so 02:30 happens twice.
        val (from, to) = CalendarPeriods.instantRange(LocalDate.of(2026, 10, 25), LocalDate.of(2026, 10, 26), BERLIN)
        assertEquals(Duration.ofHours(25), Duration.between(from, to))
        val index = dayTotals(
            Instant.parse("2026-10-25T00:30:00Z") to 1_000.0, // 02:30 CEST
            Instant.parse("2026-10-25T01:30:00Z") to 2_000.0, // 02:30 CET
            Instant.parse("2026-10-25T22:59:00Z") to 4_000.0, // 23:59 CET
            Instant.parse("2026-10-25T23:00:00Z") to 8_000.0, // 00:00 on the 26th
        )
        assertEquals(7_000.0, index.totalsOn(LocalDate.of(2026, 10, 25)).distanceMeters, 0.0)
        assertEquals(8_000.0, index.totalsOn(LocalDate.of(2026, 10, 26)).distanceMeters, 0.0)
    }

    @Test
    fun `a day starting in a DST gap begins at the first valid instant`() {
        // America/Santiago skips 00:00–01:00 on 2026-09-06: the day starts at 01:00 local.
        val santiago = ZoneId.of("America/Santiago")
        val start = LocalDate.of(2026, 9, 6).atStartOfDay(santiago)
        assertEquals(1, start.hour)
        val (from, _) = CalendarPeriods.instantRange(LocalDate.of(2026, 9, 6), LocalDate.of(2026, 9, 7), santiago)
        assertEquals(start.toInstant(), from)
    }

    @Test
    fun `changing time zone regroups the same stored rides`() {
        // One ride at 23:30 UTC on June 1.
        val rides = listOf(ride(Instant.parse("2026-06-01T23:30:00Z"), 10_000.0, 30.0))
        val newYork = ZoneId.of("America/New_York")
        val tokyo = ZoneId.of("Asia/Tokyo")
        assertEquals(10_000.0, DailyRideIndex.build(rides, newYork).totalsOn(LocalDate.of(2026, 6, 1)).distanceMeters, 0.0)
        assertEquals(10_000.0, DailyRideIndex.build(rides, tokyo).totalsOn(LocalDate.of(2026, 6, 2)).distanceMeters, 0.0)

        // The same moment is "today" June 1 in New York but June 2 in Tokyo; the current-day bucket follows the zone.
        val now = Instant.parse("2026-06-02T00:00:00Z")
        val nyToday = com.velo.core.model.CalendarContext(now.atZone(newYork), DayOfWeek.MONDAY)
        val tokyoToday = com.velo.core.model.CalendarContext(now.atZone(tokyo), DayOfWeek.MONDAY)
        val ny = ProgressReportBuilder.build(rides, AnalyticsPeriod.DAY, nyToday, 5_000.0, 50_000.0)
        val tk = ProgressReportBuilder.build(rides, AnalyticsPeriod.DAY, tokyoToday, 5_000.0, 50_000.0)
        assertEquals(LocalDate.of(2026, 6, 1), ny.current.start)
        assertEquals(10_000.0, ny.current.totals.distanceMeters, 0.0)
        assertEquals(LocalDate.of(2026, 6, 2), tk.current.start)
        assertEquals(10_000.0, tk.current.totals.distanceMeters, 0.0)
        // Totals never change with the zone; only the grouping does.
        assertEquals(ny.allTime, tk.allTime)
    }

    @Test
    fun `rides recorded while travelling are grouped in the current zone`() {
        // Ride 1 recorded in Berlin at 20:00 local, ride 2 in New York at 20:00 local, same calendar date there.
        val r1 = ride(local("2026-07-01T20:00:00", BERLIN), 1_000.0, 10.0)
        val r2 = ride(local("2026-07-01T20:00:00", ZoneId.of("America/New_York")), 2_000.0, 10.0)
        val inNewYork = DailyRideIndex.build(listOf(r1, r2), ZoneId.of("America/New_York"))
        // Berlin 20:00 is 14:00 in New York: both on July 1 in the current (New York) zone.
        assertEquals(3_000.0, inNewYork.totalsOn(LocalDate.of(2026, 7, 1)).distanceMeters, 0.0)
        val inBerlin = DailyRideIndex.build(listOf(r1, r2), BERLIN)
        // New York 20:00 is 02:00 on July 2 in Berlin.
        assertEquals(1_000.0, inBerlin.totalsOn(LocalDate.of(2026, 7, 1)).distanceMeters, 0.0)
        assertEquals(2_000.0, inBerlin.totalsOn(LocalDate.of(2026, 7, 2)).distanceMeters, 0.0)
    }
}
