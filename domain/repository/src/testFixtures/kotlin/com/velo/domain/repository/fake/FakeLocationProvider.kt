package com.velo.domain.repository.fake

import com.velo.core.model.LocationAvailability
import com.velo.core.model.LocationPermission
import com.velo.core.model.LocationSample
import com.velo.domain.repository.location.LocationProvider
import com.velo.domain.repository.location.LocationUnavailableException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

/** Scriptable [LocationProvider]: tests push fixes with [emit]. */
class FakeLocationProvider(
    initial: LocationAvailability = LocationAvailability(LocationPermission.PRECISE, locationServicesEnabled = true),
) : LocationProvider {
    val availabilityState = MutableStateFlow(initial)
    override val availability: Flow<LocationAvailability> = availabilityState

    var isStarted = false
        private set
    var startCount = 0
        private set
    var refreshCount = 0
        private set

    private val updates = MutableSharedFlow<LocationSample>(extraBufferCapacity = 64)

    override suspend fun start() {
        if (!availabilityState.value.canTrack) throw LocationUnavailableException("Location not available: ${availabilityState.value}")
        isStarted = true
        startCount++
    }

    override suspend fun stop() {
        isStarted = false
    }

    override fun locationUpdates(): Flow<LocationSample> = updates

    override fun refreshAvailability() {
        refreshCount++
    }

    /** Delivers a fix if started (a stopped provider delivers nothing, like the real one). */
    fun emit(sample: LocationSample): Boolean = isStarted && updates.tryEmit(sample)
}
