package com.velo.core.database.entity

import com.velo.core.model.BicycleSettings
import com.velo.core.model.RideSensorSample
import com.velo.core.model.RideSession
import com.velo.core.model.RideTrackPoint
import com.velo.core.model.SensorDevice
import com.velo.core.model.TrackingRecoveryState

internal fun RideSessionEntity.toModel() = RideSession(
    id, startedAt, endedAt, status, trackingMode, totalDistanceMeters, movingDurationMillis,
    elapsedDurationMillis, averageSpeedMps, maxSpeedMps, elevationGainMeters, gpsPointCount, createdAt,
)

internal fun RideSession.toEntity() = RideSessionEntity(
    id, startedAt, endedAt, status, trackingMode, totalDistanceMeters, movingDurationMillis,
    elapsedDurationMillis, averageSpeedMps, maxSpeedMps, elevationGainMeters, gpsPointCount, createdAt,
)

internal fun RideTrackPointEntity.toModel() = RideTrackPoint(
    id, rideId, latitude, longitude, altitudeMeters, accuracyMeters, speedMps, recordedAt, source, segment,
)

/** New rows always get a database-generated id. */
internal fun RideTrackPoint.toEntity() = RideTrackPointEntity(
    0, rideId, latitude, longitude, altitudeMeters, accuracyMeters, speedMps, recordedAt, source, segment,
)

internal fun TrackingStateEntity.toModel() =
    TrackingRecoveryState(rideId, status, trackingMode, elapsedDurationMillis, movingDurationMillis, lastCheckpointAt)

internal fun TrackingRecoveryState.toEntity() = TrackingStateEntity(
    rideId = rideId,
    status = status,
    trackingMode = trackingMode,
    elapsedDurationMillis = elapsedDurationMillis,
    movingDurationMillis = movingDurationMillis,
    lastCheckpointAt = lastCheckpointAt,
)

internal fun SensorDeviceEntity.toModel() =
    SensorDevice(id, displayName, deviceAddress, sensorType, serviceUuid, isPaired, lastConnectedAt)

internal fun SensorDevice.toEntity() =
    SensorDeviceEntity(id, displayName, deviceAddress, sensorType, serviceUuid, isPaired, lastConnectedAt)

internal fun RideSensorSampleEntity.toModel() =
    RideSensorSample(id, rideId, sensorId, recordedAt, speedMps, cadenceRpm, heartRateBpm)

internal fun RideSensorSample.toEntity() =
    RideSensorSampleEntity(0, rideId, sensorId, recordedAt, speedMps, cadenceRpm, heartRateBpm)

internal fun BicycleSettingsEntity.toModel() = BicycleSettings(wheelCircumferenceMm, bicycleName, updatedAt)

internal fun BicycleSettings.toEntity() =
    BicycleSettingsEntity(wheelCircumferenceMm = wheelCircumferenceMm, bicycleName = bicycleName, updatedAt = updatedAt)
