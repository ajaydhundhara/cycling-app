package com.velo.feature.ridedetails

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.velo.core.designsystem.theme.VeloTheme
import com.velo.core.model.RideStatus
import com.velo.core.model.TrackingMode
import com.velo.core.model.UnitSystem
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rGB")
class RideDetailsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()
    private val actions = RideDetailsActions(
        onBack = { calls += "back" },
        onExport = { calls += "export:$it" },
        onDelete = { calls += "delete" },
        onMessageShown = { calls += "shown" },
    )

    private fun show(state: RideDetailsUiState) = compose.setContent {
        VeloTheme { RideDetailsScreen(state, actions, zone = RideDetailsPreviewData.zone) }
    }

    private fun scrollTo(matcher: SemanticsMatcher) {
        compose.onNode(hasScrollAction()).performScrollToNode(matcher)
    }

    @Test
    fun showsSummaryRouteAndCharts() {
        val details = RideDetailsPreviewData.details()
        show(RideDetailsUiState.Ready(details, UnitSystem.METRIC))
        compose.onNodeWithText("Tuesday, 9 June 2026").assertExists()
        compose.onNodeWithText("18:00 – 19:07").assertExists()
        compose.onNode(hasContentDescription("Distance: 24.60 km")).assertExists()
        // Weighted: 24.6 km in 62 min.
        compose.onNode(hasContentDescription("Avg speed: 23.8 km/h")).assertExists()
        compose.onNode(hasContentDescription("Max speed: 40.3 km/h")).assertExists()
        compose.onNode(hasContentDescription("Elevation gain: 182 m")).assertExists()

        val route = hasContentDescription("Route shape, about", substring = true)
        scrollTo(route)
        compose.onNode(hasContentDescription("2 stretches", substring = true)).assertExists()

        scrollTo(hasContentDescription("Speed over", substring = true))
        compose.onNodeWithText("From the speed sensor, and from GPS while the sensor was not reporting.").assertDoesNotExist()
        compose.onNodeWithText("From GPS. Averaged over short intervals; gaps are pauses or missing data.").assertExists()
        scrollTo(hasContentDescription("Altitude over", substring = true))
        scrollTo(hasContentDescription("Cadence over", substring = true))
        scrollTo(hasText("3720"))
        compose.onNodeWithText("GPS and sensors").assertExists()
    }

    @Test
    fun sensorsOnlyRideExplainsTheMissingRouteAndUsesImperial() {
        val details = RideDetailsPreviewData.details(RideStatus.INTERRUPTED, TrackingMode.SENSORS_ONLY, withPoints = false)
        show(RideDetailsUiState.Ready(details, UnitSystem.IMPERIAL))
        compose.onNodeWithText("Interrupted").assertExists()
        compose.onNodeWithText("Recording stopped unexpectedly. Everything saved up to that point is kept.").assertExists()
        compose.onNode(hasContentDescription("Distance: 15.29 mi")).assertExists()
        scrollTo(hasText("No route: this ride was recorded with sensors only."))
        // The preview's sensor samples carry cadence only: no speed chart, no invented one.
        compose.onNode(hasContentDescription("Speed over", substring = true)).assertDoesNotExist()
        scrollTo(hasContentDescription("Cadence over", substring = true))
    }

    @Test
    fun noDataAtAllSaysSo() {
        val details = RideDetailsPreviewData.details(withPoints = false, withSamples = false)
        show(RideDetailsUiState.Ready(details, UnitSystem.METRIC))
        scrollTo(hasText("No speed, altitude or cadence data was recorded for this ride."))
        compose.onNodeWithText("No GPS route was recorded for this ride.").assertExists()
    }

    @Test
    fun deleteAsksForConfirmation() {
        show(RideDetailsUiState.Ready(RideDetailsPreviewData.details(), UnitSystem.METRIC))
        compose.onNodeWithContentDescription("Delete ride").performClick()
        compose.onNodeWithText("Delete this ride?").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Delete this ride?").assertDoesNotExist()
        assertEquals(emptyList<String>(), calls)

        compose.onNodeWithContentDescription("Delete ride").performClick()
        compose.onNodeWithText("Delete").performClick()
        assertEquals(listOf("delete"), calls)
    }

    @Test
    fun exportAndBack() {
        val details = RideDetailsPreviewData.details()
        show(RideDetailsUiState.Ready(details, UnitSystem.METRIC))
        compose.onNodeWithContentDescription("Export this ride").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        assertEquals(listOf("export:${details.ride.id}", "back"), calls)
    }

    @Test
    fun rideStillRecordingCannotBeDeletedOrExported() {
        show(RideDetailsUiState.Ready(RideDetailsPreviewData.details(RideStatus.ACTIVE), UnitSystem.METRIC))
        compose.onNodeWithText("Recording").assertExists()
        compose.onNodeWithContentDescription("Delete ride").assertDoesNotExist()
        compose.onNodeWithContentDescription("Export this ride").assertDoesNotExist()
    }

    @Test
    fun messageIsShownThenAcknowledged() {
        compose.mainClock.autoAdvance = false
        show(RideDetailsUiState.Ready(RideDetailsPreviewData.details(), UnitSystem.METRIC, message = RideDetailsMessage.DELETE_FAILED))
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("The ride could not be deleted. Please try again.").assertExists()
        assertEquals(emptyList<String>(), calls)
        compose.mainClock.advanceTimeBy(10_000)
        compose.waitForIdle()
        assertEquals(listOf("shown"), calls)
    }

    @Test
    fun notFound() {
        show(RideDetailsUiState.NotFound)
        compose.onNodeWithText("Ride not found").assertExists()
    }
}
