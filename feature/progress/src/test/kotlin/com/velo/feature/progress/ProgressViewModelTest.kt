package com.velo.feature.progress

import kotlinx.coroutines.ExperimentalCoroutinesApi
import androidx.lifecycle.SavedStateHandle
import com.velo.core.common.testing.MainDispatcherRule
import com.velo.core.model.UnitSystem
import com.velo.core.model.UserPreferences
import com.velo.domain.analytics.AnalyticsPeriod
import com.velo.domain.repository.fake.FakeCalendarSource
import com.velo.domain.repository.fake.FakeRideRepository
import com.velo.domain.repository.fake.FakeUserPreferencesRepository
import com.velo.domain.usecase.ObserveProgressUseCase
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProgressViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val rides = FakeRideRepository().apply { this.rides.value = ProgressPreviewData.rides.associateBy { it.id } }
    private val prefs = FakeUserPreferencesRepository(UserPreferences(unitSystem = UnitSystem.IMPERIAL))
    private val calendar = FakeCalendarSource(ProgressPreviewData.calendar)

    private fun vm(saved: SavedStateHandle = SavedStateHandle()) = ProgressViewModel(
        saved,
        ObserveProgressUseCase(rides, prefs, calendar, UnconfinedTestDispatcher()),
        ObserveUserPreferencesUseCase(prefs),
    )

    @Test
    fun `defaults to weekly and switches period`() = runTest {
        val vm = vm()
        val weekly = vm.uiState.filterIsInstance<ProgressUiState.Ready>().first()
        assertEquals(AnalyticsPeriod.WEEK, weekly.period)
        assertEquals(UnitSystem.IMPERIAL, weekly.unitSystem)
        assertEquals(8, weekly.report.buckets.size)
        vm.selectPeriod(AnalyticsPeriod.MONTH)
        val monthly = vm.uiState.filterIsInstance<ProgressUiState.Ready>().first { it.period == AnalyticsPeriod.MONTH }
        assertEquals(12, monthly.report.buckets.size)
    }

    @Test
    fun `selected period survives process recreation`() = runTest {
        val saved = SavedStateHandle()
        vm(saved).selectPeriod(AnalyticsPeriod.DAY)
        val restored = vm(saved).uiState.filterIsInstance<ProgressUiState.Ready>().first()
        assertEquals(AnalyticsPeriod.DAY, restored.period)
    }
}
