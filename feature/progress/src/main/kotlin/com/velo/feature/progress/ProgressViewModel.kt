package com.velo.feature.progress

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.velo.core.model.UnitSystem
import com.velo.domain.analytics.AnalyticsPeriod
import com.velo.domain.analytics.ProgressReport
import com.velo.domain.usecase.ObserveProgressUseCase
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

sealed interface ProgressUiState {
    data object Loading : ProgressUiState

    data class Ready(
        val period: AnalyticsPeriod,
        val unitSystem: UnitSystem,
        val report: ProgressReport,
    ) : ProgressUiState
}

@HiltViewModel
class ProgressViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    observeProgress: ObserveProgressUseCase,
    observePreferences: ObserveUserPreferencesUseCase,
) : ViewModel() {

    private val period = savedState.getStateFlow(KEY_PERIOD, AnalyticsPeriod.WEEK.name)
        .map { AnalyticsPeriod.valueOf(it) }

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<ProgressUiState> = combine(
        period.flatMapLatest { p -> observeProgress(p).map { p to it } },
        observePreferences().map { it.unitSystem },
    ) { (p, report), units -> ProgressUiState.Ready(p, units, report) as ProgressUiState }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgressUiState.Loading)

    fun selectPeriod(period: AnalyticsPeriod) {
        savedState[KEY_PERIOD] = period.name
    }

    private companion object {
        const val KEY_PERIOD = "period"
    }
}
