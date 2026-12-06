package com.velo.feature.ridehistory

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.velo.core.designsystem.theme.VeloTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RideHistoryScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun showsEmptyStateWithoutRides() {
        compose.setContent { VeloTheme { RideHistoryScreen() } }
        compose.onNodeWithText("History").assertExists()
        compose.onNodeWithText("Ride history is coming").assertExists()
    }
}
