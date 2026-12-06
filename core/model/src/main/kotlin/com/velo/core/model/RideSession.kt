package com.velo.core.model

import java.time.Instant
import java.util.UUID

/**
 * A ride and its aggregate metrics (SI units).
 *
 * [averageSpeedMps] is always total distance / moving time, never derived from elapsed time.
 */
data class RideSession(
    val id: UUID,
    val startedAt: Instant,
    val endedAt: Instant?,
    val status: RideStatus,
    val trackingMode: TrackingMode,
    val totalDistanceMeters: Double,
    val movingDurationMillis: Long,
    val elapsedDurationMillis: Long,
    val averageSpeedMps: Double,
    val maxSpeedMps: Double,
    val elevationGainMeters: Double,
    val gpsPointCount: Int,
    val createdAt: Instant,
) {
    companion object {
        /** A new, empty ride. */
        fun start(id: UUID, startedAt: Instant, mode: TrackingMode) = RideSession(
            id = id,
            startedAt = startedAt,
            endedAt = null,
            status = RideStatus.ACTIVE,
            trackingMode = mode,
            totalDistanceMeters = 0.0,
            movingDurationMillis = 0,
            elapsedDurationMillis = 0,
            averageSpeedMps = 0.0,
            maxSpeedMps = 0.0,
            elevationGainMeters = 0.0,
            gpsPointCount = 0,
            createdAt = startedAt,
        )
    }
}
