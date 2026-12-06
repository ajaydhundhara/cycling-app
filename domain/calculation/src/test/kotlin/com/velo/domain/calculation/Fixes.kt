package com.velo.domain.calculation

import com.velo.core.model.LocationSample

/** Test helpers for building GPS fixes. Test-only synthetic data. */
internal object Fixes {
    const val SEC = 1_000_000_000L
    /** Metres per degree of latitude on the Haversine sphere. */
    val METERS_PER_DEG_LAT = Haversine.EARTH_RADIUS_METERS * Math.PI / 180.0

    const val BASE_LAT = 52.52
    const val BASE_LON = 13.405

    fun fix(
        northMeters: Double,
        tSec: Double,
        accuracy: Float? = 5f,
        speed: Float? = null,
        speedAccuracy: Float? = null,
        altitude: Double? = null,
        lat: Double = BASE_LAT + northMeters / METERS_PER_DEG_LAT,
        lon: Double = BASE_LON,
    ) = LocationSample(
        latitude = lat,
        longitude = lon,
        altitudeMeters = altitude,
        horizontalAccuracyMeters = accuracy,
        speedMps = speed,
        speedAccuracyMps = speedAccuracy,
        timeMillis = 1_780_000_000_000L + (tSec * 1000).toLong(),
        elapsedRealtimeNanos = (tSec * SEC).toLong(),
    )

    /** Processes [sample] as if it arrived immediately. */
    fun GpsTrackProcessor.feed(sample: LocationSample) = onFix(sample, sample.elapsedRealtimeNanos)
}
