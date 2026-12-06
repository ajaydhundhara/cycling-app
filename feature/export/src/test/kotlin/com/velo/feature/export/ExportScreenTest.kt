package com.velo.feature.export

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.velo.core.designsystem.theme.VeloTheme
import com.velo.core.model.RideSession
import com.velo.core.model.RideStatus
import com.velo.core.model.TrackingMode
import com.velo.domain.usecase.ExportBlocker
import com.velo.domain.usecase.ExportFormat
import com.velo.domain.usecase.ExportPlan
import com.velo.domain.usecase.ExportScope
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class ExportScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<String>()
    private val actions = ExportActions(
        onSelectFormat = { events += "format:$it" },
        onSelectScope = { events += "scope:$it" },
        onSelectRide = { events += "ride" },
        onExport = { events += "export" },
    )

    private fun ride(points: Int, status: RideStatus = RideStatus.COMPLETED) =
        RideSession.start(UUID.randomUUID(), Instant.parse("2026-06-01T07:30:00Z"), TrackingMode.GPS_ONLY)
            .copy(status = status, totalDistanceMeters = 12_340.0, gpsPointCount = points)

    private fun plan(rides: List<RideSession>, format: ExportFormat = ExportFormat.GPX, blocker: ExportBlocker? = null) =
        ExportPlan(ExportScope.AllRides, format, rides, ZoneId.of("UTC"), "velo-rides-all-20260610.gpx", blocker)

    private fun show(state: ExportUiState) = compose.setContent { VeloTheme { ExportScreen(state, actions) } }

    private fun scrollTo(text: String, substring: Boolean = false) =
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(text, substring = substring))

    @Test
    fun planSummaryAndExportButton() {
        val rides = listOf(ride(1_200), ride(0))
        show(ExportUiState(rides = rides, plan = plan(rides)))
        scrollTo("1 ride · 1200 GPS points")
        compose.onNodeWithText("1 ride · 1200 GPS points").assertExists()
        compose.onNodeWithText("1 ride has no GPS route (sensor-only) and is left out.").assertExists()
        compose.onNodeWithText("File: velo-rides-all-20260610.gpx").assertExists()
        scrollTo("Export")
        compose.onNodeWithText("Export").assertIsEnabled().performClick()
        assertEquals(listOf("export"), events)
    }

    @Test
    fun blockedPlanExplainsAndDisablesExport() {
        val rides = listOf(ride(0))
        show(ExportUiState(rides = rides, plan = plan(rides, blocker = ExportBlocker.NO_ROUTE)))
        scrollTo("These rides were recorded with sensors only", substring = true)
        compose.onNodeWithText("These rides were recorded with sensors only", substring = true).assertExists()
        scrollTo("Export")
        compose.onNodeWithText("Export").assertIsNotEnabled()
    }

    @Test
    fun formatAndScopeChoicesAreReported() {
        show(ExportUiState())
        compose.onNodeWithText("Ride summary (CSV)").performClick()
        scrollTo("Date range")
        compose.onNodeWithText("Date range").performClick()
        assertEquals(listOf("format:RIDE_SUMMARY_CSV", "scope:DATE_RANGE"), events)
        scrollTo("Export")
        compose.onNodeWithText("Export").assertIsNotEnabled()
    }

    @Test
    fun singleRideScopeListsRidesWithTheirNotes() {
        val interrupted = ride(0, RideStatus.INTERRUPTED)
        show(ExportUiState(selection = ExportSelection(scopeType = ScopeType.SINGLE_RIDE), rides = listOf(interrupted)))
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("interrupted · no GPS route"))
        compose.onNodeWithText("interrupted · no GPS route").performClick()
        assertEquals(listOf("ride"), events)
    }
}
