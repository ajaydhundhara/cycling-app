package com.velo.core.datastore

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

/**
 * DataStore keys. Enum values are stored by name; never rename an enum constant
 * without a migration, otherwise the stored value falls back to the default.
 */
internal object PreferenceKeys {
    val THEME = stringPreferencesKey("theme")
    val UNIT_SYSTEM = stringPreferencesKey("unit_system")
    val DAILY_GOAL_METERS = doublePreferencesKey("daily_goal_meters")
    val WEEKLY_GOAL_METERS = doublePreferencesKey("weekly_goal_meters")
    val KEEP_SCREEN_AWAKE = booleanPreferencesKey("keep_screen_awake_during_ride")
    val HIGH_CONTRAST_RIDE = booleanPreferencesKey("high_contrast_ride")
    val PREFERRED_TRACKING_MODE = stringPreferencesKey("preferred_tracking_mode")
}
