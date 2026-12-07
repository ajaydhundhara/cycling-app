package com.velo.app

import android.Manifest
import android.app.Application
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.velo.core.location.di.LocationModule
import com.velo.core.model.RideStatus
import com.velo.core.model.TrackingStatus
import com.velo.domain.repository.MonotonicClock
import com.velo.domain.repository.RideRepository
import com.velo.domain.repository.location.LocationProvider
import com.velo.domain.repository.tracking.RideSessionController
import com.velo.service.ridetracking.RideTrackingService
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.android.testing.UninstallModules
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import javax.inject.Inject

/** End to end through the real UI, engine and database, with a scripted GPS source. */
@HiltAndroidTest
@UninstallModules(LocationModule::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, qualifiers = "en-rUS")
class LiveRideFlowTest {
    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val location = grantedLocation()

    @BindValue @JvmField
    val locationProvider: LocationProvider = location

    @BindValue @JvmField
    val monotonicClock: MonotonicClock = MonotonicClock { System.nanoTime() }

    @Inject lateinit var controller: RideSessionController
    @Inject lateinit var rides: RideRepository

    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Before
    fun setUp() {
        hiltRule.inject()
        // Answered "allow" beforehand: Robolectric cannot answer the system dialog.
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Home") and isSelectable()).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitForText(text: String) = compose.waitUntil(10_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    /** Buttons are disabled while the previous command (including its database write) completes. */
    private fun waitForEnabledButton(text: String) = compose.waitUntil(10_000) {
        compose.onAllNodes(hasText(text) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
    }

    /** Ride Setup is a lazy list: off-screen items are not composed until scrolled to. */
    private fun scrollUntilShown(text: String) = compose.waitUntil(10_000) {
        runCatching { compose.onNode(hasScrollAction()).performScrollToNode(hasText(text)) }.isSuccess
    }

    private fun startRideFromRideSetup() {
        compose.onNode(hasText("Ride") and isSelectable()).performClick()
        waitForText("Prepare ride")
        scrollUntilShown("GPS · Ready")
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Start ride"))
        compose.onNodeWithText("Start ride").performClick()
        waitForText("Current speed")
    }

    @Test
    fun startingFromRideSetupOpensTheDashboardAndStartsTheService() {
        startRideFromRideSetup()
        compose.onNodeWithText("Recording ride").assertDoesNotExist() // active bar hidden on the dashboard
        assertEquals(TrackingStatus.ACTIVE, controller.liveState.value.status)
        assertEquals(RideTrackingService.ACTION_SHOW, shadowOf(app).nextStartedService?.action)
    }

    @Test
    fun leavingTheDashboardShowsTheActiveRideBarWhichLeadsBack() {
        startRideFromRideSetup()
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        scrollUntilShown("Open current ride") // Ride Setup is still scrolled down to its buttons
        compose.onNodeWithText("Open").performClick()
        waitForText("Current speed")
    }

    @Test
    fun activityRecreationKeepsTheDashboardAndTheRide() {
        startRideFromRideSetup()
        val rideId = controller.liveState.value.rideId
        compose.activityRule.scenario.recreate()
        waitForText("Current speed")
        compose.onNodeWithText("Pause").assertExists()
        assertEquals(rideId, controller.liveState.value.rideId)
        assertEquals(TrackingStatus.ACTIVE, controller.liveState.value.status)
    }

    @Test
    fun pauseResumeAndFinishFromTheDashboardSaveTheRide() {
        startRideFromRideSetup()
        val rideId = controller.liveState.value.rideId!!
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Pause"))
        compose.onNodeWithText("Pause").performClick()
        waitForEnabledButton("Resume")
        assertEquals(TrackingStatus.PAUSED, controller.liveState.value.status)
        compose.onNodeWithText("Resume").performClick()
        waitForEnabledButton("Pause")
        assertEquals(TrackingStatus.ACTIVE, controller.liveState.value.status)

        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Finish ride"))
        waitForEnabledButton("Finish ride")
        compose.onNodeWithText("Finish ride").performClick()
        compose.onNodeWithText("Finish").performClick()
        waitForText("Ride saved")
        assertEquals(RideStatus.COMPLETED, runBlocking { rides.getRide(rideId) }!!.status)

        compose.onNodeWithText("Done").performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Home") and androidx.compose.ui.test.isSelected()).fetchSemanticsNodes().isNotEmpty() }

        // The saved ride is counted on Home (today) and in Progress, read back from Room.
        compose.waitUntil(10_000) { compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Rides: 1")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText("Progress") and isSelectable()).performClick()
        waitForText("This week")
        compose.onNodeWithText("Nothing to analyse yet").assertDoesNotExist()
    }

    @Test
    fun finishedRideOpensItsDetailsOnTopOfHistoryAndCanBeDeleted() {
        startRideFromRideSetup()
        val rideId = controller.liveState.value.rideId!!
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Finish ride"))
        waitForEnabledButton("Finish ride")
        compose.onNodeWithText("Finish ride").performClick()
        compose.onNodeWithText("Finish").performClick()
        waitForText("Ride saved")

        compose.onNode(hasScrollAction()).performScrollToNode(hasText("View ride details"))
        compose.onNodeWithText("View ride details").performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Delete ride")).fetchSemanticsNodes().isNotEmpty() }

        // Back lands on the History list, which shows the ride read back from Room.
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        waitForText("1 ride")
        compose.onNode(androidx.compose.ui.test.hasContentDescription("Ride on", substring = true)).performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Delete ride")).fetchSemanticsNodes().isNotEmpty() }

        compose.onNode(androidx.compose.ui.test.hasContentDescription("Delete ride")).performClick()
        compose.onNodeWithText("Delete this ride?").assertExists()
        compose.onNodeWithText("Delete").performClick()
        waitForText("No rides yet")
        assertEquals(null, runBlocking { rides.getRide(rideId) })
    }

    @Test
    fun deniedLocationKeepsStartDisabled() {
        location.availabilityState.value = location.availabilityState.value.copy(permission = com.velo.core.model.LocationPermission.DENIED)
        compose.onNode(hasText("Ride") and isSelectable()).performClick()
        waitForText("Prepare ride")
        scrollUntilShown("Allow location")
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Start ride"))
        compose.onNodeWithText("Start ride").assertIsNotEnabled()
        assertEquals(TrackingStatus.IDLE, controller.liveState.value.status)
    }
}
