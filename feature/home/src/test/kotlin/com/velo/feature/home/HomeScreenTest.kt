package com.velo.feature.home

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.velo.core.designsystem.theme.VeloTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class HomeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var startClicks = 0
    private var goalClicks = 0
    private val openedRides = mutableListOf<String>()

    private fun show(state: HomeUiState) = compose.setContent {
        VeloTheme {
            HomeScreen(
                uiState = state,
                onStartRide = { startClicks++ },
                onEditGoals = { goalClicks++ },
                onOpenRide = { openedRides += it },
            )
        }
    }

    private fun scrollTo(matcher: androidx.compose.ui.test.SemanticsMatcher) =
        compose.onNode(hasScrollAction()).performScrollToNode(matcher)

    @Test
    fun newUserSeesEmptyStatesAndNoMetrics() {
        show(HomePreviewData.newUser)
        compose.onNodeWithText("Good evening").assertExists()
        compose.onNodeWithText("No rides yet").assertExists()
        scrollTo(hasText("20"))
        compose.onNodeWithText("20").assertExists() // daily goal target
        compose.onNodeWithContentDescription("Distance", substring = true).assertDoesNotExist()
    }

    @Test
    fun ridesShowTodayMetricsGoalProgressAndChart() {
        show(HomePreviewData.withRides)
        compose.onNodeWithContentDescription("Distance: 14.62 km").assertExists()
        compose.onNodeWithContentDescription("Moving time: 45:00").assertExists()
        scrollTo(hasText("73%"))
        compose.onNodeWithText("73%").assertExists() // 14.62 / 20 km
        scrollTo(hasContentDescription("Distance per day this week"))
        compose.onNodeWithContentDescription("Distance per day this week").assertExists()
    }

    @Test
    fun selectingRideReportsItsId() {
        show(HomePreviewData.withRides)
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Jun 3", substring = true))
        compose.onNodeWithText("Jun 3", substring = true).performClick()
        assertEquals(listOf("b"), openedRides)
    }

    @Test
    fun startAndGoalActionsAreWired() {
        show(HomePreviewData.newUser)
        scrollTo(hasText("Edit"))
        compose.onNodeWithText("Edit").performClick()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Start cycling"))
        compose.onNodeWithText("Start cycling").performClick()
        assertEquals(1, goalClicks)
        assertTrue(startClicks == 1)
    }
}
