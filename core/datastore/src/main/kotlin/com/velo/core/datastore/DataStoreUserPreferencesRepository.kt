package com.velo.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.velo.core.model.ThemePreference
import com.velo.core.model.TrackingMode
import com.velo.core.model.UnitSystem
import com.velo.core.model.UserPreferences
import com.velo.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject

class DataStoreUserPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : UserPreferencesRepository {

    override val userPreferences: Flow<UserPreferences> = dataStore.data
        .catch { error ->
            // A read failure must not crash the app; fall back to defaults.
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map(::toUserPreferences)

    override suspend fun setTheme(theme: ThemePreference) {
        dataStore.edit { it[PreferenceKeys.THEME] = theme.name }
    }

    override suspend fun setUnitSystem(unitSystem: UnitSystem) {
        dataStore.edit { it[PreferenceKeys.UNIT_SYSTEM] = unitSystem.name }
    }

    override suspend fun setDailyGoalMeters(meters: Double) {
        require(meters > 0 && meters.isFinite()) { "Goal must be a positive finite distance" }
        dataStore.edit { it[PreferenceKeys.DAILY_GOAL_METERS] = meters }
    }

    override suspend fun setWeeklyGoalMeters(meters: Double) {
        require(meters > 0 && meters.isFinite()) { "Goal must be a positive finite distance" }
        dataStore.edit { it[PreferenceKeys.WEEKLY_GOAL_METERS] = meters }
    }

    override suspend fun setKeepScreenAwakeDuringRide(enabled: Boolean) {
        dataStore.edit { it[PreferenceKeys.KEEP_SCREEN_AWAKE] = enabled }
    }

    override suspend fun setHighContrastRide(enabled: Boolean) {
        dataStore.edit { it[PreferenceKeys.HIGH_CONTRAST_RIDE] = enabled }
    }

    override suspend fun setPreferredTrackingMode(mode: TrackingMode) {
        dataStore.edit { it[PreferenceKeys.PREFERRED_TRACKING_MODE] = mode.name }
    }

    private fun toUserPreferences(prefs: Preferences): UserPreferences {
        val defaults = UserPreferences()
        return UserPreferences(
            theme = prefs[PreferenceKeys.THEME].toEnumOr(defaults.theme),
            unitSystem = prefs[PreferenceKeys.UNIT_SYSTEM].toEnumOr(defaults.unitSystem),
            dailyGoalMeters = prefs[PreferenceKeys.DAILY_GOAL_METERS]?.takeIf { it > 0 } ?: defaults.dailyGoalMeters,
            weeklyGoalMeters = prefs[PreferenceKeys.WEEKLY_GOAL_METERS]?.takeIf { it > 0 } ?: defaults.weeklyGoalMeters,
            keepScreenAwakeDuringRide = prefs[PreferenceKeys.KEEP_SCREEN_AWAKE] ?: defaults.keepScreenAwakeDuringRide,
            highContrastRide = prefs[PreferenceKeys.HIGH_CONTRAST_RIDE] ?: defaults.highContrastRide,
            preferredTrackingMode = prefs[PreferenceKeys.PREFERRED_TRACKING_MODE].toEnumOr(defaults.preferredTrackingMode),
        )
    }

    private inline fun <reified T : Enum<T>> String?.toEnumOr(default: T): T =
        this?.let { stored -> enumValues<T>().firstOrNull { it.name == stored } } ?: default
}
