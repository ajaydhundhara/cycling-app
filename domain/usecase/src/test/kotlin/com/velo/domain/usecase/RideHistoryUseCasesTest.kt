package com.velo.domain.usecase

import com.velo.core.model.CalendarContext
import com.velo.core.model.MeasurementSource
import com.velo.core.model.RideSensorSample
import com.velo.core.model.RideSession
import com.velo.core.model.RideStatus
import com.velo.core.model.RideTrackPoint
import com.velo.core.model.TrackingMode
import com.velo.core.model.TrackingRecoveryState
import com.velo.domain.calculation.series.SpeedSource
import com.velo.domain.repository.fake.FakeCalendarSource
import com.velo.domain.repository.fake.FakeRideRepository
import com.velo.domain.repository.fake.FakeSensorDeviceRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class RideHistoryUseCasesTest {
    private val berlin = ZoneId.of("Europe/Berlin")
    private val repo = FakeRideRepository()
    private val sensors = FakeSensorDeviceRepository()
    private val calendar = FakeCalendarSource(CalendarContext(LocalDateTime.parse("2026-06-10T12:00:00").atZone(berlin), DayOfWeek.MONDAY))

    private fun add(
        start: String,
        meters: Double,
        movingMinutes: Long = 30,
        status: RideStatus = RideStatus.COMPLETED,
        mode: TrackingMode = TrackingMode.GPS_ONLY,
    ): RideSession {
        val id = UUID.randomUUID()
        val startedAt = Instant.parse(start)
        val ride = RideSession.start(id, startedAt, mode).copy(
            status = status,
            endedAt = if (status == RideStatus.ACTIVE) null else startedAt.plusSeconds(movingMinutes * 60 + 120),
            totalDistanceMeters = meters,
            movingDurationMillis = movingMinutes * 60_000,
            elapsedDurationMillis = movingMinutes * 60_000 + 120_000,
        )
        repo.rides.value += (id to ride)
        return ride
    }

    private fun TestScope.history() = ObserveRideHistoryUseCase(repo, calendar, UnconfinedTestDispatcher(testScheduler))

    @Test
    fun `last 7 days uses local dates, newest first, and excludes rides still recording`() = runTest {
        add("2026-06-03T21:59:00Z", 1_000.0) // 23:59 June 3 Berlin: 8th day back, outside
        val first = add("2026-06-03T22:01:00Z", 2_000.0) // 00:01 June 4 Berlin: inside
        val interrupted = add("2026-06-09T08:00:00Z", 3_000.0, status = RideStatus.INTERRUPTED)
        add("2026-06-10T08:00:00Z", 4_000.0, status = RideStatus.ACTIVE)

        val h = history()(HistoryFilter.Last7Days).first()
        assertEquals(LocalDate.of(2026, 6, 4)..LocalDate.of(2026, 6, 10), h.dates)
        assertEquals(listOf(interrupted.id, first.id), h.rides.map { it.id })
        assertEquals(5_000.0, h.totals.distanceMeters, 0.0)
        assertTrue(h.hasAnyRides)
    }

    @Test
    fun `30 days, all and custom ranges, with a reversed custom range swapped`() = runTest {
        add("2026-05-11T22:30:00Z", 1_000.0) // May 12 local: 30th day back, inside
        add("2026-05-10T10:00:00Z", 1_000.0) // May 10: outside 30 days
        add("2026-04-01T10:00:00Z", 1_000.0)

        assertEquals(1, history()(HistoryFilter.Last30Days).first().rides.size)
        assertEquals(3, history()(HistoryFilter.All).first().rides.size)
        val custom = history()(HistoryFilter.Custom(LocalDate.of(2026, 5, 10), LocalDate.of(2026, 4, 1))).first()
        assertEquals(LocalDate.of(2026, 4, 1)..LocalDate.of(2026, 5, 10), custom.dates)
        assertEquals(2, custom.rides.size)
    }

    @Test
    fun `sections are local months and totals use the weighted average`() = runTest {
        add("2026-05-31T22:30:00Z", 10_000.0, movingMinutes = 20) // June 1 in Berlin
        add("2026-05-31T20:00:00Z", 30_000.0, movingMinutes = 120) // May 31 in Berlin
        val h = history()(HistoryFilter.All).first()
        assertEquals(listOf(YearMonth.of(2026, 6), YearMonth.of(2026, 5)), h.sections.map { it.month })
        // 40 km in 140 min = 17.1 km/h, not the 22.5 km/h mean of the two ride averages.
        assertEquals(40_000.0 / (140 * 60), h.totals.averageSpeedMps!!, 1e-9)
    }

    @Test
    fun `a time-zone change regroups rides and moves the filter window`() = runTest {
        val ride = add("2026-05-31T22:30:00Z", 10_000.0) // June 1 00:30 Berlin, May 31 18:30 New York
        assertEquals(YearMonth.of(2026, 6), history()(HistoryFilter.All).first().sections.single().month)

        calendar.set(Instant.parse("2026-06-07T03:00:00Z").atZone(ZoneId.of("America/New_York"))) // June 6 23:00 there
        val h = history()(HistoryFilter.Last7Days).first()
        assertEquals(LocalDate.of(2026, 5, 31)..LocalDate.of(2026, 6, 6), h.dates)
        assertEquals(listOf(ride.id), h.rides.map { it.id })
        assertEquals(YearMonth.of(2026, 5), history()(HistoryFilter.All).first().sections.single().month)
    }

    @Test
    fun `empty history tells no rides yet from none in this period`() = runTest {
        assertFalse(history()(HistoryFilter.Last7Days).first().hasAnyRides)
        add("2026-01-01T10:00:00Z", 1_000.0)
        val h = history()(HistoryFilter.Last7Days).first()
        assertTrue(h.hasAnyRides)
        assertTrue(h.rides.isEmpty())
        assertNull(h.totals.averageSpeedMps)
    }

    @Test
    fun `details hold route, charts and counts and follow deletion`() = runTest {
        val ride = add("2026-06-10T08:00:00Z", 1_200.0, movingMinutes = 4, mode = TrackingMode.HYBRID)
        repo.points.value += ride.id to (0L until 240L).map {
            RideTrackPoint(
                rideId = ride.id, latitude = 52.5 + it * 5e-5, longitude = 13.4, altitudeMeters = 40.0, accuracyMeters = 4f,
                speedMps = 5.0, recordedAt = ride.startedAt.plusSeconds(it), source = MeasurementSource.GPS, segment = if (it < 120) 0 else 1,
            )
        }
        sensors.addSamples((0L until 60L).map { RideSensorSample(rideId = ride.id, sensorId = null, recordedAt = ride.startedAt.plusSeconds(it), speedMps = 5.2, cadenceRpm = 88, heartRateBpm = null) })

        val details = ObserveRideDetailsUseCase(repo, sensors, UnconfinedTestDispatcher(testScheduler))
        val found = details(ride.id).first() as RideDetailsResult.Found
        with(found.details) {
            assertEquals(240, trackPointCount)
            assertEquals(2, trackSegmentCount)
            assertEquals(60, sensorSampleCount)
            assertEquals(2, route!!.segments.size)
            assertEquals(SpeedSource.SENSOR_AND_GPS, charts.speedSource)
            assertEquals(88.0, charts.cadence!!.max, 0.0)
            assertEquals(40.0, charts.elevation!!.min, 0.0)
            assertFalse(isRecording)
        }

        assertEquals(DeleteRideResult.DELETED, DeleteRideUseCase(repo)(ride.id))
        assertEquals(RideDetailsResult.NotFound, details(ride.id).first())
        assertTrue(repo.points.value[ride.id].isNullOrEmpty())
    }

    @Test
    fun `sensors only ride has no route and charts end at the last sample when the end is unknown`() = runTest {
        val ride = add("2026-06-10T08:00:00Z", 1_000.0, mode = TrackingMode.SENSORS_ONLY).copy(endedAt = null, status = RideStatus.INTERRUPTED)
        repo.rides.value += ride.id to ride
        sensors.addSamples((0L until 600L).map { RideSensorSample(rideId = ride.id, sensorId = null, recordedAt = ride.startedAt.plusSeconds(it), speedMps = 6.0, cadenceRpm = null, heartRateBpm = null) })
        val found = ObserveRideDetailsUseCase(repo, sensors, UnconfinedTestDispatcher(testScheduler))(ride.id).first() as RideDetailsResult.Found
        assertNull(found.details.route)
        assertEquals(599_000L, found.details.charts.speed!!.durationMillis)
        assertNull(found.details.charts.cadence)
    }

    @Test
    fun `a ride still recording or pending recovery is never deleted`() = runTest {
        val active = add("2026-06-10T08:00:00Z", 1_000.0, status = RideStatus.ACTIVE)
        val paused = add("2026-06-10T07:00:00Z", 1_000.0, status = RideStatus.PAUSED)
        val pending = add("2026-06-10T06:00:00Z", 1_000.0, status = RideStatus.INTERRUPTED)
        repo.recovery = TrackingRecoveryState(
            rideId = pending.id, status = RideStatus.ACTIVE, trackingMode = TrackingMode.GPS_ONLY,
            elapsedDurationMillis = 0, movingDurationMillis = 0, lastCheckpointAt = Instant.parse("2026-06-10T06:30:00Z"),
        )
        val delete = DeleteRideUseCase(repo)
        assertEquals(DeleteRideResult.STILL_RECORDING, delete(active.id))
        assertEquals(DeleteRideResult.STILL_RECORDING, delete(paused.id))
        assertEquals(DeleteRideResult.STILL_RECORDING, delete(pending.id))
        assertEquals(DeleteRideResult.NOT_FOUND, delete(UUID.randomUUID()))
        assertEquals(3, repo.rides.value.size)
    }
}
