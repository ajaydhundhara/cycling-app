package com.velo.domain.usecase

import com.velo.core.export.ExportValidation
import com.velo.core.export.RideSummaryCsv
import com.velo.core.export.TrackPointCsv
import com.velo.core.model.CalendarContext
import com.velo.core.model.MeasurementSource
import com.velo.core.model.RideSession
import com.velo.core.model.RideStatus
import com.velo.core.model.RideTrackPoint
import com.velo.core.model.TrackingMode
import com.velo.domain.repository.fake.FakeCalendarSource
import com.velo.domain.repository.fake.FakeExportDocumentSink
import com.velo.domain.repository.fake.FakeRideRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

class ExportUseCasesTest {
    private val berlin = ZoneId.of("Europe/Berlin")
    private val repo = FakeRideRepository()
    private val calendar = FakeCalendarSource(CalendarContext(LocalDateTime.parse("2026-06-10T12:00:00").atZone(berlin), DayOfWeek.MONDAY))
    private val sink = FakeExportDocumentSink()
    private val clock = Clock.fixed(Instant.parse("2026-06-10T10:00:00Z"), ZoneOffset.UTC)
    private val plan = PlanExportUseCase(repo, calendar)
    private val export = ExportRidesUseCase(repo, sink, clock)

    private fun add(
        start: Instant,
        status: RideStatus = RideStatus.COMPLETED,
        points: Int = 3,
        mode: TrackingMode = TrackingMode.GPS_ONLY,
        segments: Int = 1,
    ): RideSession {
        val id = UUID.randomUUID()
        val ride = RideSession.start(id, start, mode).copy(
            status = status,
            endedAt = start.plusSeconds(600),
            totalDistanceMeters = 1_000.0 * points,
            movingDurationMillis = 300_000,
            elapsedDurationMillis = 600_000,
            averageSpeedMps = 3.33,
            gpsPointCount = points,
        )
        repo.rides.value += (id to ride)
        repo.points.value += (id to (0 until points).map { i ->
            RideTrackPoint(
                id = i.toLong(), rideId = id, latitude = 52.5 + i * 1e-4, longitude = 13.4, altitudeMeters = if (i == 0) null else 40.0,
                accuracyMeters = 5f, speedMps = 4.0, recordedAt = start.plusSeconds(i.toLong()), source = MeasurementSource.GPS,
                segment = i * segments / points.coerceAtLeast(1),
            )
        })
        return ride
    }

    @Test
    fun `date range uses local midnight and is inclusive of its last day`() = runTest {
        val june1Late = add(Instant.parse("2026-06-01T21:59:00Z")) // 23:59 on June 1 in Berlin
        add(Instant.parse("2026-06-01T22:00:00Z")) // 00:00 on June 2
        val may31Late = add(Instant.parse("2026-05-31T21:00:00Z")) // 23:00 on May 31
        val p = plan(ExportScope.DateRange(LocalDate.of(2026, 5, 31), LocalDate.of(2026, 6, 1)), ExportFormat.RIDE_SUMMARY_CSV)
        assertEquals(listOf(may31Late.id, june1Late.id), p.rides.map { it.id })
        assertEquals("velo-rides-20260531-20260601-summary.csv", p.suggestedFileName)
    }

    @Test
    fun `date range across the DST fall-back day includes all 25 hours`() = runTest {
        add(Instant.parse("2026-10-24T22:00:00Z")) // 00:00 CEST Oct 25
        add(Instant.parse("2026-10-25T00:30:00Z")) // 02:30 CEST
        add(Instant.parse("2026-10-25T01:30:00Z")) // 02:30 CET
        add(Instant.parse("2026-10-25T22:59:00Z")) // 23:59 CET
        add(Instant.parse("2026-10-25T23:00:00Z")) // Oct 26
        val p = plan(ExportScope.DateRange(LocalDate.of(2026, 10, 25), LocalDate.of(2026, 10, 25)), ExportFormat.RIDE_SUMMARY_CSV)
        assertEquals(4, p.rides.size)
    }

