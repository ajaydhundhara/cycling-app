package com.velo.feature.ridehistory

import androidx.lifecycle.SavedStateHandle
import com.velo.core.common.testing.MainDispatcherRule
import com.velo.domain.repository.fake.FakeCalendarSource
import com.velo.domain.repository.fake.FakeRideRepository
import com.velo.domain.repository.fake.FakeUserPreferencesRepository
import com.velo.domain.usecase.HistoryFilter
import com.velo.domain.usecase.ObserveRideHistoryUseCase
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class RideHistoryViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val rides = FakeRideRepository().apply { this.rides.value = RideHistoryPreviewData.rides.associateBy { it.id } }
    private val calendar = FakeCalendarSource(RideHistoryPreviewData.calendar)

    private fun TestScope.vm(saved: SavedStateHandle = SavedStateHandle()) = RideHistoryViewModel(
        saved,
        ObserveRideHistoryUseCase(rides, calendar, UnconfinedTestDispatcher(testScheduler)),
        ObserveUserPreferencesUseCase(FakeUserPreferencesRepository()),
    )

    private suspend fun RideHistoryViewModel.ready(filter: HistoryFilter) =
        uiState.filterIsInstance<RideHistoryUiState.Ready>().first { it.history.filter == filter }

    @Test
    fun `defaults to the last 7 days and switches filter`() = runTest {
        val vm = vm()
        // Calendar: June 10; rides on June 9, June 6 and May 28.
        assertEquals(2, vm.ready(HistoryFilter.Last7Days).history.rides.size)
        vm.selectFilter(HistoryFilter.Last30Days)
        assertEquals(3, vm.ready(HistoryFilter.Last30Days).history.rides.size)
        vm.selectFilter(HistoryFilter.All)
        assertEquals(3, vm.ready(HistoryFilter.All).history.rides.size)
    }

    @Test
    fun `custom range is normalised and survives process recreation`() = runTest {
        val saved = SavedStateHandle()
        vm(saved).selectFilter(HistoryFilter.Custom(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 5, 1)))
        val expected = HistoryFilter.Custom(LocalDate.of(2026, 5, 1), LocalDate.of(2026, 6, 1))
        val restored = vm(saved).ready(expected)
        assertEquals(listOf(RideHistoryPreviewData.rides.last().id), restored.history.rides.map { it.id })
    }
}
