package com.velo.core.tracking

import com.velo.core.model.BicycleSettings
import com.velo.core.model.BluetoothAdapterState
import com.velo.core.model.BluetoothAvailability
import com.velo.core.model.FinishResult
import com.velo.core.model.GpsSignal
import com.velo.core.model.LocationSample
import com.velo.core.model.MeasurementSource
import com.velo.core.model.RecoveryResult
import com.velo.core.model.RideStatus
import com.velo.core.model.SensorConnectionState
import com.velo.core.model.SensorConnectionStatus
import com.velo.core.model.SensorDevice
import com.velo.core.model.SensorSignal
import com.velo.core.model.SensorType
import com.velo.core.model.StartResult
import com.velo.core.model.TrackingMode
import com.velo.core.model.TrackingStatus
import com.velo.domain.calculation.Haversine
import com.velo.domain.calculation.csc.CscProtocol
import com.velo.domain.repository.MonotonicClock
import com.velo.domain.repository.fake.FakeBicycleSettingsRepository
import com.velo.domain.repository.fake.FakeBluetoothAvailabilityProvider
import com.velo.domain.repository.fake.FakeLocationProvider
import com.velo.domain.repository.fake.FakeRideRepository
import com.velo.domain.repository.fake.FakeSensorConnectionManager
import com.velo.domain.repository.fake.FakeSensorDeviceRepository
import com.velo.domain.repository.sensor.SensorNotification
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

/** Sensor-only and hybrid modes. Notifications are synthetic CSC values built in the test. */
@OptIn(ExperimentalCoroutinesApi::class)
class RideTrackingEngineSensorTest {

    private val location = FakeLocationProvider()
    private val repo = FakeRideRepository()
    private val connections = FakeSensorConnectionManager()
    private val bluetooth = FakeBluetoothAvailabilityProvider()
    private val bicycle = FakeBicycleSettingsRepository(BicycleSettings(2000, "Test bike", Instant.EPOCH))
    private val speedSensor = SensorDevice(
        id = UUID.randomUUID(), displayName = "Speed", deviceAddress = "AA:00:00:00:00:01",
        sensorType = SensorType.SPEED, serviceUuid = CscProtocol.SERVICE_UUID, isPaired = true, lastConnectedAt = null,
    )
    private val cadenceSensor = speedSensor.copy(
        id = UUID.randomUUID(), displayName = "Cadence", deviceAddress = "AA:00:00:00:00:02", sensorType = SensorType.CADENCE,
    )
    private val devices = FakeSensorDeviceRepository(listOf(speedSensor))
    private val wallStart = Instant.parse("2026-06-01T06:00:00Z")
    private val metersPerDegLat = Haversine.EARTH_RADIUS_METERS * Math.PI / 180.0

    private fun TestScope.engine() = RideTrackingEngine(
        locationProvider = location,
        rideRepository = repo,
        monotonicClock = MonotonicClock { testScheduler.currentTime * 1_000_000 },
        clock = object : Clock() {
            override fun getZone(): ZoneId = ZoneOffset.UTC
            override fun withZone(zone: ZoneId?) = this
            override fun instant(): Instant = wallStart.plusMillis(testScheduler.currentTime)
        },
        scope = backgroundScope,
        config = TrackingEngineConfig(),
        sensorConnections = connections,
        sensorDevices = devices,
        bicycleSettings = bicycle,
        bluetooth = bluetooth,
    )

    /** Wheel state of the simulated sensor: one revolution = 2.0 m (the configured circumference). */
    private var wheelRevs = 0L
    private var wheelEventTime = 0

    /** Advances the simulated wheel by [revs] whose last event happened now, and delivers a notification. */
    private fun TestScope.wheel(revs: Long, address: String = speedSensor.deviceAddress, epoch: Long = 1) {
        wheelRevs += revs
        if (revs > 0) wheelEventTime = ((testScheduler.currentTime * 1024 / 1000) % 65_536).toInt()
        val value = byteArrayOf(0x01) + le(wheelRevs, 4) + le(wheelEventTime.toLong(), 2)
        connections.emit(SensorNotification(address, epoch, value, testScheduler.currentTime * 1_000_000))
        runCurrent()
    }

    private fun TestScope.crank(revs: Int, eventMillis: Long) {
        val time = (eventMillis * 1024 / 1000) % 65_536
        val value = byteArrayOf(0x02) + le(revs.toLong(), 2) + le(time, 2)
        connections.emit(SensorNotification(cadenceSensor.deviceAddress, 1, value, testScheduler.currentTime * 1_000_000))
        runCurrent()
    }

    private fun le(v: Long, n: Int) = ByteArray(n) { i -> (v shr (8 * i)).toByte() }

