package com.velo.domain.usecase

import kotlinx.coroutines.ExperimentalCoroutinesApi
import com.velo.core.model.CalendarContext
import com.velo.core.model.RideSession
import com.velo.core.model.RideStatus
import com.velo.core.model.TrackingMode
import com.velo.core.model.UserPreferences
import com.velo.domain.analytics.AnalyticsPeriod
import com.velo.domain.repository.fake.FakeCalendarSource
import com.velo.domain.repository.fake.FakeRideRepository
import com.velo.domain.repository.fake.FakeUserPreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class AnalyticsUseCasesTest {
    private val berlin = ZoneId.of("Europe/Berlin")
    private val repo = FakeRideRepository()
    private val prefs = FakeUserPreferencesRepository(UserPreferences(dailyGoalMeters = 10_000.0, weeklyGoalMeters = 40_000.0))
    private val calendar = FakeCalendarSource(CalendarContext(LocalDateTime.parse("2026-06-10T12:00:00").atZone(berlin), DayOfWeek.MONDAY))

    private fun add(start: Instant, meters: Double, status: RideStatus = RideStatus.COMPLETED): RideSession {
        val id = UUID.randomUUID()
        val ride = RideSession.start(id, start, TrackingMode.GPS_ONLY)
            .copy(status = status, totalDistanceMeters = meters, movingDurationMillis = 1_800_000, elapsedDurationMillis = 2_000_000)
        repo.rides.value += (id to ride)
        return ride
    }

    @Test
    fun `progress updates when a ride is saved and regroups when the time zone changes`() = runTest {
        val progress = ObserveProgressUseCase(repo, prefs, calendar, UnconfinedTestDispatcher(testScheduler))
        assertTrue(!progress(AnalyticsPeriod.DAY).first().hasRides)

        add(Instant.parse("2026-06-09T22:30:00Z"), 12_000.0) // 00:30 on June 10 in Berlin, 18:30 June 9 in New York
        val berlinReport = progress(AnalyticsPeriod.DAY).first { it.hasRides }
        assertEquals(LocalDate.of(2026, 6, 10), berlinReport.current.start)
        assertEquals(12_000.0, berlinReport.current.totals.distanceMeters, 0.0)
        assertTrue(berlinReport.goals.today.isMet)

        calendar.set(Instant.parse("2026-06-10T10:00:00Z").atZone(ZoneId.of("America/New_York"))) // 06:00 June 10 there
        val nyReport = progress(AnalyticsPeriod.DAY).first()
        assertEquals(LocalDate.of(2026, 6, 10), nyReport.current.start)
        assertEquals(0.0, nyReport.current.totals.distanceMeters, 0.0)
        assertEquals(12_000.0, nyReport.previous!!.totals.distanceMeters, 0.0)
    }

    @Test
    fun `goal changes flow into the report`() = runTest {
        val progress = ObserveProgressUseCase(repo, prefs, calendar, UnconfinedTestDispatcher(testScheduler))
        add(Instant.parse("2026-06-10T08:00:00Z"), 30_000.0)
        assertEquals(40_000.0, progress(AnalyticsPeriod.WEEK).first().bucketGoalMeters!!, 0.0)
        prefs.setWeeklyGoalMeters(25_000.0)
        val report = progress(AnalyticsPeriod.WEEK).first { it.bucketGoalMeters == 25_000.0 }
        assertTrue(report.goals.thisWeek.isMet)
    }

    @Test
    fun `home summary has today, the locale week and newest rides`() = runTest {
        val home = ObserveHomeSummaryUseCase(repo, prefs, calendar, UnconfinedTestDispatcher(testScheduler))
        var summary = home().first()
        assertNull("no ride today yet: no invented zeros", summary.today)
        assertEquals(7, summary.week.size)
        assertEquals(LocalDate.of(2026, 6, 8), summary.week.first().date)

        add(Instant.parse("2026-06-08T06:00:00Z"), 5_000.0)
        val interrupted = add(Instant.parse("2026-06-10T06:00:00Z"), 4_000.0, RideStatus.INTERRUPTED)
        add(Instant.parse("2026-06-10T09:00:00Z"), 7_000.0, RideStatus.ACTIVE) // still recording
        summary = home().first { it.today != null }
        assertEquals(4_000.0, summary.today!!.distanceMeters, 0.0)
        assertEquals(listOf(5_000.0, 0.0, 4_000.0, 0.0, 0.0, 0.0, 0.0), summary.week.map { it.totals.distanceMeters })
        assertTrue(summary.week[2].isToday)
        assertEquals(interrupted.id, summary.recentRides.first().id)
        assertEquals(2, summary.recentRides.size)

        calendar.set(LocalDateTime.parse("2026-06-10T12:00:00").atZone(berlin), DayOfWeek.SUNDAY)
        summary = home().first { it.week.first().date == LocalDate.of(2026, 6, 7) }
        assertEquals(DayOfWeek.SUNDAY, summary.week.first().date.dayOfWeek)
    }
}
