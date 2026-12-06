package com.velo.domain.repository.location

import com.velo.core.model.LocationAvailability
import com.velo.core.model.LocationSample
import kotlinx.coroutines.flow.Flow

/**
 * GPS abstraction used by the tracking engine. The engine never depends on
 * Google Play Services, Android location classes or any map SDK.
 */
interface LocationProvider {
    /**
     * Starts high-accuracy updates (≈1 s interval).
     * @throws LocationUnavailableException if permission is missing or location is disabled.
     */
    suspend fun start()

    /** Stops updates. Safe to call when not started. */
    suspend fun stop()

    /** Hot stream of fixes; emits only between [start] and [stop]. */
    fun locationUpdates(): Flow<LocationSample>

    /** Permission and location-services state. Re-evaluated on [refreshAvailability] and system changes. */
    val availability: Flow<LocationAvailability>

    /** Re-checks permission state (e.g. after the user answered a permission dialog). */
    fun refreshAvailability()
}

class LocationUnavailableException(message: String, cause: Throwable? = null) : Exception(message, cause)
