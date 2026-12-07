package com.velo.app

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasScrollAction
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * End-to-end navigation through the real Hilt graph (real DataStore in the
 * Robolectric sandbox). Verifies all five top-level destinations and the
 * Profile -> Settings flow.
 */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class)
class NavigationTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Before
    fun setUp() {
        hiltRule.inject()
        // Content is set only after preferences load from DataStore (no theme flash); wait for it.
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Home") and androidx.compose.ui.test.isSelectable()).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun tab(label: String) = compose.onNode(hasText(label) and androidx.compose.ui.test.isSelectable())

    private fun isSelected(text: String): Boolean =
        compose.onAllNodes(hasText(text) and androidx.compose.ui.test.isSelected()).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun startsOnHomeWithEmptyState() {
        tab("Home").assertIsSelected()
        compose.onNodeWithText("No rides yet").assertExists()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Daily goal"))
        compose.onNodeWithText("Daily goal").assertExists()
    }

    @Test
    fun bottomNavigationReachesAllTopLevelDestinations() {
        tab("Ride").performClick()
        compose.onNodeWithText("Prepare ride").assertExists()
        tab("Ride").assertIsSelected()

        tab("History").performClick()
        compose.onNodeWithText("No rides yet").assertExists()
        tab("History").assertIsSelected()

        tab("Progress").performClick()
        compose.onNodeWithText("Nothing to analyse yet").assertExists()

        tab("Profile").performClick()
        compose.onNodeWithText("Your data stays on this device. No account needed.").assertExists()

        tab("Home").performClick()
        compose.onNodeWithText("No rides yet").assertExists()
    }

    @Test
    fun startCyclingOpensRidePreparation() {
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Start cycling"))
        compose.onNodeWithText("Start cycling").performClick()
        compose.onNodeWithText("Prepare ride").assertExists()
        tab("Ride").assertIsSelected()
    }

    @Test
    fun profileOpensSettingsAndThemeCanBeChanged() {
        tab("Profile").performClick()
        compose.onNodeWithText("Theme, units, goals and ride options").performClick()
        compose.onNodeWithText("Appearance".uppercase()).assertExists()
        // Settings is a detail screen of Profile: the Profile tab stays highlighted.
        tab("Profile").assertIsSelected()
        tab("Home").assertIsNotSelected()
        // Preference writes go through DataStore asynchronously; wait for the UI to reflect them.
        compose.onNodeWithText("Dark").performClick()
        compose.waitUntil(5_000) { isSelected("Dark") }
        compose.onNodeWithText("Miles").performClick()
        compose.waitUntil(5_000) { isSelected("Miles") }
        compose.onNodeWithText("Dark").assertIsSelected()
        compose.onNodeWithText("Miles").assertIsSelected()
    }
}
