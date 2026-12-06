package com.velo.feature.ridesetup

import com.velo.core.common.testing.MainDispatcherRule
import com.velo.core.model.TrackingMode
import com.velo.domain.repository.fake.FakeUserPreferencesRepository
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import com.velo.domain.usecase.UpdateDisplayPreferencesUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class RideSetupViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    @Test
    fun `selecting a mode persists it and ride start stays disabled`() = runTest {
        val repo = FakeUserPreferencesRepository()
        val vm = RideSetupViewModel(ObserveUserPreferencesUseCase(repo), UpdateDisplayPreferencesUseCase(repo))
        vm.selectMode(TrackingMode.HYBRID)

        assertEquals(TrackingMode.HYBRID, repo.state.value.preferredTrackingMode)
        val state = vm.uiState.first { it.selectedMode == TrackingMode.HYBRID }
        assertFalse(state.canStartRide)
    }
}
