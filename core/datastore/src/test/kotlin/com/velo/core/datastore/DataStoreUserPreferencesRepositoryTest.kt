package com.velo.core.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.velo.core.model.ThemePreference
import com.velo.core.model.TrackingMode
import com.velo.core.model.UnitSystem
import com.velo.core.model.UserPreferences
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class DataStoreUserPreferencesRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun TestScope.newDataStore() = PreferenceDataStoreFactory.create(
        scope = backgroundScope,
        produceFile = { tmp.newFile("prefs_${System.nanoTime()}.preferences_pb").also { it.delete() } },
    )

    @Test
    fun `empty store yields defaults`() = runTest(UnconfinedTestDispatcher()) {
        val repo = DataStoreUserPreferencesRepository(newDataStore())
        assertEquals(UserPreferences(), repo.userPreferences.first())
    }

    @Test
    fun `values are persisted and read back`() = runTest(UnconfinedTestDispatcher()) {
        val repo = DataStoreUserPreferencesRepository(newDataStore())
        repo.setTheme(ThemePreference.DARK)
        repo.setUnitSystem(UnitSystem.IMPERIAL)
        repo.setDailyGoalMeters(30_000.0)
        repo.setWeeklyGoalMeters(150_000.0)
        repo.setKeepScreenAwakeDuringRide(false)
        repo.setHighContrastRide(true)
        repo.setPreferredTrackingMode(TrackingMode.HYBRID)

        assertEquals(
            UserPreferences(
                theme = ThemePreference.DARK,
                unitSystem = UnitSystem.IMPERIAL,
                dailyGoalMeters = 30_000.0,
                weeklyGoalMeters = 150_000.0,
                keepScreenAwakeDuringRide = false,
                highContrastRide = true,
                preferredTrackingMode = TrackingMode.HYBRID,
            ),
            repo.userPreferences.first(),
        )
    }

    @Test
    fun `unknown enum value falls back to default`() = runTest(UnconfinedTestDispatcher()) {
        val store = newDataStore()
        store.edit { it[stringPreferencesKey("theme")] = "SEPIA" }
        val repo = DataStoreUserPreferencesRepository(store)
        assertEquals(ThemePreference.SYSTEM, repo.userPreferences.first().theme)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `non positive goal is rejected`() = runTest(UnconfinedTestDispatcher()) {
        DataStoreUserPreferencesRepository(newDataStore()).setDailyGoalMeters(0.0)
    }
}
