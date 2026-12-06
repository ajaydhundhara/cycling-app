package com.velo.core.model

import java.time.Instant
import java.util.UUID

/**
 * A validated GPS fix stored for a ride.
 *
 * [segment] starts at 0 and increments after a pause or a GPS signal gap, so exports and
 * maps never draw (or count) a straight line across missing data.
 */
data class RideTrackPoint(
    val id: Long = 0,
    val rideId: UUID,
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double?,
    val accuracyMeters: Float?,
    val speedMps: Double?,
    val recordedAt: Instant,
    val source: MeasurementSource,
    val segment: Int,
)
