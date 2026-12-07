package com.velo.feature.export

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.velo.core.model.RideSession
import com.velo.core.model.UnitSystem
import com.velo.domain.usecase.ExportFormat
import com.velo.domain.usecase.ExportPlan
import com.velo.domain.usecase.ExportResult
import com.velo.domain.usecase.ExportRidesUseCase
import com.velo.domain.usecase.ExportScope
import com.velo.domain.usecase.ObserveExportableRidesUseCase
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import com.velo.domain.usecase.PlanExportUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject

enum class ScopeType { ALL, DATE_RANGE, SINGLE_RIDE }

/** What the user has chosen. A date range or ride may still be missing. */
data class ExportSelection(
    val format: ExportFormat = ExportFormat.GPX,
    val scopeType: ScopeType = ScopeType.ALL,
    val range: Pair<LocalDate, LocalDate>? = null,
    val rideId: UUID? = null,
) {
    fun scope(): ExportScope? = when (scopeType) {
        ScopeType.ALL -> ExportScope.AllRides
        ScopeType.DATE_RANGE -> range?.let { ExportScope.DateRange(it.first, it.second) }
        ScopeType.SINGLE_RIDE -> rideId?.let { ExportScope.SingleRide(it) }
    }
}

sealed interface ExportMessage {
    data class Done(val rides: Int, val rows: Int, val skippedRides: Int, val format: ExportFormat) : ExportMessage
    data object Failed : ExportMessage
}

data class ExportUiState(
    val selection: ExportSelection = ExportSelection(),
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    /** Finished rides, newest first, for choosing one. */
    val rides: List<RideSession> = emptyList(),
    /** Null while a scope is incomplete (no range / ride chosen yet) or being planned. */
    val plan: ExportPlan? = null,
    val exporting: Boolean = false,
    val message: ExportMessage? = null,
) {
    val canExport: Boolean get() = !exporting && plan?.canExport == true
}

/** A request for the UI to open the system "create document" picker. */
data class DocumentRequest(val fileName: String, val mimeType: String)

@HiltViewModel
class ExportViewModel @Inject constructor(
    savedState: SavedStateHandle,
    observeRides: ObserveExportableRidesUseCase,
    observePreferences: ObserveUserPreferencesUseCase,
    private val planExport: PlanExportUseCase,
    private val exportRides: ExportRidesUseCase,
) : ViewModel() {

    // Opened from Ride Details: start with that ride selected.
    private val selection = MutableStateFlow(
        savedState.get<String>(ARG_RIDE_ID)
            ?.let { runCatching { UUID.fromString(it) }.getOrNull() }
            ?.let { ExportSelection(scopeType = ScopeType.SINGLE_RIDE, rideId = it) }
            ?: ExportSelection(),
    )
    private val progress = MutableStateFlow(Progress())

    private data class Progress(val exporting: Boolean = false, val message: ExportMessage? = null)

    private val rides = observeRides().onStart { emit(emptyList()) }

    /** Re-planned when the selection or the saved rides change (a ride may be finished or deleted meanwhile). */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val plan = combine(selection, rides) { sel, list -> sel to list.map { it.id to it.gpsPointCount } }
        .distinctUntilChanged()
        .mapLatest { (sel, _) -> sel.scope()?.let { planExport(it, sel.format) } }
        .onStart { emit(null) }

    val uiState: StateFlow<ExportUiState> = combine(
        selection,
        observePreferences().map { it.unitSystem },
        rides,
        plan,
        progress,
    ) { sel, units, list, p, prog ->
        // A plan computed for an older selection is not shown.
        val current = p?.takeIf { sel.scope() == it.scope && sel.format == it.format }
        ExportUiState(sel, units, list, current, prog.exporting, prog.message)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExportUiState())

    fun selectFormat(format: ExportFormat) = selection.update { it.copy(format = format) }
    fun selectScope(type: ScopeType) = selection.update { it.copy(scopeType = type) }
    fun selectRange(first: LocalDate, last: LocalDate) = selection.update {
        it.copy(scopeType = ScopeType.DATE_RANGE, range = if (last < first) last to first else first to last)
    }
    fun selectRide(id: UUID) = selection.update { it.copy(scopeType = ScopeType.SINGLE_RIDE, rideId = id) }

    /** The document to create for the current plan, or null when nothing can be exported. */
    fun documentRequest(): DocumentRequest? = uiState.value.takeIf { it.canExport }?.plan
        ?.let { DocumentRequest(it.suggestedFileName, it.format.mimeType) }

    /** Called with the document the user created, or null if they backed out of the picker. */
    fun onDocumentChosen(uri: String?) {
        val plan = uiState.value.plan ?: return
        if (uri == null || !plan.canExport || progress.value.exporting) return
        progress.value = Progress(exporting = true)
        viewModelScope.launch {
            val message = when (val result = exportRides(plan, uri)) {
                is ExportResult.Success -> ExportMessage.Done(result.rides, result.rows, result.skippedRides, plan.format)
                is ExportResult.Failed -> ExportMessage.Failed
            }
            progress.value = Progress(exporting = false, message = message)
        }
    }

    fun onMessageShown() = progress.update { it.copy(message = null) }

    companion object {
        /** Optional navigation argument: a ride UUID to preselect (the property of `ExportDestination`). */
        const val ARG_RIDE_ID = "rideId"
    }
}
