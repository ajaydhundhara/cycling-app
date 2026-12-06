package com.velo.feature.sensormanagement

import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.velo.core.designsystem.theme.VeloTheme
import com.velo.core.model.BluetoothAdapterState
import com.velo.core.model.BluetoothAvailability
import com.velo.core.model.CscFeatures
import com.velo.core.model.DiscoveredSensor
import com.velo.core.model.SensorConnectionState
import com.velo.core.model.SensorConnectionStatus
import com.velo.core.model.SensorDevice
import com.velo.core.model.SensorType
import com.velo.core.model.UnitSystem
import com.velo.domain.usecase.SavedSensor
import com.velo.domain.usecase.SensorPreview
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class SensorManagementScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<String>()
    private val ready = BluetoothAvailability(BluetoothAdapterState.ON, canConnect = true, canScan = true)
    private val base = SensorManagementUiState(
        bluetooth = ready,
        saved = emptyList(),
        scan = ScanUiState(),
        preview = null,
        wheelCircumferenceMm = 2105,
        unitSystem = UnitSystem.METRIC,
    )

    private fun show(state: SensorManagementUiState, permanentlyDenied: Boolean = false) = compose.setContent {
        VeloTheme {
            SensorManagementScreen(
                state = state,
                permanentlyDenied = permanentlyDenied,
                onBack = { events += "back" },
                actions = SensorActions(
                    onRequestPermission = { events += "permission" },
                    onOpenAppSettings = { events += "settings" },
                    onTurnOnBluetooth = { events += "enable" },
                    onStartScan = { events += "scan" },
                    onPreview = { address, _ -> events += "preview:$address" },
                    onSavePreview = { events += "save" },
                    onForget = { events += "forget:${it.displayName}" },
                    onEditWheel = { events += "wheel:$it" },
                ),
            )
        }
    }

    private fun scrollTo(text: String) = compose.onNode(hasScrollAction()).performScrollToNode(hasText(text))

    @Test
    fun readyStateShowsWheelAndScan() {
        show(base)
        compose.onNodeWithText("Ready").assertExists()
        compose.onNodeWithText("2105 mm").assertExists()
        compose.onNodeWithText("Edit").performClick()
        scrollTo("Find sensors")
        compose.onNodeWithText("Find sensors").performClick()
        assertEquals(listOf("wheel:2105", "scan"), events)
    }

    @Test
    fun missingPermissionOffersTheRequestThenSettings() {
        show(base.copy(bluetooth = ready.copy(canConnect = false, canScan = false)))
        compose.onNodeWithText("Permission needed").assertExists()
        compose.onNodeWithText("Allow").performClick()
        assertEquals(listOf("permission"), events)
    }

    @Test
    fun permanentlyDeniedOpensAppSettings() {
        show(base.copy(bluetooth = ready.copy(canConnect = false, canScan = false)), permanentlyDenied = true)
        compose.onNodeWithText("Open app settings").performClick()
        assertEquals(listOf("settings"), events)
    }

    @Test
    fun bluetoothOffOffersToTurnItOn() {
        show(base.copy(bluetooth = ready.copy(adapter = BluetoothAdapterState.OFF)))
        compose.onNodeWithText("Turn on Bluetooth").performClick()
        assertEquals(listOf("enable"), events)
    }

    @Test
    fun foundSensorsCanBeChecked() {
        show(base.copy(scan = ScanUiState(found = listOf(DiscoveredSensor("AA:BB", "Wheel 123", -61)))))
        scrollTo("Wheel 123")
        compose.onNodeWithText("Wheel 123").performClick()
        assertEquals(listOf("preview:AA:BB"), events)
    }

    @Test
    fun previewShowsLiveValuesAndSaves() {
        val preview = PreviewUiState(
            address = "AA:BB",
            name = "Wheel 123",
            isSaved = false,
            preview = SensorPreview(
                SensorConnectionStatus("AA:BB", SensorConnectionState.CONNECTED, CscFeatures(true, true)),
                speedMps = 7.5,
                cadenceRpm = 88,
                notificationCount = 4,
            ),
        )
        show(base.copy(preview = preview))
        scrollTo("Checking Wheel 123")
        compose.onNodeWithContentDescription("Speed: 27.0 km/h").assertExists()
        compose.onNodeWithContentDescription("Cadence: 88 rpm").assertExists()
        compose.onNodeWithText("Reports: Speed, Cadence").assertExists()
        scrollTo("Save sensor")
        compose.onNodeWithText("Save sensor").performClick()
        assertEquals(listOf("save"), events)
    }

    @Test
    fun savedSensorShowsTypeAndStatusAndCanBeForgotten() {
        val device = SensorDevice(UUID.randomUUID(), "Rear wheel", "AA:BB", SensorType.SPEED, "1816", true, null)
        show(base.copy(saved = listOf(SavedSensor(device, SensorConnectionStatus("AA:BB", SensorConnectionState.RECONNECTING)))))
        scrollTo("Rear wheel")
        compose.onNodeWithText("Speed sensor · Connection lost, retrying…").assertExists()
        scrollTo("Forget")
        compose.onNodeWithText("Forget").performClick()
        assertEquals(listOf("forget:Rear wheel"), events)
    }

    @Test
    fun compatibilityIsNotOverstated() {
        show(base)
        scrollTo("VELO supports sensors that use the standard Bluetooth Cycling Speed and Cadence profile. Compatibility with specific sensor models has not been verified yet.")
    }
}