    private fun TestScope.fix(north: Double, speed: Float) = LocationSample(
        latitude = 52.52 + north / metersPerDegLat, longitude = 13.405, altitudeMeters = null,
        horizontalAccuracyMeters = 5f, speedMps = speed, speedAccuracyMps = null,
        timeMillis = wallStart.toEpochMilli() + testScheduler.currentTime,
        elapsedRealtimeNanos = testScheduler.currentTime * 1_000_000,
    )

    private fun TestScope.gps(north: Double, speed: Float) {
        location.emit(fix(north, speed))
        runCurrent()
    }

    @Test
    fun `sensor-only ride uses the wheel and never starts location`() = runTest {
        val engine = engine()
        val id = (engine.start(TrackingMode.SENSORS_ONLY) as StartResult.Started).rideId
        assertFalse(location.isStarted)
        assertEquals(setOf(speedSensor.deviceAddress), connections.requested.value["ride-tracking"])

        wheel(0) // baseline
        repeat(30) {
            advanceTimeBy(1_000)
            wheel(3) // 3 revolutions × 2.0 m per second = 6 m/s
        }
        val s = engine.state.value
        assertEquals(180.0, s.distanceMeters, 1e-6)
        assertEquals(6.0, s.currentSpeedMps, 1e-2)
        assertEquals(MeasurementSource.BLUETOOTH_SENSOR, s.speedSource)
        assertEquals(SensorSignal.RECEIVING, s.sensorSignal)
        assertEquals(GpsSignal.OFF, s.gpsSignal)
        assertEquals(30_000L, s.movingDurationMillis)

        assertEquals(FinishResult.Finished(id), engine.finish())
        val ride = repo.rides.value.getValue(id)
        assertEquals(180.0, ride.totalDistanceMeters, 1e-6)
        assertEquals(TrackingMode.SENSORS_ONLY, ride.trackingMode)
        assertEquals(0, ride.gpsPointCount)
        assertTrue("samples stored, one per second", devices.samples.size in 29..31)
        assertTrue(devices.samples.all { it.rideId == id && it.sensorId == speedSensor.id })
        assertNull("connections released", connections.requested.value["ride-tracking"])
    }

    @Test
    fun `sensor-only needs a speed sensor and bluetooth`() = runTest {
        val cadenceOnly = FakeSensorDeviceRepository(listOf(cadenceSensor))
        val engine = RideTrackingEngine(
            location, repo, { 0L }, Clock.systemUTC(), backgroundScope, TrackingEngineConfig(),
            connections, cadenceOnly, bicycle, bluetooth,
        )
        assertEquals(StartResult.NoSensor, engine.start(TrackingMode.SENSORS_ONLY))

        val off = BluetoothAvailability(BluetoothAdapterState.OFF, canConnect = true, canScan = true)
        bluetooth.state.value = off
        assertEquals(StartResult.BluetoothUnavailable(off), engine().start(TrackingMode.SENSORS_ONLY))
        assertTrue(repo.rides.value.isEmpty())
    }

    @Test
    fun `hybrid starts with bluetooth off and uses gps`() = runTest {
        bluetooth.state.value = BluetoothAvailability(BluetoothAdapterState.OFF, canConnect = true, canScan = true)
        val engine = engine()
        assertTrue(engine.start(TrackingMode.HYBRID) is StartResult.Started)
        assertTrue(location.isStarted)
        gps(0.0, 5f)
        repeat(10) { i ->
            advanceTimeBy(1_000)
            gps(5.0 * (i + 1), 5f)
        }
        val s = engine.state.value
        assertEquals(50.0, s.distanceMeters, 1e-3)
        assertEquals(MeasurementSource.GPS, s.speedSource)
        assertEquals(SensorSignal.BLUETOOTH_UNAVAILABLE, s.sensorSignal)
    }

