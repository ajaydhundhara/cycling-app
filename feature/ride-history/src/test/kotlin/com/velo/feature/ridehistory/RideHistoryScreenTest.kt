package com.velo.feature.ridehistory

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.SemanticsMatcher
import com.velo.core.designsystem.theme.VeloTheme
import com.velo.core.model.UnitSystem
import com.velo.domain.usecase.HistoryFilter
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rGB")
class RideHistoryScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val opened = mutableListOf<String>()
    private val filters = mutableListOf<HistoryFilter>()

    private fun show(state: RideHistoryUiState) = compose.setContent {
        VeloTheme { RideHistoryScreen(state, onSelectFilter = { filters += it }, onOpenRide = { opened += it }) }
    }

    private fun scrollTo(matcher: SemanticsMatcher) {
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(matcher)
    }

    @Test
    fun listsRidesByMonthWithWeightedTotalsAndOpensOne() {
        show(RideHistoryUiState.Ready(RideHistoryPreviewData.history(), UnitSystem.METRIC))
        compose.onNodeWithText("3 rides").assertExists()
        compose.onNodeWithText("June 2026").assertExists()
        // 77.6 km in 193 min: 24.1 km/h (weighted), shown in the summary.
        compose.onNode(hasContentDescription("Distance: 77.60 km")).assertExists()
        compose.onNode(hasContentDescription("Avg speed: 24.1 km/h")).assertExists()

        val first = RideHistoryPreviewData.rides.first()
        val row = hasContentDescription("Ride on Tue 9 Jun 18:00: 24.60 km, moving time 1:02:00, average speed 23.8 km/h")
        compose.onNode(row).performClick()
        assertEquals(listOf(first.id.toString()), opened)

        val interrupted = hasContentDescription("Interrupted", substring = true)
        scrollTo(interrupted)
        compose.onNode(interrupted).assertExists()
        scrollTo(hasContentDescription("GPS and sensors", substring = true))
        compose.onNodeWithText("May 2026").assertExists()
    }

    @Test
    fun filterChipsSelectAndReport() {
        show(RideHistoryUiState.Ready(RideHistoryPreviewData.history(HistoryFilter.All), UnitSystem.METRIC))
        compose.onNodeWithText("All").assertIsSelected()
        compose.onNodeWithText("30 days").performClick()
        assertEquals(listOf<HistoryFilter>(HistoryFilter.Last30Days), filters)
    }

    @Test
    fun customRangeChipShowsTheDates() {
        val custom = HistoryFilter.Custom(java.time.LocalDate.of(2026, 5, 1), java.time.LocalDate.of(2026, 5, 31))
        show(RideHistoryUiState.Ready(RideHistoryPreviewData.history(custom).copy(dates = custom.first..custom.last), UnitSystem.METRIC))
        compose.onNodeWithText("1 May 2026 – 31 May 2026").assertIsSelected()
    }

    @Test
    fun emptyStatesTellNoRidesFromNoneInPeriod() {
        show(RideHistoryUiState.Ready(RideHistoryPreviewData.history(list = emptyList()), UnitSystem.METRIC))
        compose.onNodeWithText("History").assertExists()
        compose.onNodeWithText("No rides yet").assertExists()
    }

    @Test
    fun noneInPeriodWhenOtherRidesExist() {
        show(RideHistoryUiState.Ready(RideHistoryPreviewData.history(HistoryFilter.Last7Days, emptyList()).copy(hasAnyRides = true), UnitSystem.METRIC))
        compose.onNodeWithText("No rides in this period").assertExists()
        compose.onNodeWithText("7 days").assertIsSelected()
    }

    @Test
    fun imperialUnits() {
        show(RideHistoryUiState.Ready(RideHistoryPreviewData.history(), UnitSystem.IMPERIAL))
        compose.onNode(hasContentDescription("Ride on Tue 9 Jun 18:00: 15.29 mi", substring = true)).assertExists()
    }
}
