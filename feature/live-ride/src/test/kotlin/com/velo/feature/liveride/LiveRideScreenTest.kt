package com.velo.feature.liveride

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.velo.core.designsystem.theme.VeloTheme
import com.velo.core.model.GpsSignal
import com.velo.core.model.MeasurementSource
import com.velo.core.model.SensorSignal
import com.velo.core.model.LiveRideState
import com.velo.core.model.TrackingMode
import com.velo.core.model.TrackingStatus
import com.velo.core.model.UnitSystem
import org.junit.Assert.assertEquals
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsOff
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class LiveRideScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<String>()

    private val ride = LiveRideState(
        status = TrackingStatus.ACTIVE, rideId = UUID.randomUUID(), trackingMode = TrackingMode.GPS_ONLY,
        startedAt = Instant.EPOCH, distanceMeters = 12_345.0, currentSpeedMps = 7.5, averageSpeedMps = 6.0,
        maxSpeedMps = 11.0, movingDurationMillis = 2_000_000, elapsedDurationMillis = 2_530_000,
        elevationGainMeters = 88.0, isMoving = true, gpsSignal = GpsSignal.GOOD,
    )

    private fun show(state: LiveRideUiState, dark: Boolean = true) = compose.setContent {
        VeloTheme(darkTheme = dark) {
            LiveRideScreen(
                onSetHighContrast = { events += "contrast:$it" },
                uiState = state,
                onPause = { events += "pause" },
                onResume = { events += "resume" },
                onFinish = { events += "finish" },
                onDone = { events += "done" },
                onOpenRideSetup = { events += "setup" },
            )
        }
    }

    private fun scrollTo(text: String) = compose.onNode(hasScrollAction()).performScrollToNode(hasText(text))

    @Test
    fun recordingShowsMetricsAndStatus() {
        show(LiveRideUiState.Riding(ride, UnitSystem.METRIC, keepScreenOn = true))
        compose.onNodeWithText("Recording").assertExists()
        compose.onNodeWithText("GPS good").assertExists()
        compose.onNodeWithText("27.0").assertExists() // 7.5 m/s in km/h
        compose.onNodeWithContentDescription("Distance: 12.35 km").assertExists()
        compose.onNodeWithContentDescription("Elapsed time: 42:10").assertExists()
        compose.onNodeWithContentDescription("Moving time: 33:20").assertExists()
        compose.onNodeWithContentDescription("Elevation gain: 88 m").assertExists()
    }

    @Test
    fun pauseButtonPausesAndFinishNeedsConfirmation() {
        show(LiveRideUiState.Riding(ride, UnitSystem.METRIC, keepScreenOn = true))
        scrollTo("Pause"); compose.onNodeWithText("Pause").performClick()
        scrollTo("Finish ride"); compose.onNodeWithText("Finish ride").performClick()
        compose.onNodeWithText("Finish this ride?").assertExists()
        compose.onNodeWithText("Keep riding").performClick()
        assertEquals(listOf("pause"), events)
        compose.onNodeWithText("Finish ride").performClick()
        compose.onNodeWithText("Finish").performClick()
        assertEquals(listOf("pause", "finish"), events)
    }

    @Test
    fun pausedRecoveredRideExplainsAndOffersResume() {
        show(LiveRideUiState.Riding(ride.copy(status = TrackingStatus.PAUSED, recoveredFromInterruption = true, gpsSignal = GpsSignal.OFF), UnitSystem.METRIC, true))
        compose.onNodeWithText("Paused").assertExists()
        compose.onNodeWithText("Ride restored").assertExists()
        scrollTo("Resume"); compose.onNodeWithText("Resume").performClick()
        assertEquals(listOf("resume"), events)
    }

    @Test
    fun gpsLossAndCommandProblemsAreExplained() {
        show(LiveRideUiState.Riding(ride.copy(gpsSignal = GpsSignal.LOST, isMoving = false), UnitSystem.METRIC, true, message = LiveRideMessage.SAVE_FAILED))
        compose.onNodeWithText("GPS lost").assertExists()
        compose.onNodeWithText("Stopped").assertExists()
        compose.onNodeWithText("No GPS fix. Distance is not counted until the signal returns.").assertExists()
        compose.onNodeWithText("The ride could not be saved. It is paused and nothing is lost; try Finish again.").assertExists()
    }

    @Test
    fun highContrastDashboardRendersWithToggleOn() {
        show(LiveRideUiState.Riding(ride, UnitSystem.METRIC, true, highContrast = true))
        compose.onNodeWithText("Recording").assertExists()
        compose.onNodeWithContentDescription("Distance: 12.35 km").assertExists()
        compose.onNodeWithContentDescription("High contrast").assertIsOn().performClick()
        assertEquals(listOf("contrast:false"), events)
    }

    @Test
    fun highContrastToggleReportsTheNewValue() {
        show(LiveRideUiState.Riding(ride, UnitSystem.METRIC, true, highContrast = false), dark = false)
        compose.onNodeWithContentDescription("High contrast").assertIsOff().performClick()
        assertEquals(listOf("contrast:true"), events)
    }

    @Test
    fun imperialUnits() {
        show(LiveRideUiState.Riding(ride, UnitSystem.IMPERIAL, true))
        compose.onNodeWithContentDescription("Distance: 7.67 mi").assertExists()
        compose.onNodeWithContentDescription("Avg speed: 13.4 mph").assertExists()
    }

    @Test
    fun noRideOffersRideSetup() {
        show(LiveRideUiState.NoRide)
        compose.onNodeWithText("No ride in progress").assertExists()
        compose.onNodeWithText("Prepare a ride").performClick()
        assertEquals(listOf("setup"), events)
    }

    @Test
    fun sensorOnlyRideShowsSensorStatusAndCadenceInsteadOfGps() {
        val sensorRide = ride.copy(
            trackingMode = TrackingMode.SENSORS_ONLY, gpsSignal = GpsSignal.OFF, cadenceRpm = 87,
            speedSource = MeasurementSource.BLUETOOTH_SENSOR, sensorSignal = SensorSignal.RECEIVING,
        )
        show(LiveRideUiState.Riding(sensorRide, UnitSystem.METRIC, keepScreenOn = false))
        compose.onNodeWithText("Sensor connected").assertExists()
        compose.onNodeWithText("GPS off").assertDoesNotExist()
        compose.onNode(hasScrollAction()).performScrollToNode(hasContentDescription("Cadence: 87 rpm"))
    }

    @Test
    fun sensorOnlyWithoutDataWarnsThatDistanceIsNotCounted() {
        val sensorRide = ride.copy(
            trackingMode = TrackingMode.SENSORS_ONLY, gpsSignal = GpsSignal.OFF, cadenceRpm = null,
            speedSource = null, sensorSignal = SensorSignal.RECONNECTING,
        )
        show(LiveRideUiState.Riding(sensorRide, UnitSystem.METRIC, keepScreenOn = false))
        compose.onNodeWithText("Sensor reconnecting").assertExists()
        compose.onNodeWithText("No data from the speed sensor. Distance is not counted until it reconnects.").assertExists()
        compose.onNode(hasScrollAction()).performScrollToNode(hasContentDescription("Cadence: – rpm"))
    }

    @Test
    fun hybridRideShowsTheSpeedSource() {
        val hybrid = ride.copy(trackingMode = TrackingMode.HYBRID, speedSource = MeasurementSource.GPS, sensorSignal = SensorSignal.RECONNECTING)
        show(LiveRideUiState.Riding(hybrid, UnitSystem.METRIC, keepScreenOn = false))
        compose.onNodeWithText("Speed from GPS").assertExists()
        compose.onNodeWithText("GPS good").assertExists()
        compose.onNodeWithText("Sensor reconnecting").assertExists()
    }
}
