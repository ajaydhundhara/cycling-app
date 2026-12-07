package com.velo.feature.liveride

import com.velo.core.common.testing.MainDispatcherRule
import com.velo.core.model.FinishResult
import com.velo.core.model.GpsSignal
import com.velo.core.model.LiveRideState
import com.velo.core.model.RideSession
import com.velo.core.model.RideStatus
import com.velo.core.model.TrackingMode
import com.velo.core.model.TrackingRecoveryState
import com.velo.core.model.TrackingStatus
import com.velo.core.model.UnitSystem
import com.velo.domain.repository.fake.FakeRideRepository
import com.velo.domain.repository.fake.FakeRideSessionController
import com.velo.domain.repository.fake.FakeUserPreferencesRepository
import com.velo.domain.usecase.FinishRideUseCase
import com.velo.domain.usecase.ObserveLiveRideUseCase
import com.velo.domain.usecase.ObserveRideUseCase
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import com.velo.domain.usecase.PauseRideUseCase
import com.velo.domain.usecase.ResumeRideUseCase
import com.velo.domain.usecase.UpdateDisplayPreferencesUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class LiveRideViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val controller = FakeRideSessionController()
    private val prefs = FakeUserPreferencesRepository()
    private val rides = FakeRideRepository()

    private val vm by lazy {
        LiveRideViewModel(
            ObserveLiveRideUseCase(controller),
            ObserveUserPreferencesUseCase(prefs),
            ObserveRideUseCase(rides),
            PauseRideUseCase(controller),
            ResumeRideUseCase(controller),
            FinishRideUseCase(controller),
            UpdateDisplayPreferencesUseCase(prefs),
        )
    }

    private fun TestScope.state(): LiveRideUiState {
        backgroundScope.launch { vm.uiState.collect {} }
        runCurrent()
        return vm.uiState.value
    }

    private fun riding(status: TrackingStatus = TrackingStatus.ACTIVE) = LiveRideState(
        status = status, rideId = UUID.randomUUID(), trackingMode = TrackingMode.GPS_ONLY, startedAt = Instant.EPOCH,
        distanceMeters = 1_500.0, gpsSignal = GpsSignal.GOOD,
    )

    @Test
    fun `no ride shows the no-ride state`() = runTest {
        assertEquals(LiveRideUiState.NoRide, state())
    }

    @Test
    fun `active ride is shown with units and keep-awake preference`() = runTest {
        prefs.setUnitSystem(UnitSystem.IMPERIAL)
        prefs.setKeepScreenAwakeDuringRide(false)
        val live = riding()
        controller.state.value = live
        val s = state() as LiveRideUiState.Riding
        assertEquals(live, s.ride)
        assertEquals(UnitSystem.IMPERIAL, s.unitSystem)
        assertFalse(s.keepScreenOn)
    }

    @Test
    fun `high contrast toggle is saved and reflected in the dashboard`() = runTest {
        controller.state.value = riding()
        assertFalse((state() as LiveRideUiState.Riding).highContrast)
        vm.setHighContrast(true); runCurrent()
        assertTrue((state() as LiveRideUiState.Riding).highContrast)
        assertTrue(prefs.userPreferences.first().highContrastRide)
    }

    @Test
    fun `pause and resume go through the controller`() = runTest {
        controller.state.value = riding()
        state()
        vm.pause(); runCurrent()
        assertEquals(TrackingStatus.PAUSED, (state() as LiveRideUiState.Riding).ride.status)
        vm.resume(); runCurrent()
        assertEquals(TrackingStatus.ACTIVE, (state() as LiveRideUiState.Riding).ride.status)
        assertEquals(listOf("pause", "resume"), controller.calls)
    }

    @Test
    fun `resume without location reports the problem and stays paused`() = runTest {
        controller.state.value = riding(TrackingStatus.PAUSED)
        val fake = object : com.velo.domain.repository.tracking.RideSessionController by controller {
            override suspend fun resume() = com.velo.core.model.TransitionResult.LocationUnavailable("off")
        }
        val vm2 = LiveRideViewModel(
            ObserveLiveRideUseCase(fake), ObserveUserPreferencesUseCase(prefs), ObserveRideUseCase(rides),
            PauseRideUseCase(fake), ResumeRideUseCase(fake), FinishRideUseCase(fake), UpdateDisplayPreferencesUseCase(prefs),
        )
        backgroundScope.launch { vm2.uiState.collect {} }
        vm2.resume(); runCurrent()
        val s = vm2.uiState.value as LiveRideUiState.Riding
        assertEquals(LiveRideMessage.LOCATION_UNAVAILABLE, s.message)
        assertEquals(TrackingStatus.PAUSED, s.ride.status)
    }

    @Test
    fun `finishing shows the saved ride summary from the database`() = runTest {
        val live = riding()
        controller.state.value = live
        state()
        val saved = RideSession.start(live.rideId!!, Instant.EPOCH, TrackingMode.GPS_ONLY)
            .copy(status = RideStatus.COMPLETED, totalDistanceMeters = 1_520.0, endedAt = Instant.EPOCH.plusSeconds(400))
        rides.startRide(saved, TrackingRecoveryState(saved.id, RideStatus.ACTIVE, TrackingMode.GPS_ONLY, 0, 0, Instant.EPOCH))
        rides.finishRide(saved, emptyList())

        vm.finish(); runCurrent()
        val s = state() as LiveRideUiState.Finished
        assertEquals(1_520.0, s.ride.totalDistanceMeters, 0.0)

        vm.dismissSummary(); runCurrent()
        assertEquals(LiveRideUiState.NoRide, state())
    }

    @Test
    fun `finish from the notification also shows the summary`() = runTest {
        val live = riding()
        controller.state.value = live
        state()
        val saved = RideSession.start(live.rideId!!, Instant.EPOCH, TrackingMode.GPS_ONLY).copy(status = RideStatus.COMPLETED)
        rides.startRide(saved, TrackingRecoveryState(saved.id, RideStatus.ACTIVE, TrackingMode.GPS_ONLY, 0, 0, Instant.EPOCH))
        rides.finishRide(saved, emptyList())
        controller.state.value = LiveRideState.Idle // finished elsewhere (notification action)
        assertTrue(state() is LiveRideUiState.Finished)
    }

    @Test
    fun `failed finish keeps the dashboard with a save message`() = runTest {
        controller.state.value = riding()
        controller.nextFinishResult = FinishResult.PersistenceFailed("disk full")
        state()
        vm.finish(); runCurrent()
        val s = state() as LiveRideUiState.Riding
        assertEquals(LiveRideMessage.SAVE_FAILED, s.message)
        assertFalse(s.commandInProgress)
    }
}
