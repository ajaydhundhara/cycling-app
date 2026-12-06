package com.velo.core.location

import android.location.Location
import com.velo.core.model.LocationSample

/** Maps a framework fix to the framework-free model. Fields the fix lacks become null, never 0. */
internal fun Location.toSample(): LocationSample = LocationSample(
    latitude = latitude,
    longitude = longitude,
    altitudeMeters = if (hasAltitude()) altitude else null,
    horizontalAccuracyMeters = if (hasAccuracy()) accuracy else null,
    speedMps = if (hasSpeed()) speed else null,
    speedAccuracyMps = if (hasSpeedAccuracy()) speedAccuracyMetersPerSecond else null,
    timeMillis = time,
    elapsedRealtimeNanos = elapsedRealtimeNanos,
)
