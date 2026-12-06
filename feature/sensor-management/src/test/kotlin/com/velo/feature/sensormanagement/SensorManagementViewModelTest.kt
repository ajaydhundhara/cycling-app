package com.velo.feature.sensormanagement

import com.velo.core.common.testing.MainDispatcherRule
import com.velo.core.model.BicycleSettings
import com.velo.core.model.CscFeatures
import com.velo.core.model.DiscoveredSensor
import com.velo.core.model.SensorConnectionState
import com.velo.core.model.SensorConnectionStatus
import com.velo.core.model.SensorType
import com.velo.domain.repository.fake.FakeBicycleSettingsRepository
import com.velo.domain.repository.fake.FakeBluetoothAvailabilityProvider
import com.velo.domain.repository.fake.FakeSensorConnectionManager
import com.velo.domain.repository.fake.FakeSensorDeviceRepository
import com.velo.domain.repository.fake.FakeSensorScanner
import com.velo.domain.repository.fake.FakeUserPreferencesRepository
import com.velo.domain.repository.sensor.ScanFailure
import com.velo.domain.repository.sensor.SensorNotification
import com.velo.domain.repository.sensor.SensorScanException
import com.velo.domain.usecase.ForgetSensorUseCase
import com.velo.domain.usecase.ObserveBicycleSettingsUseCase
import com.velo.domain.usecase.ObserveBluetoothAvailabilityUseCase
import com.velo.domain.usecase.ObserveSavedSensorsUseCase
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import com.velo.domain.usecase.PreviewSensorUseCase
import com.velo.domain.usecase.RefreshBluetoothAvailabilityUseCase
import com.velo.domain.usecase.SaveSensorUseCase
import com.velo.domain.usecase.ScanForSensorsUseCase
import com.velo.domain.usecase.UpdateWheelCircumferenceUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class SensorManagementViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val bluetooth = FakeBluetoothAvailabilityProvider()
    private val scanner = FakeSensorScanner()
    private val connections = FakeSensorConnectionManager()
    private val devices = FakeSensorDeviceRepository()
    private val bicycle = FakeBicycleSettingsRepository(BicycleSettings(2000, "Bike", Instant.EPOCH))
    private val clock = Clock.fixed(Instant.parse("2026-06-01T06:00:00Z"), ZoneOffset.UTC)

    private fun vm() = SensorManagementViewModel(
        ObserveBluetoothAvailabilityUseCase(bluetooth),
        RefreshBluetoothAvailabilityUseCase(bluetooth),
        ObserveSavedSensorsUseCase(devices, connections),
        ObserveBicycleSettingsUseCase(bicycle),
        ObserveUserPreferencesUseCase(FakeUserPreferencesRepository()),
        ScanForSensorsUseCase(scanner),
        PreviewSensorUseCase(connections, bicycle),
        SaveSensorUseCase(devices, clock),
        ForgetSensorUseCase(devices),
        UpdateWheelCircumferenceUseCase(bicycle, clock),
    )

    private fun TestScope.subscribed(vm: SensorManagementViewModel) =
        backgroundScope.launch { vm.uiState.collect {} }.also { runCurrent() }

    private fun SensorManagementViewModel.state() = uiState.value!!

    @Test
    fun `scan lists new sensors and stops after the window`() = runTest {
        val vm = vm()
        subscribed(vm)
        vm.startScan()
        runCurrent()
        assertTrue(vm.state().scan.isScanning)
        scanner.emit(DiscoveredSensor("A", "Wheel", -60))
        runCurrent()
        assertEquals(listOf("A"), vm.state().scan.found.map { it.address })
        advanceTimeBy(SensorManagementViewModel.SCAN_WINDOW_MILLIS + 1)
        runCurrent()
        assertFalse(vm.state().scan.isScanning)
        assertEquals("scan stopped", 0, scanner.activeScans)
    }

    @Test
    fun `empty scan and scan failures are reported`() = runTest {
        val vm = vm()
        subscribed(vm)
        vm.startScan()
        advanceTimeBy(SensorManagementViewModel.SCAN_WINDOW_MILLIS + 1)
        runCurrent()
        assertTrue(vm.state().scan.finishedEmpty)

        vm.startScan()
        runCurrent()
        scanner.fail(SensorScanException(ScanFailure.TOO_FREQUENT))
        runCurrent()
        assertEquals(ScanFailure.TOO_FREQUENT, vm.state().scan.failure)
        assertFalse(vm.state().scan.isScanning)
    }

    @Test
    fun `a new sensor can be saved only after it reported what it measures`() = runTest {
        connections.autoConnect = false
        val vm = vm()
        subscribed(vm)
        vm.openPreview("AA:BB", "Wheel")
        runCurrent()
        assertEquals(setOf("AA:BB"), connections.requested.value["preview:AA:BB"])
        assertNull(vm.state().preview!!.capabilities)
        vm.saveSensorBeingPreviewed()
        runCurrent()
        assertTrue("nothing saved without capabilities", devices.observeDevices().first().isEmpty())

        connections.setState(
            SensorConnectionStatus("AA:BB", SensorConnectionState.CONNECTED, CscFeatures(wheelRevolutionData = true, crankRevolutionData = false)),
        )
        runCurrent()
        assertEquals(SensorType.SPEED, vm.state().preview!!.capabilities!!.sensorType)
        vm.saveSensorBeingPreviewed()
        runCurrent()
        val saved = devices.observeDevices().first().single()
        assertEquals("Wheel", saved.displayName)
        assertEquals(SensorType.SPEED, saved.sensorType)
        assertEquals(SensorMessage.SAVED, vm.state().message)
        assertNull("preview closed and connection released", vm.state().preview)
        assertNull(connections.requested.value["preview:AA:BB"])
    }

    @Test
    fun `capabilities fall back to the data the sensor sent`() = runTest {
        val vm = vm()
        subscribed(vm)
        vm.openPreview("C", null)
        runCurrent()
        assertEquals("Sensor C", vm.state().preview!!.name)
        // Connected without a feature characteristic; crank-only notification arrives.
        connections.emit(SensorNotification("C", 1, byteArrayOf(0x02, 5, 0, 0, 0), 0))
        runCurrent()
        assertEquals(SensorType.CADENCE, vm.state().preview!!.capabilities!!.sensorType)
    }

    @Test
    fun `forget asks first and removes the sensor`() = runTest {
        val vm = vm()
        subscribed(vm)
        SaveSensorUseCase(devices, clock)("A", "Wheel", CscFeatures(true, true))
        runCurrent()
        val device = vm.state().saved.single().device
        vm.askForget(device)
        runCurrent()
        assertEquals(device, vm.state().confirmForget)
        vm.confirmForget()
        runCurrent()
        assertTrue(vm.state().saved.isEmpty())
        assertEquals(SensorMessage.FORGOTTEN, vm.state().message)
        vm.onMessageShown()
        runCurrent()
        assertNull(vm.state().message)
    }

    @Test
    fun `wheel circumference editor validates`() = runTest {
        val vm = vm()
        subscribed(vm)
        assertEquals(2000, vm.state().wheelCircumferenceMm)
        vm.openWheelEditor(2000)
        vm.onWheelInputChange("50a0")
        runCurrent()
        assertEquals("500", vm.state().wheelEditor!!.input)
        vm.saveWheel()
        runCurrent()
        assertTrue(vm.state().wheelEditor!!.invalid)
        vm.onWheelInputChange("2136")
        vm.saveWheel()
        runCurrent()
        assertNull(vm.state().wheelEditor)
        assertEquals(2136, vm.state().wheelCircumferenceMm)
        assertEquals(SensorMessage.WHEEL_SAVED, vm.state().message)
    }

    @Test
    fun `refresh rechecks bluetooth`() = runTest {
        val vm = vm()
        vm.refreshBluetooth()
        assertEquals(1, bluetooth.refreshCount)
    }
}
