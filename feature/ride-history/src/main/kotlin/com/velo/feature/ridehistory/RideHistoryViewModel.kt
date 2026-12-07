package com.velo.feature.ridehistory

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.velo.core.model.UnitSystem
import com.velo.domain.usecase.HistoryFilter
import com.velo.domain.usecase.ObserveRideHistoryUseCase
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import com.velo.domain.usecase.RideHistory
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

sealed interface RideHistoryUiState {
    data object Loading : RideHistoryUiState

    data class Ready(val history: RideHistory, val unitSystem: UnitSystem) : RideHistoryUiState
}

@HiltViewModel
class RideHistoryViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    observeHistory: ObserveRideHistoryUseCase,
    observePreferences: ObserveUserPreferencesUseCase,
) : ViewModel() {

    // The filter survives process death; a custom range is stored as epoch days.
    private val filter = combine(
        savedState.getStateFlow(KEY_FILTER, FILTER_7_DAYS),
        savedState.getStateFlow(KEY_FIRST, 0L),
        savedState.getStateFlow(KEY_LAST, 0L),
    ) { kind, first, last ->
        when (kind) {
            FILTER_30_DAYS -> HistoryFilter.Last30Days
            FILTER_ALL -> HistoryFilter.All
            FILTER_CUSTOM -> HistoryFilter.Custom(LocalDate.ofEpochDay(first), LocalDate.ofEpochDay(last))
            else -> HistoryFilter.Last7Days
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<RideHistoryUiState> = combine(
        filter.flatMapLatest { observeHistory(it) },
        observePreferences().map { it.unitSystem },
    ) { history, units -> RideHistoryUiState.Ready(history, units) as RideHistoryUiState }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RideHistoryUiState.Loading)

    fun selectFilter(filter: HistoryFilter) {
        when (filter) {
            HistoryFilter.Last7Days -> savedState[KEY_FILTER] = FILTER_7_DAYS
            HistoryFilter.Last30Days -> savedState[KEY_FILTER] = FILTER_30_DAYS
            HistoryFilter.All -> savedState[KEY_FILTER] = FILTER_ALL
            is HistoryFilter.Custom -> {
                val (first, last) = if (filter.last < filter.first) filter.last to filter.first else filter.first to filter.last
                savedState[KEY_FIRST] = first.toEpochDay()
                savedState[KEY_LAST] = last.toEpochDay()
                savedState[KEY_FILTER] = FILTER_CUSTOM
            }
        }
    }

    private companion object {
        const val KEY_FILTER = "history_filter"
        const val KEY_FIRST = "history_first"
        const val KEY_LAST = "history_last"
        const val FILTER_7_DAYS = "7d"
        const val FILTER_30_DAYS = "30d"
        const val FILTER_ALL = "all"
        const val FILTER_CUSTOM = "custom"
    }
}
