package com.velo.feature.home

import com.velo.core.common.testing.MainDispatcherRule
import com.velo.core.model.DayPeriod
import com.velo.core.model.UnitSystem
import com.velo.core.model.UserPreferences
import com.velo.domain.repository.fake.FakeUserPreferencesRepository
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class HomeViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val zone = ZoneId.of("Europe/Berlin")

    private fun clockAt(iso: String) = Clock.fixed(Instant.parse(iso), zone)

    @Test
    fun `state reflects local time, date and preferences`() = runTest {
        val repo = FakeUserPreferencesRepository(UserPreferences(unitSystem = UnitSystem.IMPERIAL, dailyGoalMeters = 30_000.0))
        // 05:30 UTC == 07:30 in Berlin (summer time)
        val vm = HomeViewModel(ObserveUserPreferencesUseCase(repo), clockAt("2026-06-01T05:30:00Z"))

        val state = vm.uiState.filterIsInstance<HomeUiState.Ready>().first()
        assertEquals(DayPeriod.MORNING, state.dayPeriod)
        assertEquals(LocalDate.of(2026, 6, 1), state.date)
        assertEquals(UnitSystem.IMPERIAL, state.unitSystem)
        assertEquals(30_000.0, state.dailyGoalMeters, 0.0)
    }

    @Test
    fun `local date is used near midnight rather than UTC date`() = runTest {
        // 22:30 UTC on May 31 == 00:30 on June 1 in Berlin
        val vm = HomeViewModel(ObserveUserPreferencesUseCase(FakeUserPreferencesRepository()), clockAt("2026-05-31T22:30:00Z"))
        val state = vm.uiState.filterIsInstance<HomeUiState.Ready>().first()
        assertEquals(LocalDate.of(2026, 6, 1), state.date)
        assertEquals(DayPeriod.NIGHT, state.dayPeriod)
    }

    @Test
    fun `goal change propagates to state`() = runTest {
        val repo = FakeUserPreferencesRepository()
        val vm = HomeViewModel(ObserveUserPreferencesUseCase(repo), clockAt("2026-06-01T12:00:00Z"))
        vm.uiState.filterIsInstance<HomeUiState.Ready>().first()
        repo.setDailyGoalMeters(42_000.0)
        val updated = vm.uiState.filterIsInstance<HomeUiState.Ready>().first { it.dailyGoalMeters == 42_000.0 }
        assertEquals(42_000.0, updated.dailyGoalMeters, 0.0)
    }
}
