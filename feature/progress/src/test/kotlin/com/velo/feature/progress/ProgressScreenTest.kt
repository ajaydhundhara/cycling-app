package com.velo.feature.progress

import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.velo.core.designsystem.theme.VeloTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProgressScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun defaultsToWeeklyAndShowsEmptyState() {
        compose.setContent { VeloTheme { ProgressScreen() } }
        compose.onNodeWithText("Weekly").assertIsSelected()
        compose.onNodeWithText("Nothing to analyse yet").assertExists()
    }

    @Test
    fun periodSelectionChanges() {
        compose.setContent { VeloTheme { ProgressScreen() } }
        compose.onNodeWithText("Monthly").performClick()
        compose.onNodeWithText("Monthly").assertIsSelected()
        compose.onNodeWithText("Weekly").assertIsNotSelected()
    }
}
