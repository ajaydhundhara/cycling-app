package com.velo.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.velo.core.model.DayPeriod
import com.velo.domain.usecase.HomeSummary
import com.velo.domain.usecase.ObserveHomeSummaryUseCase
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Home dashboard from saved rides. The local calendar (date, zone, week start) comes from
 * [ObserveHomeSummaryUseCase], so the greeting, "today" and the week chart follow midnight and
 * time-zone changes.
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    observeUserPreferences: ObserveUserPreferencesUseCase,
    observeHomeSummary: ObserveHomeSummaryUseCase,
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(observeUserPreferences(), observeHomeSummary()) { prefs, summary ->
        summary.toUiState(prefs.unitSystem, prefs.dailyGoalMeters)
    }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState.Loading)
}

internal fun HomeSummary.toUiState(unitSystem: com.velo.core.model.UnitSystem, dailyGoalMeters: Double) = HomeUiState.Ready(
    dayPeriod = DayPeriod.of(calendar.now.toLocalTime()),
    date = calendar.today,
    unitSystem = unitSystem,
    dailyGoalMeters = dailyGoalMeters,
    today = today?.let { TodayStats(it.distanceMeters, it.movingDurationMillis, it.averageSpeedMps, it.rideCount) },
    weeklyDistance = week.map { DayDistance(it.date.dayOfWeek, it.totals.distanceMeters, it.isToday) },
    recentRides = recentRides.map {
        RecentRide(
            id = it.id.toString(),
            startedAt = it.startedAt,
            distanceMeters = it.totalDistanceMeters,
            movingDurationMillis = it.movingDurationMillis,
            averageSpeedMps = if (it.movingDurationMillis > 0) it.totalDistanceMeters / (it.movingDurationMillis / 1_000.0) else null,
            trackingMode = it.trackingMode,
        )
    },
)
