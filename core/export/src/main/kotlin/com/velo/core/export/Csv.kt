package com.velo.core.export

import com.velo.core.model.RideSession
import com.velo.core.model.RideTrackPoint
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * RFC 4180 CSV writer: comma separator, CRLF line endings, fields quoted only when they contain a
 * comma, quote, CR or LF (quotes doubled). The caller supplies a UTF-8 stream without BOM.
 */
class CsvWriter(private val out: Appendable) {
    var rowsWritten: Int = 0
        private set

    /** Writes one record; null fields become empty cells. */
    fun row(fields: List<String?>) {
        fields.forEachIndexed { i, field ->
            if (i > 0) out.append(',')
            out.append(escape(field.orEmpty()))
        }
        out.append("\r\n")
        rowsWritten++
    }

    companion object {
        fun escape(field: String): String =
            if (field.any { it == ',' || it == '"' || it == '\r' || it == '\n' }) {
                "\"" + field.replace("\"", "\"\"") + "\""
            } else {
                field
            }
    }
}

/** Locale-independent value formatting shared by the CSV and GPX writers. */
object ExportValues {
    private val UTC_MILLIS: DateTimeFormatter =
        DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)
    private val LOCAL_OFFSET: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ssxxx")

    /** Fixed-point decimal with `.` and no exponent (BigDecimal has no negative zero); null for NaN or infinity. */
    fun decimal(value: Double, scale: Int): String? =
        if (!value.isFinite()) null else BigDecimal.valueOf(value).setScale(scale, RoundingMode.HALF_UP).toPlainString()

    /** ISO-8601 UTC with milliseconds, e.g. `2026-06-01T07:30:00.000Z`. */
    fun utc(instant: Instant): String = UTC_MILLIS.format(instant.truncatedTo(ChronoUnit.MILLIS))

    /** Local wall time with its UTC offset, e.g. `2026-06-01T09:30:00+02:00`. */
    fun local(instant: Instant, zone: ZoneId): String = LOCAL_OFFSET.format(instant.atZone(zone))
}

/** Ride summary CSV: one row per ride. Column order and units are documented in docs/EXPORT.md. */
object RideSummaryCsv {
    val HEADER = listOf(
        "ride_id", "status", "tracking_mode",
        "start_time_utc", "end_time_utc", "start_time_local",
        "distance_m", "moving_time_s", "elapsed_time_s",
        "average_speed_mps", "max_speed_mps", "elevation_gain_m", "gps_point_count",
    )

    fun row(ride: RideSession, zone: ZoneId): List<String?> = listOf(
        ride.id.toString(),
        ride.status.name,
        ride.trackingMode.name,
        ExportValues.utc(ride.startedAt),
        ride.endedAt?.let(ExportValues::utc),
        ExportValues.local(ride.startedAt, zone),
        ExportValues.decimal(ride.totalDistanceMeters, 1),
        ExportValues.decimal(ride.movingDurationMillis / 1_000.0, 3),
        ExportValues.decimal(ride.elapsedDurationMillis / 1_000.0, 3),
        // Average speed is distance / moving time; without moving time there is no value to report.
        if (ride.movingDurationMillis > 0) ExportValues.decimal(ride.totalDistanceMeters / (ride.movingDurationMillis / 1_000.0), 3) else null,
        ExportValues.decimal(ride.maxSpeedMps, 3),
        ExportValues.decimal(ride.elevationGainMeters, 1),
        ride.gpsPointCount.toString(),
    )
}

/** Track point CSV: one row per stored GPS point, in recording order. */
object TrackPointCsv {
    val HEADER = listOf(
        "ride_id", "segment", "timestamp_utc", "latitude", "longitude",
        "altitude_m", "speed_mps", "accuracy_m", "source",
    )

    fun row(point: RideTrackPoint): List<String?> = listOf(
        point.rideId.toString(),
        point.segment.toString(),
        ExportValues.utc(point.recordedAt),
        ExportValues.decimal(point.latitude, 7),
        ExportValues.decimal(point.longitude, 7),
        point.altitudeMeters?.let { ExportValues.decimal(it, 2) },
        point.speedMps?.let { ExportValues.decimal(it, 3) },
        point.accuracyMeters?.let { ExportValues.decimal(it.toDouble(), 1) },
        point.source.name,
    )
}
