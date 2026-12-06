package com.velo.feature.ridesetup

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.velo.core.designsystem.theme.VeloTheme
import com.velo.core.model.TrackingMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class RideSetupScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val actions = mutableListOf<GpsAction>()

    private var starts = 0
    private var opens = 0

    private fun show(readiness: GpsReadiness, wheel: Int? = 2105, blocker: StartBlocker? = null, error: StartError? = null) = compose.setContent {
        VeloTheme {
            RideSetupScreen(
                uiState = RideSetupUiState(
                    TrackingMode.GPS_ONLY, readiness, wheelCircumferenceMm = wheel,
                    startBlocker = blocker ?: startBlocker(TrackingMode.GPS_ONLY, readiness, rideInProgress = false),
                    startError = error,
                ),
                onSelectMode = {},
                onGpsAction = { actions += it },
                onStartRide = { starts++ },
                onOpenLiveRide = { opens++ },
            )
        }
    }

    private fun scrollToText(text: String) = compose.onNode(hasScrollAction()).performScrollToNode(hasText(text))

    @Test
    fun missingPermissionOffersAllowLocation() {
        show(GpsReadiness.PERMISSION_REQUIRED)
        scrollToText("Allow location")
        compose.onNodeWithText("GPS · Permission needed").assertExists()
        compose.onNodeWithText("Allow location").performClick()
        assertEquals(listOf(GpsAction.REQUEST_PERMISSION), actions)
    }

    @Test
    fun blockedPermissionOpensAppSettings() {
        show(GpsReadiness.PERMISSION_BLOCKED)
        scrollToText("Open app settings")
        compose.onNodeWithText("Open app settings").performClick()
        assertEquals(listOf(GpsAction.OPEN_APP_SETTINGS), actions)
    }

    @Test
    fun locationOffOpensLocationSettings() {
        show(GpsReadiness.LOCATION_OFF)
        scrollToText("Turn on location")
        compose.onNodeWithText("GPS · Location is off").assertExists()
        compose.onNodeWithText("Turn on location").performClick()
        assertEquals(listOf(GpsAction.OPEN_LOCATION_SETTINGS), actions)
    }

    @Test
    fun readyShowsNoActionAndStartsTheRide() {
        show(GpsReadiness.READY)
        scrollToText("GPS · Ready")
        compose.onNodeWithText("Allow location").assertDoesNotExist()
        compose.onNodeWithText("Turn on location").assertDoesNotExist()
        scrollToText("Start ride")
        compose.onNodeWithText("Start ride").assertIsEnabled().performClick()
        assertEquals(1, starts)
    }

    @Test
    fun startIsDisabledWithExplanationWhenGpsIsNotReady() {
        show(GpsReadiness.LOCATION_OFF)
        scrollToText("Start ride")
        compose.onNodeWithText("Start ride").assertIsNotEnabled()
        compose.onNodeWithText("Fix the GPS status above to start a ride.").assertExists()
    }

    @Test
    fun rideInProgressOffersToOpenIt() {
        show(GpsReadiness.READY, blocker = StartBlocker.RIDE_IN_PROGRESS)
        scrollToText("Open current ride")
        compose.onNodeWithText("Open current ride").performClick()
        assertEquals(1, opens)
        assertEquals(0, starts)
    }

    @Test
    fun startErrorIsShown() {
        show(GpsReadiness.READY, error = StartError.LOCATION_UNAVAILABLE)
        scrollToText("Location became unavailable. Check the GPS status above and try again.")
    }

    @Test
    fun wheelCircumferenceIsShownFromSettings() {
        show(GpsReadiness.READY, wheel = 2096)
        scrollToText("2096 mm")
        compose.onNodeWithText("2096 mm").assertExists()
    }

    @Test
    fun sensorModeShowsBluetoothStatusAndActions() {
        val sensorActions = mutableListOf<SensorAction>()
        compose.setContent {
            VeloTheme {
                RideSetupScreen(
                    uiState = RideSetupUiState(
                        selectedMode = TrackingMode.SENSORS_ONLY,
                        gpsReadiness = GpsReadiness.PERMISSION_REQUIRED,
                        sensorReadiness = SensorReadiness.NO_SENSOR,
                        wheelCircumferenceMm = 2105,
                        startBlocker = StartBlocker.NO_SENSOR,
                    ),
                    onSelectMode = {},
                    onGpsAction = { actions += it },
                    onSensorAction = { sensorActions += it },
                )
            }
        }
        scrollToText("Manage sensors")
        compose.onNodeWithText("Bluetooth sensor · No sensor").assertExists()
        compose.onNodeWithText("GPS · Permission needed").assertDoesNotExist()
        compose.onNodeWithText("Manage sensors").performClick()
        scrollToText("Add a sensor to use this mode, or choose GPS only.")
        assertEquals(listOf(SensorAction.MANAGE_SENSORS), sensorActions)
    }

    @Test
    fun hybridWithBluetoothOffExplainsTheGpsFallback() {
        compose.setContent {
            VeloTheme {
                RideSetupScreen(
                    uiState = RideSetupUiState(
                        selectedMode = TrackingMode.HYBRID,
                        gpsReadiness = GpsReadiness.READY,
                        sensorReadiness = SensorReadiness.BLUETOOTH_OFF,
                        wheelCircumferenceMm = 2105,
                        startBlocker = null,
                    ),
                    onSelectMode = {},
                    onGpsAction = {},
                )
            }
        }
        scrollToText("Without Bluetooth, this ride uses GPS for speed and distance until the sensor connects.")
        scrollToText("Turn on Bluetooth")
    }
}
