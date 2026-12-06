package com.velo.feature.ridesetup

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

    private fun show(readiness: GpsReadiness, wheel: Int? = 2105) = compose.setContent {
        VeloTheme {
            RideSetupScreen(
                uiState = RideSetupUiState(TrackingMode.GPS_ONLY, readiness, wheel),
                onSelectMode = {},
                onGpsAction = { actions += it },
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
    fun readyShowsNoActionAndStartStaysDisabled() {
        show(GpsReadiness.READY)
        scrollToText("GPS · Ready")
        compose.onNodeWithText("Allow location").assertDoesNotExist()
        compose.onNodeWithText("Turn on location").assertDoesNotExist()
        scrollToText("Start ride")
        compose.onNodeWithText("Start ride").assertIsNotEnabled()
    }

    @Test
    fun wheelCircumferenceIsShownFromSettings() {
        show(GpsReadiness.READY, wheel = 2096)
        scrollToText("2096 mm")
        compose.onNodeWithText("2096 mm").assertExists()
    }
}