    @Test
    fun `hybrid prefers the sensor and falls back to gps when it drops`() = runTest {
        val engine = engine()
        val id = (engine.start(TrackingMode.HYBRID) as StartResult.Started).rideId
        gps(0.0, 7f)
        wheel(0)
        var north = 0.0
        repeat(20) {
            advanceTimeBy(1_000)
            north += 7.0 // GPS reads 7 m/s, the sensor 6 m/s: only the sensor may count
            gps(north, 7f)
            wheel(3)
        }
        assertEquals(120.0, engine.state.value.distanceMeters, 1e-6)
        assertEquals(MeasurementSource.BLUETOOTH_SENSOR, engine.state.value.speedSource)
        assertEquals(6.0, engine.state.value.currentSpeedMps, 1e-2)

        // The sensor goes silent; GPS continues for 20 s.
        connections.setState(SensorConnectionStatus(speedSensor.deviceAddress, SensorConnectionState.RECONNECTING, attempt = 1))
        repeat(20) {
            advanceTimeBy(1_000)
            north += 7.0
            gps(north, 7f)
        }
        val s = engine.state.value
        assertEquals(MeasurementSource.GPS, s.speedSource)
        assertEquals(SensorSignal.RECONNECTING, s.sensorSignal)
        assertEquals(7.0, s.currentSpeedMps, 1e-3)
        assertEquals("every GPS second after the last sensor reading counts once", 120.0 + 140.0, s.distanceMeters, 1e-3)

        // The sensor reconnects (new epoch): its first reading only sets a baseline.
        connections.setState(SensorConnectionStatus(speedSensor.deviceAddress, SensorConnectionState.CONNECTED))
        advanceTimeBy(500)
        wheel(50, epoch = 2)
        assertEquals(260.0, engine.state.value.distanceMeters, 1e-3)
        advanceTimeBy(500)
        north += 7.0
        gps(north, 7f)
        advanceTimeBy(500)
        wheel(3, epoch = 2)
        assertEquals(266.0, engine.state.value.distanceMeters, 1e-3)

        engine.finish()
        assertEquals(266.0, repo.rides.value.getValue(id).totalDistanceMeters, 1e-3)
        assertEquals("GPS route still recorded", 42, repo.points.value.getValue(id).size)
    }

    @Test
    fun `cadence from a cadence-only sensor in hybrid mode`() = runTest {
        devices.upsert(cadenceSensor)
        val engine = engine()
        engine.start(TrackingMode.HYBRID)
        assertEquals(
            setOf(speedSensor.deviceAddress, cadenceSensor.deviceAddress),
            connections.requested.value["ride-tracking"],
        )
        crank(100, 0)
        advanceTimeBy(1_000)
        crank(101, 667) // one revolution in 0.667 s ≈ 90 rpm
        assertEquals(90, engine.state.value.cadenceRpm)
        advanceTimeBy(10_000); runCurrent()
        assertNull("stale cadence disappears", engine.state.value.cadenceRpm)
    }

    @Test
    fun `pause ignores notifications and resume re-baselines`() = runTest {
        val engine = engine()
        engine.start(TrackingMode.SENSORS_ONLY)
        wheel(0)
        repeat(5) {
            advanceTimeBy(1_000)
            wheel(3)
        }
        engine.pause()
        repeat(5) {
            advanceTimeBy(1_000)
            wheel(3) // pushing the bike while paused
        }
        assertEquals(30.0, engine.state.value.distanceMeters, 1e-6)
        assertEquals("links stay up while paused", setOf(speedSensor.deviceAddress), connections.requested.value["ride-tracking"])
        engine.resume()
        advanceTimeBy(1_000)
        wheel(3) // baseline after resume
        advanceTimeBy(1_000)
        wheel(3)
        assertEquals(36.0, engine.state.value.distanceMeters, 1e-6)
    }

    @Test
    fun `malformed notifications are counted and ignored`() = runTest {
        val engine = engine()
        engine.start(TrackingMode.SENSORS_ONLY)
        connections.emit(SensorNotification(speedSensor.deviceAddress, 1, byteArrayOf(0x01, 0x02), 0))
        connections.emit(SensorNotification("unknown", 1, byteArrayOf(0x01), 0))
        runCurrent()
        assertEquals(1, engine.sensorDecodeFailures.value)
        assertEquals(0.0, engine.state.value.distanceMeters, 0.0)
    }

    @Test
    fun `sensor-only ride is recovered and reconnects its sensors`() = runTest {
        val first = engine()
        val id = (first.start(TrackingMode.SENSORS_ONLY) as StartResult.Started).rideId
        wheel(0)
        repeat(12) {
            advanceTimeBy(1_000)
            wheel(3)
        }
        // Process death: a new engine instance, the connection manager starts empty.
        connections.release("ride-tracking")
        val second = engine()
        assertEquals(RecoveryResult.Recovered(id), second.recover())
        assertEquals(TrackingStatus.PAUSED, second.state.value.status)
        assertEquals(TrackingMode.SENSORS_ONLY, second.state.value.trackingMode)
        assertEquals(setOf(speedSensor.deviceAddress), connections.requested.value["ride-tracking"])
        assertEquals(RideStatus.PAUSED, repo.rides.value.getValue(id).status)
        assertTrue("checkpointed distance survives", repo.rides.value.getValue(id).totalDistanceMeters > 0)
    }

    @Test
    fun `samples of a sensor forgotten mid-ride are kept unlinked`() = runTest {
        val engine = engine()
        val id = (engine.start(TrackingMode.SENSORS_ONLY) as StartResult.Started).rideId
        wheel(0)
        advanceTimeBy(1_000)
        wheel(3)
        devices.delete(speedSensor.id)
        assertTrue(engine.finish() is FinishResult.Finished)
        assertTrue(devices.getSamples(id).isNotEmpty())
        assertTrue(devices.getSamples(id).all { it.sensorId == null })
    }
}
