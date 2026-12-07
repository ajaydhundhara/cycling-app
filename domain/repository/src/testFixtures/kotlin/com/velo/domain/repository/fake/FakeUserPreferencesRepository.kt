package com.velo.domain.repository.fake

import com.velo.core.model.ThemePreference
import com.velo.core.model.TrackingMode
import com.velo.core.model.UnitSystem
import com.velo.core.model.UserPreferences
import com.velo.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** In-memory [UserPreferencesRepository] for tests. */
class FakeUserPreferencesRepository(initial: UserPreferences = UserPreferences()) : UserPreferencesRepository {
    val state = MutableStateFlow(initial)
    override val userPreferences = state

    override suspend fun setTheme(theme: ThemePreference) = state.update { it.copy(theme = theme) }
    override suspend fun setUnitSystem(unitSystem: UnitSystem) = state.update { it.copy(unitSystem = unitSystem) }
    override suspend fun setDailyGoalMeters(meters: Double) = state.update { it.copy(dailyGoalMeters = meters) }
    override suspend fun setWeeklyGoalMeters(meters: Double) = state.update { it.copy(weeklyGoalMeters = meters) }
    override suspend fun setKeepScreenAwakeDuringRide(enabled: Boolean) =
        state.update { it.copy(keepScreenAwakeDuringRide = enabled) }
    override suspend fun setHighContrastRide(enabled: Boolean) = state.update { it.copy(highContrastRide = enabled) }
    override suspend fun setPreferredTrackingMode(mode: TrackingMode) =
        state.update { it.copy(preferredTrackingMode = mode) }
}
