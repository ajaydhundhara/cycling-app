package com.velo.core.model

/**
 * A raw location fix, framework independent.
 *
 * @property timeMillis wall-clock UTC time of the fix (for storage/export only).
 * @property elapsedRealtimeNanos monotonic timestamp of the fix (device boot clock);
 *   used for every duration and speed calculation.
 */
data class LocationSample(
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double?,
    val horizontalAccuracyMeters: Float?,
    val speedMps: Float?,
    val speedAccuracyMps: Float?,
    val timeMillis: Long,
    val elapsedRealtimeNanos: Long,
)

enum class LocationPermission {
    /** Fine (precise) location granted. */
    PRECISE,

    /** Only coarse location granted: not sufficient for ride tracking. */
    APPROXIMATE,
    DENIED,
}

/** Whether GPS tracking can run right now. */
data class LocationAvailability(
    val permission: LocationPermission,
    val locationServicesEnabled: Boolean,
) {
    val canTrack: Boolean get() = permission == LocationPermission.PRECISE && locationServicesEnabled
}
