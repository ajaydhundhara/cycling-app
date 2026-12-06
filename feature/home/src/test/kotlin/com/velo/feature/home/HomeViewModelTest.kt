package com.velo.feature.home

import com.velo.core.common.testing.MainDispatcherRule
import com.velo.core.model.CalendarContext
import com.velo.core.model.DayPeriod
import com.velo.core.model.RideSession
import com.velo.core.model.RideStatus
import com.velo.core.model.TrackingMode
import com.velo.core.model.UnitSystem
import com.velo.core.model.UserPreferences
import com.velo.domain.repository.fake.FakeCalendarSource
import com.velo.domain.repository.fake.FakeRideRepository
import com.velo.domain.repository.fake.FakeUserPreferencesRepository
import com.velo.domain.usecase.ObserveHomeSummaryUseCase
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val zone = ZoneId.of("Europe/Berlin")
    private val rides = FakeRideRepository()
    private val calendar = FakeCalendarSource(CalendarContext(Instant.parse("2026-06-01T05:30:00Z").atZone(zone), DayOfWeek.MONDAY))

    private fun vm(prefs: FakeUserPreferencesRepository = FakeUserPreferencesRepository()) = HomeViewModel(
        ObserveUserPreferencesUseCase(prefs),
        ObserveHomeSummaryUseCase(rides, prefs, calendar, UnconfinedTestDispatcher()),
    )

    private fun add(start: Instant, meters: Double, movingMillis: Long, status: RideStatus = RideStatus.COMPLETED) {
        val id = UUID.randomUUID()
        rides.rides.value += (id to RideSession.start(id, start, TrackingMode.GPS_ONLY)
            .copy(status = status, totalDistanceMeters = meters, movingDurationMillis = movingMillis, elapsedDurationMillis = movingMillis))
    }

    @Test
    fun `state reflects local time, date and preferences`() = runTest {
        val repo = FakeUserPreferencesRepository(UserPreferences(unitSystem = UnitSystem.IMPERIAL, dailyGoalMeters = 30_000.0))
        // 05:30 UTC == 07:30 in Berlin (summer time)
        val state = vm(repo).uiState.filterIsInstance<HomeUiState.Ready>().first()
        assertEquals(DayPeriod.MORNING, state.dayPeriod)
        assertEquals(LocalDate.of(2026, 6, 1), state.date)
        assertEquals(UnitSystem.IMPERIAL, state.unitSystem)
        assertEquals(30_000.0, state.dailyGoalMeters, 0.0)
        assertNull("no ride yet: empty state, not zeros", state.today)
        assertEquals(0, state.recentRides.size)
    }

    @Test
    fun `local date is used near midnight rather than UTC date`() = runTest {
        calendar.set(Instant.parse("2026-05-31T22:30:00Z").atZone(zone)) // 00:30 on June 1 in Berlin
        val state = vm().uiState.filterIsInstance<HomeUiState.Ready>().first()
        assertEquals(LocalDate.of(2026, 6, 1), state.date)
        assertEquals(DayPeriod.NIGHT, state.dayPeriod)
    }

    @Test
    fun `saved rides fill today, the week and recent rides with a weighted average`() = runTest {
        add(Instant.parse("2026-06-01T04:00:00Z"), 10_000.0, 1_200_000) // 30 km/h
        add(Instant.parse("2026-06-01T05:00:00Z"), 30_000.0, 7_200_000, RideStatus.INTERRUPTED) // 15 km/h
        add(Instant.parse("2026-05-31T21:00:00Z"), 5_000.0, 900_000) // 23:00 Sunday May 31 local: previous week
        val state = vm().uiState.filterIsInstance<HomeUiState.Ready>().first { it.today != null }
        val today = state.today!!
        assertEquals(40_000.0, today.distanceMeters, 0.0)
        assertEquals(2, today.rideCount)
        assertEquals(40_000.0 / 8_400, today.averageSpeedMps!!, 1e-12)
        assertEquals(7, state.weeklyDistance.size)
        assertEquals(DayOfWeek.MONDAY, state.weeklyDistance.first().day)
        assertEquals(40_000.0, state.weeklyDistance.first().distanceMeters, 0.0)
        assertEquals(3, state.recentRides.size)
        assertEquals(2.0, state.dailyGoalProgress.toDouble(), 1e-6) // 40 km of the default 20 km
    }

    @Test
    fun `goal change propagates to state`() = runTest {
        val repo = FakeUserPreferencesRepository()
        val vm = vm(repo)
        vm.uiState.filterIsInstance<HomeUiState.Ready>().first()
        repo.setDailyGoalMeters(42_000.0)
        val updated = vm.uiState.filterIsInstance<HomeUiState.Ready>().first { it.dailyGoalMeters == 42_000.0 }
        assertEquals(42_000.0, updated.dailyGoalMeters, 0.0)
    }
}
