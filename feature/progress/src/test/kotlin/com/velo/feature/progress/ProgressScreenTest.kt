package com.velo.feature.progress

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.velo.core.designsystem.theme.VeloTheme
import com.velo.domain.analytics.AnalyticsPeriod
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class ProgressScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val selected = mutableListOf<AnalyticsPeriod>()

    private fun show(state: ProgressUiState) = compose.setContent {
        VeloTheme { ProgressScreen(state, onSelectPeriod = { selected += it }) }
    }

    private fun scrollTo(matcher: androidx.compose.ui.test.SemanticsMatcher) =
        compose.onNode(hasScrollAction()).performScrollToNode(matcher)

    @Test
    fun noRidesShowsEmptyStateAndNoNumbers() {
        show(ProgressPreviewData.ready(AnalyticsPeriod.WEEK, emptyList()))
        compose.onNodeWithText("Weekly").assertIsSelected()
        compose.onNodeWithText("Nothing to analyse yet").assertExists()
        compose.onNodeWithText("Personal records").assertDoesNotExist()
    }

    @Test
    fun periodSelectionIsReported() {
        show(ProgressPreviewData.ready(AnalyticsPeriod.WEEK))
        compose.onNodeWithText("Monthly").performClick()
        assertEquals(listOf(AnalyticsPeriod.MONTH), selected)
    }

    @Test
    fun weeklySummaryUsesWeightedAverageSpeed() {
        // Current week (Mon Jun 8 – Sun Jun 14): 41 km in 100 min + 18.4 km in 45 min.
        show(ProgressPreviewData.ready(AnalyticsPeriod.WEEK))
        compose.onNodeWithText("This week").assertExists()
        compose.onNodeWithContentDescription("Distance: 59.40 km").assertExists()
        compose.onNodeWithContentDescription("Rides: 2").assertExists()
        // 59.4 km / (145/60 h) = 24.58 km/h; the mean of the two ride averages would be 24.4.
        compose.onNodeWithContentDescription("Avg speed: 24.6 km/h").assertExists()
        compose.onNodeWithText("Last week: 65.50 km").assertExists()
    }

    @Test
    fun goalsChartsAndRecordsAreShown() {
        show(ProgressPreviewData.ready(AnalyticsPeriod.DAY))
        scrollTo(hasText("Daily goal streak", substring = true))
        compose.onNodeWithText("Daily goal streak: 0 days").assertExists()
        compose.onNodeWithContentDescription("Daily goal: 92 percent", substring = true).assertExists() // 18.4 of 20 km
        scrollTo(hasContentDescription("Distance per period", substring = true))
        compose.onNodeWithContentDescription("Wed 18.4 km", substring = true).assertExists()
        compose.onNodeWithContentDescription("Distance per period: Thu 12.0 km; Fri no rides", substring = true).assertExists()
        scrollTo(hasContentDescription("Average speed per period", substring = true))
        compose.onNodeWithContentDescription("Average speed per period: Thu 24.0 km/h; Fri no rides", substring = true).assertExists()
        scrollTo(hasText("Longest ride"))
        compose.onAllNodesWithText("41.00 km").assertCountEquals(2) // longest ride and best day
        scrollTo(hasText("Longest riding streak"))
        compose.onNodeWithText("2 days").assertExists() // Jun 3–4
    }

    @Test
    fun monthlyViewExplainsThatThereIsNoMonthlyGoal() {
        show(ProgressPreviewData.ready(AnalyticsPeriod.MONTH))
        scrollTo(hasText("There is no monthly goal", substring = true))
        compose.onNodeWithText("There is no monthly goal", substring = true).assertExists()
    }
}
