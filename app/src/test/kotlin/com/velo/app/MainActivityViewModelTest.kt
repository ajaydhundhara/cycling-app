package com.velo.app

import com.velo.core.common.testing.MainDispatcherRule
import com.velo.core.model.RecoveryResult
import com.velo.core.model.ThemePreference
import com.velo.core.model.UnitSystem
import com.velo.domain.repository.fake.FakeRideSessionController
import com.velo.domain.repository.fake.FakeUserPreferencesRepository
import com.velo.domain.usecase.ObserveLiveRideUseCase
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import com.velo.domain.usecase.RecoverActiveRideUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class MainActivityViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val prefs = FakeUserPreferencesRepository()
    private val controller = FakeRideSessionController()

    private fun vm() = MainActivityViewModel(
        ObserveUserPreferencesUseCase(prefs),
        ObserveLiveRideUseCase(controller),
        RecoverActiveRideUseCase(controller),
    )

    @Test
    fun `theme and units are exposed once loaded`() = runTest {
        val vm = vm()
        assertEquals(MainActivityUiState.Ready(ThemePreference.SYSTEM), vm.uiState.first { it is MainActivityUiState.Ready })
        prefs.setTheme(ThemePreference.DARK)
        prefs.setUnitSystem(UnitSystem.IMPERIAL)
        val expected = MainActivityUiState.Ready(ThemePreference.DARK, UnitSystem.IMPERIAL)
        assertEquals(expected, vm.uiState.first { it == expected })
    }

    @Test
    fun `launch runs recovery and opens the dashboard for a recovered ride`() = runTest {
        controller.nextRecoveryResult = RecoveryResult.Recovered(UUID.randomUUID())
        val vm = vm()
        runCurrent()
        assertEquals(listOf("recover"), controller.calls)
        assertTrue(vm.openLiveRide.value)
        vm.onLiveRideOpened()
        assertFalse(vm.openLiveRide.value)
    }

    @Test
    fun `launch with nothing to recover stays on home`() = runTest {
        val vm = vm()
        runCurrent()
        assertEquals(listOf("recover"), controller.calls)
        assertFalse(vm.openLiveRide.value)
    }

    @Test
    fun `notification tap requests the dashboard`() = runTest {
        val vm = vm()
        runCurrent()
        vm.requestOpenLiveRide()
        assertTrue(vm.openLiveRide.value)
    }
}
