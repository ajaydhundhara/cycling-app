package com.velo.core.tracking

import com.velo.core.model.FinishResult
import com.velo.core.model.RecoveryResult
import com.velo.core.model.StartResult
import com.velo.core.model.TransitionResult
import com.velo.core.model.GpsSignal
import com.velo.core.model.LocationAvailability
import com.velo.core.model.LocationPermission
import com.velo.core.model.LocationSample
import com.velo.core.model.RideStatus
import com.velo.core.model.TrackingMode
import com.velo.core.model.TrackingStatus
import com.velo.domain.calculation.Haversine
import com.velo.domain.repository.MonotonicClock
import com.velo.domain.repository.fake.FakeBicycleSettingsRepository
import com.velo.domain.repository.fake.FakeBluetoothAvailabilityProvider
import com.velo.domain.repository.fake.FakeLocationProvider
import com.velo.domain.repository.fake.FakeRideRepository
import com.velo.domain.repository.fake.FakeSensorConnectionManager
import com.velo.domain.repository.fake.FakeSensorDeviceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class RideTrackingEngineTest {

    private val location = FakeLocationProvider()
    private val repo = FakeRideRepository()
    private val wallStart = Instant.parse("2026-06-01T06:00:00Z")
    private val metersPerDegLat = Haversine.EARTH_RADIUS_METERS * Math.PI / 180.0

    /** Wall clock = wallStart + virtual time + [wallOffsetMillis] (simulates time passing while dead). */
    private var wallOffsetMillis = 0L

    private fun TestScope.wallClock() = object : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId?) = this
        override fun instant(): Instant = wallStart.plusMillis(testScheduler.currentTime + wallOffsetMillis)
    }

    private fun TestScope.engine(
        scope: CoroutineScope = backgroundScope,
        config: TrackingEngineConfig = TrackingEngineConfig(),
    ) = RideTrackingEngine(
        locationProvider = location,
        rideRepository = repo,
        monotonicClock = MonotonicClock { testScheduler.currentTime * 1_000_000 },
        clock = wallClock(),
        scope = scope,
        config = config,
        sensorConnections = FakeSensorConnectionManager(),
        sensorDevices = FakeSensorDeviceRepository(),
        bicycleSettings = FakeBicycleSettingsRepository(),
        bluetooth = FakeBluetoothAvailabilityProvider(),
    )

    private fun TestScope.fixAt(northMeters: Double, speed: Float? = null, accuracy: Float? = 5f, altitude: Double? = null) =
        LocationSample(
            latitude = 52.52 + northMeters / metersPerDegLat,
            longitude = 13.405,
            altitudeMeters = altitude,
            horizontalAccuracyMeters = accuracy,
            speedMps = speed,
            speedAccuracyMps = null,
            timeMillis = wallStart.toEpochMilli() + testScheduler.currentTime,
            elapsedRealtimeNanos = testScheduler.currentTime * 1_000_000,
        )

    private fun TestScope.emitNow(sample: LocationSample) {
        location.emit(sample)
        runCurrent()
    }

    /** One fix per second for [seconds] seconds at [speed] m/s, starting [fromMeters] north. Returns end position. */
    private fun TestScope.rideNorth(speed: Double, seconds: Int, fromMeters: Double = 0.0, emitFirst: Boolean = true): Double {
        if (emitFirst) emitNow(fixAt(fromMeters, speed.toFloat()))
        var pos = fromMeters
        repeat(seconds) {
            advanceTimeBy(1_000)
            pos += speed
            emitNow(fixAt(pos, speed.toFloat()))
        }
        return pos
    }

    @Test
    fun `start creates an active ride with a recovery pointer`() = runTest {
        val engine = engine()
        val result = engine.start(TrackingMode.GPS_ONLY)
        val id = (result as StartResult.Started).rideId

        assertTrue(location.isStarted)
        assertEquals(RideStatus.ACTIVE, repo.rides.value[id]?.status)
        assertEquals(id, repo.recovery?.rideId)
        val state = engine.state.value
        assertEquals(TrackingStatus.ACTIVE, state.status)
        assertEquals(id, state.rideId)
        assertEquals(GpsSignal.ACQUIRING, state.gpsSignal)
        assertEquals(wallStart, state.startedAt)
    }

    @Test
    fun `live metrics follow a steady ride`() = runTest {
        val engine = engine()
        engine.start(TrackingMode.GPS_ONLY)
        rideNorth(speed = 5.0, seconds = 60)

        val s = engine.state.value
        assertEquals(300.0, s.distanceMeters, 1e-3)
        assertEquals(60_000L, s.movingDurationMillis)
        assertEquals(60_000L, s.elapsedDurationMillis)
        assertEquals(5.0, s.averageSpeedMps, 1e-3)
        assertEquals(5.0, s.currentSpeedMps, 1e-3)
        assertEquals(5.0, s.maxSpeedMps, 1e-3)
        assertTrue(s.isMoving)
        assertEquals(GpsSignal.GOOD, s.gpsSignal)
    }

    @Test
    fun `finish persists a completed ride with all points and clears recovery`() = runTest {
        val engine = engine()
        val id = (engine.start(TrackingMode.GPS_ONLY) as StartResult.Started).rideId
        rideNorth(speed = 5.0, seconds = 60)

        assertEquals(FinishResult.Finished(id), engine.finish())

        val ride = repo.rides.value.getValue(id)
        assertEquals(RideStatus.COMPLETED, ride.status)
        assertEquals(wallStart.plusSeconds(60), ride.endedAt)
        assertEquals(300.0, ride.totalDistanceMeters, 1e-3)
        assertEquals(60_000L, ride.movingDurationMillis)
        assertEquals(60_000L, ride.elapsedDurationMillis)
        assertEquals(5.0, ride.averageSpeedMps, 1e-3)
        assertEquals(61, ride.gpsPointCount)
        val points = repo.points.value.getValue(id)
        assertEquals(61, points.size)
        assertEquals(points.sortedBy { it.recordedAt }, points)
        assertTrue(points.all { it.segment == 0 })
        assertNull(repo.recovery)
        assertFalse(location.isStarted)
        assertEquals(TrackingStatus.IDLE, engine.state.value.status)
    }

    @Test
    fun `points are written in batches not one by one`() = runTest {
        val engine = engine(config = TrackingEngineConfig(flushPointCount = 20, flushIntervalMillis = 10_000))
        val id = (engine.start(TrackingMode.GPS_ONLY) as StartResult.Started).rideId
        rideNorth(speed = 5.0, seconds = 9) // 10 fixes in 9 s: below both thresholds
        assertEquals(0, repo.checkpointCount)
        assertTrue(repo.points.value[id].isNullOrEmpty())

        advanceTimeBy(1_000); runCurrent() // t = 10 s: the ticker's time threshold flushes the 10 buffered fixes
        assertEquals(10, repo.points.value.getValue(id).size)
        emitNow(fixAt(50.0, 5f))
        val writesAfter60s = run { rideNorth(5.0, 50, fromMeters = 50.0, emitFirst = false); repo.checkpointCount }
        assertTrue("expected ≤ 7 batch writes for 61 fixes, was $writesAfter60s", writesAfter60s in 2..7)
    }

    @Test
    fun `count threshold triggers a write before the time threshold`() = runTest {
        val engine = engine(config = TrackingEngineConfig(flushPointCount = 5, flushIntervalMillis = 60_000))
        val id = (engine.start(TrackingMode.GPS_ONLY) as StartResult.Started).rideId
        rideNorth(speed = 5.0, seconds = 4) // 5 fixes
        assertEquals(5, repo.points.value.getValue(id).size)
    }

    @Test
    fun `pause stops moving time and distance, elapsed keeps running, resume starts a new segment`() = runTest {
        val engine = engine()
        val id = (engine.start(TrackingMode.GPS_ONLY) as StartResult.Started).rideId
        rideNorth(speed = 5.0, seconds = 10) // 50 m

        assertEquals(TransitionResult.Success, engine.pause())
        assertFalse(location.isStarted)
        assertEquals(RideStatus.PAUSED, repo.rides.value.getValue(id).status)
        assertEquals(TrackingStatus.PAUSED, engine.state.value.status)
        assertEquals(GpsSignal.OFF, engine.state.value.gpsSignal)

        advanceTimeBy(30_000); runCurrent()
        assertFalse("paused provider delivers nothing", location.emit(fixAt(500.0, 5f)))
        assertEquals(40_000L, engine.state.value.elapsedDurationMillis)
        assertEquals(10_000L, engine.state.value.movingDurationMillis)

        assertEquals(TransitionResult.Success, engine.resume())
        rideNorth(speed = 5.0, seconds = 10, fromMeters = 1_000.0) // far away: must not be bridged
        engine.finish()

        val ride = repo.rides.value.getValue(id)
        assertEquals(100.0, ride.totalDistanceMeters, 1e-3)
        assertEquals(20_000L, ride.movingDurationMillis)
        assertEquals(50_000L, ride.elapsedDurationMillis)
        assertEquals(5.0, ride.averageSpeedMps, 1e-3)
        assertEquals(setOf(0, 1), repo.points.value.getValue(id).map { it.segment }.toSet())
    }

    @Test
    fun `invalid transitions are rejected and change nothing`() = runTest {
        val engine = engine()
        assertEquals(TransitionResult.InvalidState(TrackingStatus.IDLE), engine.pause())
        assertEquals(TransitionResult.InvalidState(TrackingStatus.IDLE), engine.resume())
        assertEquals(FinishResult.InvalidState(TrackingStatus.IDLE), engine.finish())

        engine.start(TrackingMode.GPS_ONLY)
        assertEquals(StartResult.InvalidState(TrackingStatus.ACTIVE), engine.start(TrackingMode.GPS_ONLY))
        assertEquals(TransitionResult.InvalidState(TrackingStatus.ACTIVE), engine.resume())
        engine.pause()
        assertEquals(TransitionResult.InvalidState(TrackingStatus.PAUSED), engine.pause())
        assertEquals(RecoveryResult.InvalidState(TrackingStatus.PAUSED), engine.recover())
        assertEquals(1, repo.rides.value.size)
    }

    @Test
    fun `sensor modes without a saved sensor create nothing`() = runTest {
        val engine = engine()
        assertEquals(StartResult.NoSensor, engine.start(TrackingMode.SENSORS_ONLY))
        assertEquals(StartResult.NoSensor, engine.start(TrackingMode.HYBRID))
        assertTrue(repo.rides.value.isEmpty())
        assertFalse(location.isStarted)
    }

    @Test
    fun `start without location permission creates nothing`() = runTest {
        location.availabilityState.value = LocationAvailability(LocationPermission.DENIED, locationServicesEnabled = true)
        val result = engine().start(TrackingMode.GPS_ONLY)
        assertTrue(result is StartResult.LocationUnavailable)
        assertTrue(repo.rides.value.isEmpty())
        assertNull(repo.recovery)
    }

    @Test
    fun `resume reports location problems and stays paused`() = runTest {
        val engine = engine()
        engine.start(TrackingMode.GPS_ONLY)
        engine.pause()
        location.availabilityState.value = LocationAvailability(LocationPermission.PRECISE, locationServicesEnabled = false)
        assertTrue(engine.resume() is TransitionResult.LocationUnavailable)
        assertEquals(TrackingStatus.PAUSED, engine.state.value.status)
    }

    @Test
    fun `inaccurate, duplicate and jump fixes are not counted or stored`() = runTest {
        val engine = engine()
        val id = (engine.start(TrackingMode.GPS_ONLY) as StartResult.Started).rideId
        rideNorth(speed = 5.0, seconds = 5) // 25 m, 6 points
        emitNow(fixAt(25.0, 5f)) // duplicate (same time)
        advanceTimeBy(1_000); emitNow(fixAt(30.0, 5f, accuracy = 80f)) // inaccurate
        advanceTimeBy(1_000); emitNow(fixAt(2_000.0, 5f)) // jump
        advanceTimeBy(1_000); emitNow(fixAt(40.0, 5f)) // valid: 15 m in 3 s
        engine.finish()

        assertEquals(40.0, repo.rides.value.getValue(id).totalDistanceMeters, 1e-3)
        assertEquals(7, repo.points.value.getValue(id).size)
    }

    @Test
    fun `signal loss is reported and the gap is not bridged`() = runTest {
        val engine = engine()
        val id = (engine.start(TrackingMode.GPS_ONLY) as StartResult.Started).rideId
        rideNorth(speed = 5.0, seconds = 10) // 50 m
        advanceTimeBy(20_000); runCurrent() // tunnel
        assertEquals(GpsSignal.LOST, engine.state.value.gpsSignal)

        emitNow(fixAt(200.0, 5f))
        assertEquals(GpsSignal.GOOD, engine.state.value.gpsSignal)
        rideNorth(speed = 5.0, seconds = 4, fromMeters = 200.0, emitFirst = false)
        engine.finish()
        assertEquals(70.0, repo.rides.value.getValue(id).totalDistanceMeters, 1e-3)
        assertEquals(1, repo.points.value.getValue(id).maxOf { it.segment })
    }

    @Test
    fun `failed batch write keeps points and retries`() = runTest {
        val engine = engine(config = TrackingEngineConfig(flushPointCount = 5, flushIntervalMillis = 60_000))
        val id = (engine.start(TrackingMode.GPS_ONLY) as StartResult.Started).rideId
        repo.failNextWrite = IllegalStateException("disk full")
        rideNorth(speed = 5.0, seconds = 4) // 5th fix triggers a write that fails
        assertEquals(1, engine.persistenceFailures.value)
        assertTrue(repo.points.value[id].isNullOrEmpty())
        assertEquals(TrackingStatus.ACTIVE, engine.state.value.status)

        // The next tick (t = 5 s) retries and stores the 5 retained points; the 6th fix stays buffered.
        rideNorth(speed = 5.0, seconds = 1, fromMeters = 20.0, emitFirst = false)
        assertEquals(5, repo.points.value.getValue(id).size)
        engine.finish()
        assertEquals(6, repo.points.value.getValue(id).size)
    }

    @Test
    fun `failed finish keeps the ride paused with its data and can be retried`() = runTest {
        val engine = engine(config = TrackingEngineConfig(flushPointCount = 100, flushIntervalMillis = 60_000))
        val id = (engine.start(TrackingMode.GPS_ONLY) as StartResult.Started).rideId
        rideNorth(speed = 5.0, seconds = 4)
        repo.failNextWrite = IllegalStateException("disk full")

        assertEquals(FinishResult.PersistenceFailed("disk full"), engine.finish())
        assertEquals(TrackingStatus.PAUSED, engine.state.value.status)
        assertEquals(1, engine.persistenceFailures.value)
        assertFalse("location must stay stopped while paused", location.isStarted)
        assertEquals("recovery pointer still set", id, repo.recovery?.rideId)
        assertEquals(5, repo.points.value.getValue(id).size)

        assertEquals(FinishResult.Finished(id), engine.finish())
        assertEquals(RideStatus.COMPLETED, repo.rides.value.getValue(id).status)
        assertEquals(5, repo.points.value.getValue(id).size)
        assertNull(repo.recovery)
        assertEquals(TrackingStatus.IDLE, engine.state.value.status)
    }

    @Test
    fun `interrupted ride is recovered paused with its data after process death`() = runTest {
        // Process 1 records 30 s, persisted by the 10 s time threshold, then dies.
        val process1 = CoroutineScope(backgroundScope.coroutineContext + Job())
        val engine1 = engine(scope = process1)
        val id = (engine1.start(TrackingMode.GPS_ONLY) as StartResult.Started).rideId
        rideNorth(speed = 5.0, seconds = 30)
        process1.cancel()
        // Last batch was written by the 30 s tick, just before the fix at 30 s: 30 points, 145 m.
        val persisted = repo.rides.value.getValue(id)
        assertEquals(145.0, persisted.totalDistanceMeters, 1e-3)
        assertEquals(30, repo.points.value.getValue(id).size)

        // 2 minutes pass before the app is reopened.
        wallOffsetMillis = 120_000
        val engine2 = engine()
        assertEquals(RecoveryResult.Recovered(id), engine2.recover())

        val s = engine2.state.value
        assertEquals(TrackingStatus.PAUSED, s.status)
        assertTrue(s.recoveredFromInterruption)
        assertEquals(145.0, s.distanceMeters, 1e-3)
        assertEquals(29_000L, s.movingDurationMillis)
        assertEquals("elapsed includes the dead time", 150_000L, s.elapsedDurationMillis)

        engine2.resume()
        rideNorth(speed = 5.0, seconds = 10, fromMeters = 400.0)
        engine2.finish()

        val ride = repo.rides.value.getValue(id)
        assertEquals(RideStatus.COMPLETED, ride.status)
        assertEquals(195.0, ride.totalDistanceMeters, 1e-3)
        assertEquals(39_000L, ride.movingDurationMillis)
        assertEquals(41, repo.points.value.getValue(id).size)
        assertEquals(1, repo.points.value.getValue(id).maxOf { it.segment })
        assertNull(repo.recovery)
    }

    @Test
    fun `recover with nothing pending does nothing`() = runTest {
        assertEquals(RecoveryResult.NothingToRecover, engine().recover())
    }

    @Test
    fun `recovery pointer to a missing ride is cleared`() = runTest {
        repo.recovery = com.velo.core.model.TrackingRecoveryState(
            UUID.randomUUID(), RideStatus.ACTIVE, TrackingMode.GPS_ONLY, 0, 0, wallStart,
        )
        assertEquals(RecoveryResult.Discarded, engine().recover())
        assertNull(repo.recovery)
    }

    @Test
    fun `elapsed time ticks while waiting for the first fix`() = runTest {
        val engine = engine()
        engine.start(TrackingMode.GPS_ONLY)
        advanceTimeBy(3_000); runCurrent()
        assertEquals(3_000L, engine.state.value.elapsedDurationMillis)
        assertEquals(0L, engine.state.value.movingDurationMillis)
        assertNotNull(engine.state.value.rideId)
    }
}
