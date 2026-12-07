package com.velo.core.model

/**
 * User preferences persisted in DataStore. Distances are stored in metres.
 */
data class UserPreferences(
    val theme: ThemePreference = ThemePreference.SYSTEM,
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val dailyGoalMeters: Double = DEFAULT_DAILY_GOAL_METERS,
    val weeklyGoalMeters: Double = DEFAULT_WEEKLY_GOAL_METERS,
    val keepScreenAwakeDuringRide: Boolean = true,
    /** Pure black / white ride dashboard for reading in bright sunlight. */
    val highContrastRide: Boolean = false,
    val preferredTrackingMode: TrackingMode = TrackingMode.GPS_ONLY,
) {
    companion object {
        const val DEFAULT_DAILY_GOAL_METERS = 20_000.0
        const val DEFAULT_WEEKLY_GOAL_METERS = 100_000.0
    }
}
