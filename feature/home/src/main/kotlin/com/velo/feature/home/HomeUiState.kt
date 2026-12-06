package com.velo.feature.home

import com.velo.core.model.DayPeriod
import com.velo.core.model.UnitSystem
import java.time.LocalDate

/**
 * Home dashboard state. Ride-derived values (today's distance, weekly chart,
 * recent rides) are added once ride persistence exists (Milestone 2/5); until
 * then the dashboard shows empty states rather than placeholder numbers.
 */
sealed interface HomeUiState {
    data object Loading : HomeUiState

    data class Ready(
        val dayPeriod: DayPeriod,
        val date: LocalDate,
        val unitSystem: UnitSystem,
        val dailyGoalMeters: Double,
    ) : HomeUiState
}
