package com.velo.core.model

import java.time.Instant
import java.util.UUID

/** Lifecycle of the tracking engine (not of a stored ride). */
enum class TrackingStatus { IDLE, ACTIVE, PAUSED }

/** Quality of the GPS signal as seen by the tracking engine. */
enum class GpsSignal {
    /** Not tracking, or GPS not used by the current mode. */
    OFF,

    /** Tracking started; no accepted fix yet. */
    ACQUIRING,
    GOOD,

    /** Fixes are arriving but are being rejected for poor accuracy. */
    WEAK,

    /** No accepted fix for longer than the signal-loss threshold. */
    LOST,
}

/** Snapshot of the ride being recorded, published by the tracking engine (~1 Hz). */
data class LiveRideState(
    val status: TrackingStatus = TrackingStatus.IDLE,
    val rideId: UUID? = null,
    val trackingMode: TrackingMode? = null,
    val startedAt: Instant? = null,
    val distanceMeters: Double = 0.0,
    val currentSpeedMps: Double = 0.0,
    val averageSpeedMps: Double = 0.0,
    val maxSpeedMps: Double = 0.0,
    val movingDurationMillis: Long = 0,
    val elapsedDurationMillis: Long = 0,
    val elevationGainMeters: Double = 0.0,
    val isMoving: Boolean = false,
    val gpsSignal: GpsSignal = GpsSignal.OFF,
    val recoveredFromInterruption: Boolean = false,
    /** Current cadence from a crank sensor; null when no cadence data is available. */
    val cadenceRpm: Int? = null,
    /** Where [currentSpeedMps] and the distance increments currently come from; null when neither is live. */
    val speedSource: MeasurementSource? = null,
    val sensorSignal: SensorSignal = SensorSignal.OFF,
) {
    companion object {
        val Idle = LiveRideState()
    }
}
