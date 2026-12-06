package com.velo.domain.analytics

import com.velo.core.model.CalendarContext
import com.velo.core.model.RideSession
import com.velo.core.model.RideStatus
import com.velo.core.model.TrackingMode
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

internal val BERLIN: ZoneId = ZoneId.of("Europe/Berlin")

/** A finished ride (test data only). [movingMinutes] may be fractional. */
internal fun ride(
    start: Instant,
    distanceMeters: Double,
    movingMinutes: Double,
    status: RideStatus = RideStatus.COMPLETED,
    maxSpeedMps: Double = 0.0,
    elevationGain: Double = 0.0,
    id: UUID = UUID.randomUUID(),
): RideSession {
    val moving = (movingMinutes * 60_000).toLong()
    return RideSession(
        id = id,
        startedAt = start,
        endedAt = start.plusMillis(moving + 60_000),
        status = status,
        trackingMode = TrackingMode.GPS_ONLY,
        totalDistanceMeters = distanceMeters,
        movingDurationMillis = moving,
        elapsedDurationMillis = moving + 60_000,
        averageSpeedMps = if (moving > 0) distanceMeters / (moving / 1000.0) else 0.0,
        maxSpeedMps = maxSpeedMps,
        elevationGainMeters = elevationGain,
        gpsPointCount = 0,
        createdAt = start,
    )
}

internal fun local(iso: String, zone: ZoneId = BERLIN): Instant = LocalDateTime.parse(iso).atZone(zone).toInstant()

internal fun calendarAt(iso: String, zone: ZoneId = BERLIN, firstDay: DayOfWeek = DayOfWeek.MONDAY) =
    CalendarContext(LocalDateTime.parse(iso).atZone(zone), firstDay)
