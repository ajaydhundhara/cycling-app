package com.velo.domain.usecase

import com.velo.core.model.LocationAvailability
import com.velo.domain.repository.location.LocationProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject

/** Permission + location-switch state for the GPS readiness indicator. */
class ObserveLocationAvailabilityUseCase @Inject constructor(
    private val locationProvider: LocationProvider,
) {
    operator fun invoke(): Flow<LocationAvailability> = locationProvider.availability.distinctUntilChanged()
}

/** Re-checks permission state; call after a permission dialog or when a screen resumes. */
class RefreshLocationAvailabilityUseCase @Inject constructor(
    private val locationProvider: LocationProvider,
) {
    operator fun invoke() = locationProvider.refreshAvailability()
}
