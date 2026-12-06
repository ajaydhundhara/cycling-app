package com.velo.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.velo.core.model.DayPeriod
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.LocalDateTime
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    observeUserPreferences: ObserveUserPreferencesUseCase,
    private val clock: Clock,
) : ViewModel() {

    /** Re-evaluates the greeting/date each minute so they stay correct across midnight. */
    private val now = flow {
        while (true) {
            emit(LocalDateTime.now(clock))
            delay(CLOCK_TICK_MILLIS)
        }
    }

    val uiState: StateFlow<HomeUiState> = combine(observeUserPreferences(), now) { prefs, dateTime ->
        HomeUiState.Ready(
            dayPeriod = DayPeriod.of(dateTime.toLocalTime()),
            date = dateTime.toLocalDate(),
            unitSystem = prefs.unitSystem,
            dailyGoalMeters = prefs.dailyGoalMeters,
        )
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState.Loading)

    private companion object {
        const val CLOCK_TICK_MILLIS = 60_000L
    }
}
