package com.velo.core.export

import com.velo.core.model.MeasurementSource
import com.velo.core.model.RideSession
import com.velo.core.model.RideStatus
import com.velo.core.model.RideTrackPoint
import com.velo.core.model.TrackingMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

class CsvWriterTest {
    private val defaultLocale = Locale.getDefault()

    @After fun restoreLocale() = Locale.setDefault(defaultLocale)

    private fun csv(block: CsvWriter.() -> Unit): String = StringBuilder().also { CsvWriter(it).block() }.toString()

    @Test
    fun `fields are quoted only when needed and quotes are doubled`() {
        val text = csv {
            row(listOf("plain", "a,b", "say \"hi\"", "line\nbreak", "cr\rhere", null, ""))
        }
        assertEquals("plain,\"a,b\",\"say \"\"hi\"\"\",\"line\nbreak\",\"cr\rhere\",,\r\n", text)
        assertEquals(listOf(listOf("plain", "a,b", "say \"hi\"", "line\nbreak", "cr\rhere", "", "")), ExportValidation.parseCsv(text))
    }

    @Test
    fun `decimal formatting is locale independent, fixed point and rounds half up`() {
        Locale.setDefault(Locale.GERMANY)
        assertEquals("1234.6", ExportValues.decimal(1234.55, 1))
        assertEquals("0.0000001", ExportValues.decimal(1e-7, 7))
        assertEquals("12345678901.0", ExportValues.decimal(1.2345678901e10, 1))
        assertEquals("0.000", ExportValues.decimal(-0.0001, 3))
        assertEquals(null, ExportValues.decimal(Double.NaN, 1))
        assertEquals(null, ExportValues.decimal(Double.NEGATIVE_INFINITY, 1))
    }

    @Test
    fun `timestamps are UTC with milliseconds and local time carries its offset`() {
        val t = Instant.parse("2026-10-25T00:30:00.123456Z")
        assertEquals("2026-10-25T00:30:00.123Z", ExportValues.utc(t))
        // 02:30 CEST (first occurrence of the repeated hour) — the offset disambiguates it.
        assertEquals("2026-10-25T02:30:00+02:00", ExportValues.local(t, ZoneId.of("Europe/Berlin")))
        assertEquals("2026-10-25T02:30:00+01:00", ExportValues.local(t.plusSeconds(3_600), ZoneId.of("Europe/Berlin")))
    }

    @Test
    fun `ride summary rows match the header and use SI units`() {
        Locale.setDefault(Locale.FRANCE)
        val ride = RideSession(
            id = UUID.fromString("11111111-2222-3333-4444-555555555555"),
            startedAt = Instant.parse("2026-06-01T07:30:00Z"),
            endedAt = Instant.parse("2026-06-01T09:00:00Z"),
            status = RideStatus.COMPLETED,
            trackingMode = TrackingMode.HYBRID,
            totalDistanceMeters = 30_123.456,
            movingDurationMillis = 4_500_500,
            elapsedDurationMillis = 5_400_000,
            averageSpeedMps = 6.69,
            maxSpeedMps = 14.25,
            elevationGainMeters = 210.04,
            gpsPointCount = 4_500,
            createdAt = Instant.parse("2026-06-01T07:30:00Z"),
        )
        val text = csv {
            row(RideSummaryCsv.HEADER)
            row(RideSummaryCsv.row(ride, ZoneId.of("Europe/Berlin")))
        }
        val records = ExportValidation.parseCsv(text)
        val row = RideSummaryCsv.HEADER.zip(records[1]).toMap()
        assertEquals("11111111-2222-3333-4444-555555555555", row["ride_id"])
        assertEquals("COMPLETED", row["status"])
        assertEquals("HYBRID", row["tracking_mode"])
        assertEquals("2026-06-01T07:30:00.000Z", row["start_time_utc"])
        assertEquals("2026-06-01T09:00:00.000Z", row["end_time_utc"])
        assertEquals("2026-06-01T09:30:00+02:00", row["start_time_local"])
        assertEquals("30123.5", row["distance_m"])
        assertEquals("4500.500", row["moving_time_s"])
        assertEquals("5400.000", row["elapsed_time_s"])
        assertEquals("6.693", row["average_speed_mps"]) // recomputed: distance / moving time
        assertEquals("14.250", row["max_speed_mps"])
        assertEquals("210.0", row["elevation_gain_m"])
        assertEquals("4500", row["gps_point_count"])
    }

    @Test
    fun `interrupted ride without end time or moving time leaves those cells empty`() {
        val ride = RideSession.start(UUID.randomUUID(), Instant.parse("2026-06-01T07:30:00Z"), TrackingMode.SENSORS_ONLY)
            .copy(status = RideStatus.INTERRUPTED, totalDistanceMeters = 12.0)
        val row = RideSummaryCsv.HEADER.zip(RideSummaryCsv.row(ride, ZoneId.of("UTC"))).toMap()
        assertEquals("INTERRUPTED", row["status"])
        assertEquals(null, row["end_time_utc"])
        assertEquals(null, row["average_speed_mps"])
        assertEquals("0", row["gps_point_count"])
    }

    @Test
    fun `track point rows keep negative coordinates, segment and empty optional cells`() {
        val p = RideTrackPoint(
            rideId = UUID.fromString("11111111-2222-3333-4444-555555555555"),
            latitude = -33.86881234,
            longitude = -70.1,
            altitudeMeters = null,
            accuracyMeters = 3.25f,
            speedMps = null,
            recordedAt = Instant.parse("2026-06-01T07:30:01Z"),
            source = MeasurementSource.GPS,
            segment = 2,
        )
        val text = csv { row(TrackPointCsv.HEADER); row(TrackPointCsv.row(p)) }
        val row = TrackPointCsv.HEADER.zip(ExportValidation.parseCsv(text)[1]).toMap()
        assertEquals("2", row["segment"])
        assertEquals("-33.8688123", row["latitude"])
        assertEquals("-70.1000000", row["longitude"])
        assertEquals("", row["altitude_m"])
        assertEquals("", row["speed_mps"])
        assertEquals("3.3", row["accuracy_m"]) // 3.25f is exactly representable and rounds half up
        assertEquals("GPS", row["source"])
        assertTrue(text.endsWith("\r\n"))
    }
}
