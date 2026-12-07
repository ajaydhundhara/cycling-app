package com.velo.domain.repository

import com.velo.core.model.ThemePreference
import com.velo.core.model.TrackingMode
import com.velo.core.model.UnitSystem
import com.velo.core.model.UserPreferences
import kotlinx.coroutines.flow.Flow

/** Source of truth for user preferences (implemented with DataStore). */
interface UserPreferencesRepository {
    val userPreferences: Flow<UserPreferences>

    suspend fun setTheme(theme: ThemePreference)
    suspend fun setUnitSystem(unitSystem: UnitSystem)
    suspend fun setDailyGoalMeters(meters: Double)
    suspend fun setWeeklyGoalMeters(meters: Double)
    suspend fun setKeepScreenAwakeDuringRide(enabled: Boolean)
    suspend fun setHighContrastRide(enabled: Boolean)
    suspend fun setPreferredTrackingMode(mode: TrackingMode)
}
