package com.velo.feature.ridedetails

import androidx.lifecycle.SavedStateHandle
import com.velo.core.common.testing.MainDispatcherRule
import com.velo.core.model.RideSession
import com.velo.core.model.RideStatus
import com.velo.core.model.TrackingMode
import com.velo.core.model.UnitSystem
import com.velo.core.model.UserPreferences
import com.velo.domain.repository.fake.FakeRideRepository
import com.velo.domain.repository.fake.FakeSensorDeviceRepository
import com.velo.domain.repository.fake.FakeUserPreferencesRepository
import com.velo.domain.usecase.DeleteRideUseCase
import com.velo.domain.usecase.ObserveRideDetailsUseCase
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class RideDetailsViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val repo = FakeRideRepository()
    private val sensors = FakeSensorDeviceRepository()
    private val prefs = FakeUserPreferencesRepository(UserPreferences(unitSystem = UnitSystem.IMPERIAL))

    private fun add(status: RideStatus = RideStatus.COMPLETED): RideSession {
        val id = UUID.randomUUID()
        val ride = RideSession.start(id, Instant.parse("2026-06-09T16:00:00Z"), TrackingMode.GPS_ONLY)
            .copy(status = status, endedAt = Instant.parse("2026-06-09T17:00:00Z"), totalDistanceMeters = 20_000.0, movingDurationMillis = 3_000_000)
        repo.rides.value += id to ride
        return ride
    }

    private fun TestScope.vm(rideId: String?) = RideDetailsViewModel(
        SavedStateHandle(listOfNotNull(rideId?.let { RideDetailsViewModel.ARG_RIDE_ID to it }).toMap()),
        ObserveRideDetailsUseCase(repo, sensors, UnconfinedTestDispatcher(testScheduler)),
        ObserveUserPreferencesUseCase(prefs),
        DeleteRideUseCase(repo),
    ).also { vm -> backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} } }

    @Test
    fun `loads the ride and deletes it after confirmation`() = runTest {
        val ride = add()
        val vm = vm(ride.id.toString())
        val ready = vm.uiState.filterIsInstance<RideDetailsUiState.Ready>().first()
        assertEquals(ride.id, ready.details.ride.id)
        assertEquals(UnitSystem.IMPERIAL, ready.unitSystem)
        assertNull("no GPS points: no route", ready.details.route)

        vm.delete()
        assertTrue(vm.deleted.first { it })
        assertNull(repo.rides.value[ride.id])
        assertEquals(RideDetailsUiState.NotFound, vm.uiState.first { it == RideDetailsUiState.NotFound })
    }

    @Test
    fun `a ride still recording is not deleted and the user is told`() = runTest {
        val ride = add(RideStatus.ACTIVE)
        val vm = vm(ride.id.toString())
        vm.uiState.filterIsInstance<RideDetailsUiState.Ready>().first()
        vm.delete()
        val state = vm.uiState.filterIsInstance<RideDetailsUiState.Ready>().first { it.message != null }
        assertEquals(RideDetailsMessage.STILL_RECORDING, state.message)
        assertFalse(state.deleting)
        assertFalse(vm.deleted.value)
        vm.onMessageShown()
        assertNull(vm.uiState.filterIsInstance<RideDetailsUiState.Ready>().first().message)
    }

    @Test
    fun `a database failure is reported, not swallowed`() = runTest {
        val ride = add()
        val failing = object : com.velo.domain.repository.RideRepository by repo {
            override suspend fun deleteRide(id: UUID) = throw IllegalStateException("disk I/O error")
        }
        val vm = RideDetailsViewModel(
            SavedStateHandle(mapOf(RideDetailsViewModel.ARG_RIDE_ID to ride.id.toString())),
            ObserveRideDetailsUseCase(failing, sensors, UnconfinedTestDispatcher(testScheduler)),
            ObserveUserPreferencesUseCase(prefs),
            DeleteRideUseCase(failing),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        vm.uiState.filterIsInstance<RideDetailsUiState.Ready>().first()
        vm.delete()
        assertEquals(RideDetailsMessage.DELETE_FAILED, vm.uiState.filterIsInstance<RideDetailsUiState.Ready>().first { it.message != null }.message)
        assertFalse(vm.deleted.value)
        assertTrue(repo.rides.value.containsKey(ride.id))
    }

    @Test
    fun `missing or malformed ids show not found`() = runTest {
        assertEquals(RideDetailsUiState.NotFound, vm(UUID.randomUUID().toString()).uiState.first { it != RideDetailsUiState.Loading })
        assertEquals(RideDetailsUiState.NotFound, vm("not-a-uuid").uiState.first { it != RideDetailsUiState.Loading })
        assertEquals(RideDetailsUiState.NotFound, vm(null).uiState.first { it != RideDetailsUiState.Loading })
    }
}
