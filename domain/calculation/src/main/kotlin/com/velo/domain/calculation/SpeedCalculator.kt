package com.velo.domain.calculation

import com.velo.core.model.LocationSample

object SpeedCalculator {

    /** Speed from distance over monotonic time; 0 for a non-positive interval. */
    fun fromDistance(distanceMeters: Double, intervalNanos: Long): Double =
        if (intervalNanos <= 0) 0.0 else distanceMeters / (intervalNanos / 1e9)

    /**
     * Speed for an accepted fix. Doppler speed reported by the receiver is preferred: it is
     * far less noisy than position differences. It is used when present, finite, non-negative
     * and (if reported) accurate enough; otherwise [derivedSpeedMps] is used.
     * The result is clamped to `[0, maxSpeedMps]`.
     */
    fun speedFor(sample: LocationSample, derivedSpeedMps: Double?, config: GpsFilterConfig): Double {
        val doppler = sample.speedMps?.toDouble()
        val speedAccuracy = sample.speedAccuracyMps
        val speed = if (
            doppler != null && doppler.isFinite() && doppler >= 0 &&
            (speedAccuracy == null || speedAccuracy <= config.maxSpeedAccuracyMps)
        ) {
            doppler
        } else {
            derivedSpeedMps ?: 0.0
        }
        return speed.coerceIn(0.0, config.maxSpeedMps)
    }

    /** Overall average speed: total distance / total moving time. Never uses elapsed time. */
    fun averageSpeed(distanceMeters: Double, movingDurationMillis: Long): Double =
        if (movingDurationMillis <= 0) 0.0 else distanceMeters / (movingDurationMillis / 1000.0)
}
