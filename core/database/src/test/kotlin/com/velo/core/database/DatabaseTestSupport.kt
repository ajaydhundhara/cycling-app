package com.velo.core.database

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.velo.core.model.MeasurementSource
import com.velo.core.model.RideSession
import com.velo.core.model.RideStatus
import com.velo.core.model.RideTrackPoint
import com.velo.core.model.TrackingMode
import com.velo.core.model.TrackingRecoveryState
import java.time.Instant
import java.util.UUID

internal fun inMemoryDatabase(): VeloDatabase =
    Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), VeloDatabase::class.java)
        .allowMainThreadQueries()
        .build()

internal val T0: Instant = Instant.parse("2026-06-01T06:00:00Z")

internal fun ride(
    id: UUID = UUID.randomUUID(),
    startedAt: Instant = T0,
    status: RideStatus = RideStatus.COMPLETED,
    distance: Double = 1_000.0,
) = RideSession.start(id, startedAt, TrackingMode.GPS_ONLY).copy(
    status = status,
    endedAt = if (status == RideStatus.COMPLETED) startedAt.plusSeconds(600) else null,
    totalDistanceMeters = distance,
    movingDurationMillis = 500_000,
    elapsedDurationMillis = 600_000,
    averageSpeedMps = distance / 500.0,
    maxSpeedMps = 9.5,
    elevationGainMeters = 12.0,
)

internal fun point(rideId: UUID, second: Long, segment: Int = 0, altitude: Double? = 34.0) = RideTrackPoint(
    rideId = rideId,
    latitude = 52.52 + second * 1e-5,
    longitude = 13.405,
    altitudeMeters = altitude,
    accuracyMeters = 4.5f,
    speedMps = 5.0,
    recordedAt = T0.plusSeconds(second),
    source = MeasurementSource.GPS,
    segment = segment,
)

internal fun recovery(rideId: UUID, status: RideStatus = RideStatus.ACTIVE) =
    TrackingRecoveryState(rideId, status, TrackingMode.GPS_ONLY, 60_000, 50_000, T0.plusSeconds(60))
