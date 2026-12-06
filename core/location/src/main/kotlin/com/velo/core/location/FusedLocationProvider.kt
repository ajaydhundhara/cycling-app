package com.velo.core.location

import android.annotation.SuppressLint
import android.content.Context
import android.os.Looper
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.Task
import com.velo.core.model.LocationAvailability
import com.velo.core.model.LocationSample
import com.velo.domain.repository.location.LocationProvider
import com.velo.domain.repository.location.LocationUnavailableException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * [LocationProvider] backed by Google Play Services' Fused Location Provider.
 *
 * High-accuracy updates every second; filtering (accuracy, jumps, duplicates) is done by the
 * platform-independent `GpsTrackProcessor`, so every fix is forwarded unchanged.
 */
@Singleton
class FusedLocationProvider internal constructor(
    private val availabilityChecker: AndroidLocationAvailability,
    clientFactory: () -> FusedLocationProviderClient,
) : LocationProvider {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        availabilityChecker: AndroidLocationAvailability,
    ) : this(availabilityChecker, { LocationServices.getFusedLocationProviderClient(context) })

    private val client by lazy(clientFactory)
    private val mutex = Mutex()
    private var callback: LocationCallback? = null

    // Fixes arrive once per second and the engine consumes them immediately; the buffer only
    // absorbs short stalls. If it ever fills, the oldest fix is dropped rather than blocking
    // the Play Services callback thread.
    private val updates = MutableSharedFlow<LocationSample>(
        extraBufferCapacity = BUFFER_CAPACITY,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    override val availability: Flow<LocationAvailability> = availabilityChecker.availability

    override fun refreshAvailability() = availabilityChecker.refresh()

    override fun locationUpdates(): Flow<LocationSample> = updates.asSharedFlow()

    // Permission is verified just above the request; a revoke in between surfaces as SecurityException.
    @SuppressLint("MissingPermission")
    override suspend fun start() = mutex.withLock {
        if (callback != null) return@withLock
        val availability = availabilityChecker.current
        if (!availability.canTrack) throw LocationUnavailableException("Location unavailable: $availability")

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, INTERVAL_MILLIS)
            .setMinUpdateIntervalMillis(INTERVAL_MILLIS)
            .setWaitForAccurateLocation(false)
            .build()
        val newCallback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.locations.forEach { updates.tryEmit(it.toSample()) }
            }
        }
        try {
            client.requestLocationUpdates(request, newCallback, Looper.getMainLooper()).awaitCompletion()
        } catch (e: SecurityException) {
            throw LocationUnavailableException("Location permission was revoked", e)
        } catch (e: Exception) {
            throw LocationUnavailableException("Could not start location updates", e)
        }
        callback = newCallback
    }

    override suspend fun stop() = mutex.withLock {
        val active = callback ?: return@withLock
        callback = null
        client.removeLocationUpdates(active)
        Unit
    }

    private suspend fun Task<Void>.awaitCompletion() = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { cont.resume(Unit) }
        addOnFailureListener { cont.resumeWithException(it) }
        addOnCanceledListener { cont.cancel() }
    }

    internal companion object {
        const val INTERVAL_MILLIS = 1_000L
        const val BUFFER_CAPACITY = 256
    }
}
