package com.velo.feature.export

import androidx.lifecycle.SavedStateHandle
import com.velo.core.common.testing.MainDispatcherRule
import com.velo.core.model.CalendarContext
import com.velo.core.model.MeasurementSource
import com.velo.core.model.RideSession
import com.velo.core.model.RideStatus
import com.velo.core.model.RideTrackPoint
import com.velo.core.model.TrackingMode
import com.velo.domain.repository.fake.FakeCalendarSource
import com.velo.domain.repository.fake.FakeExportDocumentSink
import com.velo.domain.repository.fake.FakeRideRepository
import com.velo.domain.repository.fake.FakeUserPreferencesRepository
import com.velo.domain.usecase.ExportBlocker
import com.velo.domain.usecase.ExportFormat
import com.velo.domain.usecase.ExportRidesUseCase
import com.velo.domain.usecase.ObserveExportableRidesUseCase
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import com.velo.domain.usecase.PlanExportUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class ExportViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val repo = FakeRideRepository()
    private val sink = FakeExportDocumentSink()
    private val calendar = FakeCalendarSource(CalendarContext(Instant.parse("2026-06-10T10:00:00Z").atZone(ZoneId.of("Europe/Berlin")), DayOfWeek.MONDAY))

    private fun vm(saved: SavedStateHandle = SavedStateHandle()) = ExportViewModel(
        saved,
        ObserveExportableRidesUseCase(repo),
        ObserveUserPreferencesUseCase(FakeUserPreferencesRepository()),
        PlanExportUseCase(repo, calendar),
        ExportRidesUseCase(repo, sink, Clock.fixed(Instant.parse("2026-06-10T10:00:00Z"), ZoneOffset.UTC)),
    )

    private fun add(start: String, points: Int, status: RideStatus = RideStatus.COMPLETED): RideSession {
        val id = UUID.randomUUID()
        val ride = RideSession.start(id, Instant.parse(start), TrackingMode.GPS_ONLY)
            .copy(status = status, totalDistanceMeters = 5_000.0, movingDurationMillis = 600_000, gpsPointCount = points)
        repo.rides.value += (id to ride)
        repo.points.value += (id to List(points) { i ->
            RideTrackPoint(rideId = id, latitude = 52.5, longitude = 13.4, altitudeMeters = null, accuracyMeters = 4f, speedMps = 5.0,
                recordedAt = ride.startedAt.plusSeconds(i.toLong()), source = MeasurementSource.GPS, segment = 0)
        })
        return ride
    }

    @Test
    fun `plan follows the selection and export writes the chosen document`() = runTest {
        add("2026-06-01T07:30:00Z", points = 4)
        val vm = vm()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        val gpx = vm.uiState.first { it.plan != null }
        assertEquals(ExportFormat.GPX, gpx.plan!!.format)
        assertTrue(gpx.canExport)
        assertEquals("velo-rides-all-20260610.gpx", vm.documentRequest()!!.fileName)
        assertEquals("application/gpx+xml", vm.documentRequest()!!.mimeType)

        vm.selectFormat(ExportFormat.RIDE_SUMMARY_CSV)
        assertEquals("text/csv", vm.uiState.first { it.plan?.format == ExportFormat.RIDE_SUMMARY_CSV }.plan!!.format.mimeType)

        vm.onDocumentChosen("content://doc/1")
        val done = vm.uiState.first { it.message != null }
        assertEquals(ExportMessage.Done(rides = 1, rows = 1, skippedRides = 0, format = ExportFormat.RIDE_SUMMARY_CSV), done.message)
        assertFalse(done.exporting)
        assertTrue(sink.documents.getValue("content://doc/1").startsWith("ride_id,status,"))
        vm.onMessageShown()
        assertNull(vm.uiState.first { it.message == null }.message)
    }

    @Test
    fun `backing out of the picker writes nothing`() = runTest {
        add("2026-06-01T07:30:00Z", points = 4)
        val vm = vm()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        vm.uiState.first { it.plan != null }
        vm.onDocumentChosen(null)
        assertTrue(sink.documents.isEmpty())
        assertNull(vm.uiState.value.message)
    }

    @Test
    fun `incomplete scopes have no plan and sensor-only rides block GPX`() = runTest {
        val sensorOnly = add("2026-06-01T07:30:00Z", points = 0)
        val vm = vm()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        vm.selectScope(ScopeType.DATE_RANGE)
        assertNull("no dates chosen yet", vm.uiState.first { it.selection.scopeType == ScopeType.DATE_RANGE }.plan)
        assertNull(vm.documentRequest())

        vm.selectRange(LocalDate.of(2026, 6, 5), LocalDate.of(2026, 5, 30)) // reversed: normalised
        val ranged = vm.uiState.first { it.plan != null }
        assertEquals(LocalDate.of(2026, 5, 30) to LocalDate.of(2026, 6, 5), ranged.selection.range)
        assertEquals(ExportBlocker.NO_ROUTE, ranged.plan!!.blocker)

        vm.selectRide(sensorOnly.id)
        vm.selectFormat(ExportFormat.RIDE_SUMMARY_CSV)
        val single = vm.uiState.first { it.plan?.format == ExportFormat.RIDE_SUMMARY_CSV && it.selection.scopeType == ScopeType.SINGLE_RIDE }
        assertTrue(single.canExport)
    }

    @Test
    fun `a failed write is reported`() = runTest {
        add("2026-06-01T07:30:00Z", points = 4)
        sink.failOpen = "revoked"
        val vm = vm()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        vm.uiState.first { it.plan != null }
        vm.onDocumentChosen("content://doc/2")
        assertEquals(ExportMessage.Failed, vm.uiState.first { it.message != null }.message)
    }

    @Test
    fun `opened from ride details the ride is preselected`() = runTest {
        add("2026-06-01T07:30:00Z", points = 4)
        val chosen = add("2026-06-02T07:30:00Z", points = 2)
        val vm = vm(SavedStateHandle(mapOf(ExportViewModel.ARG_RIDE_ID to chosen.id.toString())))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        val state = vm.uiState.first { it.plan != null }
        assertEquals(ScopeType.SINGLE_RIDE, state.selection.scopeType)
        assertEquals(listOf(chosen.id), state.plan!!.rides.map { it.id })
        assertEquals(ScopeType.ALL, vm(SavedStateHandle(mapOf(ExportViewModel.ARG_RIDE_ID to "not-a-uuid"))).uiState.value.selection.scopeType)
    }
}
