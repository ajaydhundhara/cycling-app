package com.velo.domain.usecase

import app.cash.turbine.test
import com.velo.core.model.BicycleSettings
import com.velo.core.model.CscFeatures
import com.velo.core.model.DiscoveredSensor
import com.velo.core.model.SensorConnectionState
import com.velo.core.model.SensorConnectionStatus
import com.velo.core.model.SensorType
import com.velo.domain.repository.fake.FakeBicycleSettingsRepository
import com.velo.domain.repository.fake.FakeSensorConnectionManager
import com.velo.domain.repository.fake.FakeSensorDeviceRepository
import com.velo.domain.repository.fake.FakeSensorScanner
import com.velo.domain.repository.sensor.SensorNotification
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class SensorUseCasesTest {
    private val clock = Clock.fixed(Instant.parse("2026-06-01T06:00:00Z"), ZoneOffset.UTC)
    private val repo = FakeSensorDeviceRepository()
    private val connections = FakeSensorConnectionManager()

    @Test
    fun `scan merges repeated advertisements and keeps the name`() = runTest {
        val scanner = FakeSensorScanner()
        ScanForSensorsUseCase(scanner)().test {
            assertEquals(emptyList<DiscoveredSensor>(), awaitItem())
            scanner.emit(DiscoveredSensor("A", "Wheel", -80))
            assertEquals(listOf(DiscoveredSensor("A", "Wheel", -80)), awaitItem())
            scanner.emit(DiscoveredSensor("B", null, -50))
            assertEquals(listOf("B", "A"), awaitItem().map { it.address })
            scanner.emit(DiscoveredSensor("A", null, -40))
            assertEquals(listOf(DiscoveredSensor("A", "Wheel", -40), DiscoveredSensor("B", null, -50)), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals("scan stops when collection stops", 0, scanner.activeScans)
    }

    @Test
    fun `save uses the capabilities read from the sensor`() = runTest {
        val save = SaveSensorUseCase(repo, clock)
        val result = save("AA:BB:CC:DD:EE:FF", "  ", CscFeatures(wheelRevolutionData = true, crankRevolutionData = true))
        val device = (result as SaveSensorResult.Saved).device
        assertEquals(SensorType.SPEED_AND_CADENCE, device.sensorType)
        assertEquals("Sensor EE:FF", device.displayName)
        assertTrue(device.isPaired)

        // Saving the same address again updates it.
        val again = save("AA:BB:CC:DD:EE:FF", "Rear wheel", CscFeatures(true, false)) as SaveSensorResult.Saved
        assertEquals(device.id, again.device.id)
        assertEquals(listOf(SensorType.SPEED), repo.observeDevices().first().map { it.sensorType })

        assertEquals(SaveSensorResult.NoCscCapability, save("11:22", "X", CscFeatures(false, false)))
    }

    @Test
    fun `saved sensors carry their connection status and forget removes them`() = runTest {
        val device = (SaveSensorUseCase(repo, clock)("A", "Wheel", CscFeatures(true, false)) as SaveSensorResult.Saved).device
        ObserveSavedSensorsUseCase(repo, connections)().test {
            assertNull(awaitItem().single().connection)
            connections.request("ride", setOf("A"))
            assertEquals(SensorConnectionState.CONNECTED, awaitItem().single().connection?.state)
            ForgetSensorUseCase(repo)(device.id)
            assertEquals(emptyList<SavedSensor>(), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `preview connects while collected and decodes live values`() = runTest {
        val bicycle = FakeBicycleSettingsRepository(BicycleSettings(2000, "Bike", Instant.EPOCH))
        PreviewSensorUseCase(connections, bicycle)("A").test {
            val first = awaitItem()
            assertEquals(SensorConnectionState.CONNECTED, first.status?.state)
            assertEquals(setOf("A"), connections.requested.value["preview:A"])
            // Baseline, then 2 wheel revolutions (4 m) in 1 s and 1 crank revolution in 0.75 s.
            connections.emit(SensorNotification("A", 1, hex("03 0A 00 00 00 00 00 05 00 00 00"), 0))
            assertEquals(1, awaitItem().notificationCount)
            connections.emit(SensorNotification("A", 1, hex("03 0C 00 00 00 00 04 06 00 00 03"), 1_000_000_000))
            val live = awaitItem()
            assertEquals(4.0, live.speedMps!!, 1e-9)
            assertEquals(80, live.cadenceRpm)
            connections.emit(SensorNotification("B", 1, hex("01 00 00 00 00 00 00"), 1_000_000_000))
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
        assertNull("released when the screen stops collecting", connections.requested.value["preview:A"])
    }

    @Test
    fun `wheel circumference is validated`() = runTest {
        val bicycle = FakeBicycleSettingsRepository()
        val update = UpdateWheelCircumferenceUseCase(bicycle, clock)
        assertEquals(UpdateWheelCircumferenceResult.OutOfRange, update(999))
        assertEquals(UpdateWheelCircumferenceResult.OutOfRange, update(3001))
        assertEquals(BicycleSettings.DEFAULT_WHEEL_CIRCUMFERENCE_MM, bicycle.state.value.wheelCircumferenceMm)
        assertEquals(UpdateWheelCircumferenceResult.Saved, update(2136))
        assertEquals(2136, bicycle.state.value.wheelCircumferenceMm)
        assertEquals(clock.instant(), bicycle.state.value.updatedAt)
    }

    private fun hex(s: String) = s.split(' ').map { it.toInt(16).toByte() }.toByteArray()
}
