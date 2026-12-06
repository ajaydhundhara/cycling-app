package com.velo.core.designsystem

import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.velo.core.designsystem.component.GoalProgress
import com.velo.core.designsystem.component.MetricTile
import com.velo.core.designsystem.component.SettingsSwitchRow
import com.velo.core.designsystem.theme.VeloTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ComponentsTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun metricTileExposesSingleAccessibleDescription() {
        compose.setContent { VeloTheme { MetricTile(label = "Distance", value = "12.40", unit = "km") } }
        compose.onNodeWithContentDescription("Distance: 12.40 km").assertExists()
    }

    @Test
    fun goalProgressReportsTruePercentageBeyondGoal() {
        compose.setContent { VeloTheme { GoalProgress(label = "Daily goal", progress = 1.25f, detail = "25 of 20 km") } }
        compose.onNodeWithText("125%").assertExists()
    }

    @Test
    fun switchRowTogglesWhenRowClicked() {
        compose.setContent {
            VeloTheme {
                var checked by remember { mutableStateOf(false) }
                SettingsSwitchRow(title = "Keep screen awake", checked = checked, onCheckedChange = { checked = it })
            }
        }
        compose.onNodeWithText("Keep screen awake").assertExists()
        val row = compose.onNode(androidx.compose.ui.test.isToggleable())
        row.assertIsOff()
        row.performClick()
        row.assertIsOn()
    }
}
