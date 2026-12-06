package com.velo.feature.ridesetup

import com.velo.core.common.testing.MainDispatcherRule
import com.velo.core.model.BicycleSettings
import com.velo.core.model.LocationAvailability
import com.velo.core.model.LocationPermission
import com.velo.core.model.StartResult
import com.velo.core.model.TrackingMode
import com.velo.core.model.TrackingStatus
import com.velo.core.permissions.LocationPermissionResult
import com.velo.domain.repository.fake.FakeBicycleSettingsRepository
import com.velo.domain.repository.fake.FakeLocationProvider
import com.velo.domain.repository.fake.FakeRideSessionController
import com.velo.domain.repository.fake.FakeUserPreferencesRepository
import com.velo.domain.usecase.ObserveBicycleSettingsUseCase
import com.velo.domain.usecase.ObserveLiveRideUseCase
import com.velo.domain.usecase.ObserveLocationAvailabilityUseCase
import com.velo.domain.usecase.StartRideUseCase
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
import org.junit.Assert.assertTrue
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
    private val controller = FakeRideSessionController()

    private val vm by lazy {
        RideSetupViewModel(
            ObserveUserPreferencesUseCase(prefs),
            ObserveLocationAvailabilityUseCase(location),
            ObserveBicycleSettingsUseCase(bicycle),
            ObserveLiveRideUseCase(controller),
            RefreshLocationAvailabilityUseCase(location),
            UpdateDisplayPreferencesUseCase(prefs),
            StartRideUseCase(controller),
        )
    }

    private fun ready() {
        location.availabilityState.value = LocationAvailability(LocationPermission.PRECISE, true)
    }

    private fun TestScope.state(): RideSetupUiState {
        backgroundScope.launch { vm.uiState.collect {} }
        runCurrent()
        return vm.uiState.value
    }

    @Test
    fun `selecting a sensor mode persists it and blocks start until M7`() = runTest {
        ready()
        vm.selectMode(TrackingMode.HYBRID)
        assertEquals(TrackingMode.HYBRID, prefs.state.value.preferredTrackingMode)
        val state = vm.uiState.first { it.selectedMode == TrackingMode.HYBRID }
        assertEquals(StartBlocker.MODE_NOT_AVAILABLE, state.startBlocker)
        assertFalse(state.canStartRide)
    }

    @Test
    fun `start is enabled only when gps is ready`() = runTest {
        assertEquals(StartBlocker.GPS_NOT_READY, state().startBlocker)
        ready()
        assertTrue(state().canStartRide)
    }

    @Test
    fun `starting a ride opens the live dashboard once`() = runTest {
        ready()
        state()
        vm.startRide(); runCurrent()
        assertEquals(listOf("start:GPS_ONLY"), controller.calls)
        val started = state()
        assertTrue(started.openLiveRide)
        assertEquals("no ride-in-progress flash while opening", null, started.startBlocker)
        vm.onLiveRideOpened()
        val after = state()
        assertFalse(after.openLiveRide)
        assertEquals(StartBlocker.RIDE_IN_PROGRESS, after.startBlocker)
    }

    @Test
    fun `permission denied at start reports it and starts nothing`() = runTest {
        ready()
        state()
        controller.nextStartResult = StartResult.LocationUnavailable("denied")
        vm.startRide(); runCurrent()
        val s = state()
        assertEquals(StartError.LOCATION_UNAVAILABLE, s.startError)
        assertFalse(s.openLiveRide)
        assertEquals(TrackingStatus.IDLE, controller.state.value.status)
        assertEquals("availability re-checked", 1, location.refreshCount)
    }

    @Test
    fun `start is refused while location permission is missing`() = runTest {
        state()
        vm.startRide(); runCurrent()
        assertTrue(controller.calls.isEmpty())
    }

    @Test
    fun `a ride in progress offers to open it instead of starting`() = runTest {
        ready()
        controller.start(TrackingMode.GPS_ONLY)
        assertEquals(StartBlocker.RIDE_IN_PROGRESS, state().startBlocker)
        vm.startRide(); runCurrent()
        assertEquals(1, controller.calls.size)
    }

    @Test
    fun `a failing start is reported`() = runTest {
        ready()
        val failing = object : com.velo.domain.repository.tracking.RideSessionController by controller {
            override suspend fun start(mode: TrackingMode): StartResult = throw IllegalStateException("disk full")
        }
        val vm2 = RideSetupViewModel(
            ObserveUserPreferencesUseCase(prefs), ObserveLocationAvailabilityUseCase(location),
            ObserveBicycleSettingsUseCase(bicycle), ObserveLiveRideUseCase(failing),
            RefreshLocationAvailabilityUseCase(location), UpdateDisplayPreferencesUseCase(prefs), StartRideUseCase(failing),
        )
        backgroundScope.launch { vm2.uiState.collect {} }
        runCurrent()
        vm2.startRide(); runCurrent()
        assertEquals(StartError.FAILED, vm2.uiState.value.startError)
        assertFalse(vm2.uiState.value.isStarting)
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
        assertTrue(ready.canStartRide)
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