    @Test
    fun `the range follows the current time zone`() = runTest {
        add(Instant.parse("2026-06-01T23:30:00Z"))
        val day = ExportScope.DateRange(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 1))
        calendar.set(Instant.parse("2026-06-10T12:00:00Z").atZone(ZoneId.of("America/New_York")))
        assertEquals(1, plan(day, ExportFormat.RIDE_SUMMARY_CSV).rides.size)
        calendar.set(Instant.parse("2026-06-10T12:00:00Z").atZone(ZoneId.of("Asia/Tokyo")))
        assertEquals(ExportBlocker.NO_RIDES, plan(day, ExportFormat.RIDE_SUMMARY_CSV).blocker)
    }

    @Test
    fun `invalid ranges, empty scopes and unknown rides are blocked`() = runTest {
        assertEquals(ExportBlocker.INVALID_RANGE, plan(ExportScope.DateRange(LocalDate.of(2026, 6, 2), LocalDate.of(2026, 6, 1)), ExportFormat.GPX).blocker)
        assertEquals(ExportBlocker.NO_RIDES, plan(ExportScope.AllRides, ExportFormat.RIDE_SUMMARY_CSV).blocker)
        assertEquals(ExportBlocker.RIDE_NOT_FOUND, plan(ExportScope.SingleRide(UUID.randomUUID()), ExportFormat.GPX).blocker)
        val active = add(Instant.parse("2026-06-10T09:00:00Z"), status = RideStatus.ACTIVE)
        assertEquals("a ride still being recorded is not exported", ExportBlocker.RIDE_NOT_FOUND, plan(ExportScope.SingleRide(active.id), ExportFormat.GPX).blocker)
        val result = export(plan(ExportScope.AllRides, ExportFormat.RIDE_SUMMARY_CSV), "doc")
        assertEquals(ExportResult.Failed(ExportFailure.NOTHING_TO_EXPORT), result)
        assertTrue(sink.documents.isEmpty())
    }

    @Test
    fun `interrupted rides are exported with their status, active rides are not`() = runTest {
        val done = add(Instant.parse("2026-06-01T08:00:00Z"))
        val interrupted = add(Instant.parse("2026-06-02T08:00:00Z"), status = RideStatus.INTERRUPTED)
        add(Instant.parse("2026-06-03T08:00:00Z"), status = RideStatus.ACTIVE)
        add(Instant.parse("2026-06-03T09:00:00Z"), status = RideStatus.PAUSED)
        val p = plan(ExportScope.AllRides, ExportFormat.RIDE_SUMMARY_CSV)
        val result = export(p, "doc") as ExportResult.Success
        assertEquals(2, result.rides)
        assertEquals(2, result.rows)
        val records = ExportValidation.parseCsv(sink.documents.getValue("doc"))
        assertEquals(RideSummaryCsv.HEADER, records[0])
        assertEquals(listOf(done.id.toString() to "COMPLETED", interrupted.id.toString() to "INTERRUPTED"), records.drop(1).map { it[0] to it[1] })
        assertEquals("2026-06-01T10:00:00+02:00", records[1][5])
    }

    @Test
    fun `single ride GPX is schema-valid and keeps its segments`() = runTest {
        val ride = add(Instant.parse("2026-06-01T07:30:00Z"), points = 6, segments = 2)
        val p = plan(ExportScope.SingleRide(ride.id), ExportFormat.GPX)
        assertEquals("velo-ride-20260601-0930.gpx", p.suggestedFileName)
        val result = export(p, "doc") as ExportResult.Success
        assertEquals(ExportResult.Success(rides = 1, rows = 6, skippedRides = 0), result)
        val xml = sink.documents.getValue("doc")
        ExportValidation.validateGpx(xml)
        val doc = ExportValidation.parseXml(xml)
        val ns = "http://www.topografix.com/GPX/1/1"
        assertEquals(2, doc.getElementsByTagNameNS(ns, "trkseg").length)
        assertEquals("Ride 2026-06-01 09:30", doc.getElementsByTagNameNS(ns, "name").item(1).textContent)
        assertEquals("2026-06-10T10:00:00.000Z", doc.getElementsByTagNameNS(ns, "time").item(0).textContent)
        assertEquals("the first point has no altitude, so no <ele>", 5, doc.getElementsByTagNameNS(ns, "ele").length)
    }

    @Test
    fun `sensor-only rides have no route - GPX is blocked or they are skipped`() = runTest {
        val sensorOnly = add(Instant.parse("2026-06-01T07:30:00Z"), points = 0, mode = TrackingMode.SENSORS_ONLY)
        val single = plan(ExportScope.SingleRide(sensorOnly.id), ExportFormat.GPX)
        assertEquals(ExportBlocker.NO_ROUTE, single.blocker)
        assertEquals(ExportBlocker.NO_ROUTE, plan(ExportScope.SingleRide(sensorOnly.id), ExportFormat.TRACK_POINTS_CSV).blocker)
        assertNull("the summary works without a route", plan(ExportScope.SingleRide(sensorOnly.id), ExportFormat.RIDE_SUMMARY_CSV).blocker)

        add(Instant.parse("2026-06-02T07:30:00Z"), points = 4)
        val all = plan(ExportScope.AllRides, ExportFormat.GPX)
        assertTrue(all.canExport)
        assertEquals(1, all.ridesWithoutRoute)
        val result = export(all, "doc") as ExportResult.Success
        assertEquals(ExportResult.Success(rides = 1, rows = 4, skippedRides = 1), result)
        ExportValidation.validateGpx(sink.documents.getValue("doc"))
    }

    @Test
    fun `track point CSV for several rides is valid RFC 4180 in recording order`() = runTest {
        val a = add(Instant.parse("2026-06-02T07:30:00Z"), points = 2)
        val b = add(Instant.parse("2026-06-01T07:30:00Z"), points = 3, segments = 3)
        val result = export(plan(ExportScope.AllRides, ExportFormat.TRACK_POINTS_CSV), "doc") as ExportResult.Success
        assertEquals(5, result.rows)
        val text = sink.documents.getValue("doc")
        assertFalse(text.startsWith("﻿"))
        val records = ExportValidation.parseCsv(text)
        assertEquals(TrackPointCsv.HEADER, records[0])
        assertEquals("oldest ride first", listOf(b.id, b.id, b.id, a.id, a.id).map { it.toString() }, records.drop(1).map { it[0] })
        assertEquals(listOf("0", "1", "2"), records.drop(1).take(3).map { it[1] })
        assertEquals("", records[1][5]) // no altitude → empty cell, never 0
    }

    @Test
    fun `a write failure is reported and the partial document is removed`() = runTest {
        add(Instant.parse("2026-06-01T07:30:00Z"), points = 50)
        sink.failAfterChars = 200
        val result = export(plan(ExportScope.AllRides, ExportFormat.TRACK_POINTS_CSV), "doc")
        assertEquals(ExportResult.Failed(ExportFailure.WRITE_FAILED), result)
        assertEquals(listOf("doc"), sink.deleted)
        assertFalse(sink.documents.containsKey("doc"))

        sink.failAfterChars = null
        sink.failOpen = "permission revoked"
        assertEquals(ExportResult.Failed(ExportFailure.WRITE_FAILED), export(plan(ExportScope.AllRides, ExportFormat.GPX), "doc2"))
    }

    @Test
    fun `file names`() = runTest {
        add(Instant.parse("2026-06-01T07:30:00Z"))
        assertEquals("velo-rides-all-20260610.gpx", plan(ExportScope.AllRides, ExportFormat.GPX).suggestedFileName)
        assertEquals("velo-rides-all-20260610-trackpoints.csv", plan(ExportScope.AllRides, ExportFormat.TRACK_POINTS_CSV).suggestedFileName)
    }
}
