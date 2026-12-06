package com.velo.domain.usecase

import app.cash.turbine.test
import com.velo.core.model.BicycleSettings
import com.velo.core.model.LocationAvailability
import com.velo.core.model.LocationPermission
import com.velo.domain.repository.fake.FakeBicycleSettingsRepository
import com.velo.domain.repository.fake.FakeLocationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class LocationAndBicycleUseCasesTest {
    @Test
    fun `availability changes are emitted once each`() = runTest {
        val provider = FakeLocationProvider(LocationAvailability(LocationPermission.DENIED, true))
        ObserveLocationAvailabilityUseCase(provider)().test {
            assertEquals(LocationPermission.DENIED, awaitItem().permission)
            provider.availabilityState.value = LocationAvailability(LocationPermission.PRECISE, true)
            assertEquals(true, awaitItem().canTrack)
            provider.availabilityState.value = LocationAvailability(LocationPermission.PRECISE, false)
            assertEquals(false, awaitItem().canTrack)
            expectNoEvents()
        }
    }

    @Test
    fun `refresh delegates to the provider`() {
        val provider = FakeLocationProvider()
        RefreshLocationAvailabilityUseCase(provider)()
        RefreshLocationAvailabilityUseCase(provider)()
        assertEquals(2, provider.refreshCount)
    }

    @Test
    fun `bicycle settings default then reflect updates`() = runTest {
        val repo = FakeBicycleSettingsRepository()
        val useCase = ObserveBicycleSettingsUseCase(repo)
        assertEquals(BicycleSettings.DEFAULT_WHEEL_CIRCUMFERENCE_MM, useCase().first().wheelCircumferenceMm)
        repo.update(BicycleSettings(2_096, "Gravel", Instant.EPOCH))
        assertEquals(2_096, useCase().first().wheelCircumferenceMm)
    }
}
