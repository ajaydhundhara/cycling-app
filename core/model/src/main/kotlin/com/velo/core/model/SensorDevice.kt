package com.velo.core.model

import java.time.Instant
import java.util.UUID

data class SensorDevice(
    val id: UUID,
    val displayName: String,
    val deviceAddress: String,
    val sensorType: SensorType,
    val serviceUuid: String,
    val isPaired: Boolean,
    val lastConnectedAt: Instant?,
)

data class RideSensorSample(
    val id: Long = 0,
    val rideId: UUID,
    val sensorId: UUID?,
    val recordedAt: Instant,
    val speedMps: Double?,
    val cadenceRpm: Int?,
    val heartRateBpm: Int?,
)
