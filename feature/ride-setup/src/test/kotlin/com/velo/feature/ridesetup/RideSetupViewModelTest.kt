package com.velo.feature.ridesetup

import com.velo.core.common.testing.MainDispatcherRule
import com.velo.core.model.BicycleSettings
import com.velo.core.model.LocationAvailability
import com.velo.core.model.LocationPermission
import com.velo.core.model.TrackingMode
import com.velo.core.permissions.LocationPermissionResult
import com.velo.domain.repository.fake.FakeBicycleSettingsRepository
import com.velo.domain.repository.fake.FakeLocationProvider
import com.velo.domain.repository.fake.FakeUserPreferencesRepository
import com.velo.domain.usecase.ObserveBicycleSettingsUseCase
import com.velo.domain.usecase.ObserveLocationAvailabilityUseCase
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import com.velo.domain.usecase.RefreshLocationAvailabilityUseCase
import com.velo.domain.usecase.UpdateDisplayPreferencesUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class RideSetupViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val prefs = FakeUserPreferencesRepository()
    private val location = FakeLocationProvider(LocationAvailability(LocationPermission.DENIED, locationServicesEnabled = true))
    private val bicycle = FakeBicycleSettingsRepository()

    private val vm by lazy {
        RideSetupViewModel(
            ObserveUserPreferencesUseCase(prefs),
            ObserveLocationAvailabilityUseCase(location),
            ObserveBicycleSettingsUseCase(bicycle),
            RefreshLocationAvailabilityUseCase(location),
            UpdateDisplayPreferencesUseCase(prefs),
        )
    }

    private fun TestScope.state(): RideSetupUiState {
        backgroundScope.launch { vm.uiState.collect {} }
        runCurrent()
        return vm.uiState.value
    }

    @Test
    fun `selecting a mode persists it and ride start stays disabled`() = runTest {
        vm.selectMode(TrackingMode.HYBRID)
        assertEquals(TrackingMode.HYBRID, prefs.state.value.preferredTrackingMode)
        val state = vm.uiState.first { it.selectedMode == TrackingMode.HYBRID }
        assertFalse(state.canStartRide)
    }

    @Test
    fun `readiness follows permission and location switch`() = runTest {
        assertEquals(GpsReadiness.PERMISSION_REQUIRED, state().gpsReadiness)

        location.availabilityState.value = LocationAvailability(LocationPermission.APPROXIMATE, true)
        assertEquals(GpsReadiness.PRECISE_LOCATION_REQUIRED, state().gpsReadiness)

        location.availabilityState.value = LocationAvailability(LocationPermission.PRECISE, false)
        assertEquals(GpsReadiness.LOCATION_OFF, state().gpsReadiness)

        location.availabilityState.value = LocationAvailability(LocationPermission.PRECISE, true)
        val ready = state()
        assertEquals(GpsReadiness.READY, ready.gpsReadiness)
        assertFalse("recording arrives in Milestone 4", ready.canStartRide)
    }

    @Test
    fun `permanent denial is shown as blocked and clears once granted`() = runTest {
        vm.onPermissionResult(LocationPermissionResult.PERMANENTLY_DENIED)
        assertEquals(GpsReadiness.PERMISSION_BLOCKED, state().gpsReadiness)
        assertEquals(1, location.refreshCount)

        location.availabilityState.value = LocationAvailability(LocationPermission.PRECISE, true)
        assertEquals(GpsReadiness.READY, state().gpsReadiness)
    }

    @Test
    fun `resume refreshes availability`() = runTest {
        vm.refreshAvailability()
        assertEquals(1, location.refreshCount)
    }

    @Test
    fun `wheel circumference comes from bicycle settings`() = runTest {
        assertEquals(BicycleSettings.DEFAULT_WHEEL_CIRCUMFERENCE_MM, state().wheelCircumferenceMm)
        bicycle.update(BicycleSettings(2_096, "Gravel", Instant.EPOCH))
        assertEquals(2_096, state().wheelCircumferenceMm)
    }

    @Test
    fun `readiness mapping prefers the permission problem over location off`() {
        assertEquals(
            GpsReadiness.PERMISSION_REQUIRED,
            gpsReadiness(LocationAvailability(LocationPermission.DENIED, false), permissionBlocked = false),
        )
        assertEquals(
            GpsReadiness.PRECISE_LOCATION_REQUIRED,
            gpsReadiness(LocationAvailability(LocationPermission.APPROXIMATE, true), permissionBlocked = true),
        )
    }
}
