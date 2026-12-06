package com.velo.feature.home

import com.velo.core.model.DayPeriod
import com.velo.core.model.TrackingMode
import com.velo.core.model.UnitSystem
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

/** Totals for today, in SI units. Only present when at least one ride exists today. */
data class TodayStats(
    val distanceMeters: Double,
    val movingDurationMillis: Long,
    /** Weighted (distance ÷ moving time); null without moving time. */
    val averageSpeedMps: Double?,
    val rideCount: Int,
)

data class DayDistance(val day: DayOfWeek, val distanceMeters: Double, val isToday: Boolean)

data class RecentRide(
    val id: String,
    val startedAt: Instant,
    val distanceMeters: Double,
    val movingDurationMillis: Long,
    val averageSpeedMps: Double?,
    val trackingMode: TrackingMode,
)

/**
 * Home dashboard state. Ride-derived fields come from saved rides (completed and interrupted);
 * without rides they stay empty and the screen renders empty states. Sample values are used
 * only in previews and tests.
 */
sealed interface HomeUiState {
    data object Loading : HomeUiState

    data class Ready(
        val dayPeriod: DayPeriod,
        val date: LocalDate,
        val unitSystem: UnitSystem,
        val dailyGoalMeters: Double,
        val today: TodayStats? = null,
        val weeklyDistance: List<DayDistance> = emptyList(),
        val recentRides: List<RecentRide> = emptyList(),
    ) : HomeUiState {
        /** Raw ratio; may exceed 1 when the goal is surpassed. */
        val dailyGoalProgress: Float
            get() = if (dailyGoalMeters <= 0) 0f else ((today?.distanceMeters ?: 0.0) / dailyGoalMeters).toFloat()

        val hasWeeklyData: Boolean get() = weeklyDistance.any { it.distanceMeters > 0 }
    }
}
