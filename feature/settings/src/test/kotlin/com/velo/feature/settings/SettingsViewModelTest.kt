package com.velo.feature.settings

import com.velo.core.common.testing.MainDispatcherRule
import com.velo.core.model.AppInfo
import com.velo.core.model.ThemePreference
import com.velo.core.model.UnitSystem
import com.velo.core.model.UserPreferences
import com.velo.domain.repository.fake.FakeUserPreferencesRepository
import com.velo.domain.usecase.GoalPeriod
import com.velo.domain.usecase.GoalValidation
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import com.velo.domain.usecase.SetDistanceGoalUseCase
import com.velo.domain.usecase.UpdateDisplayPreferencesUseCase
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val repo = FakeUserPreferencesRepository()
    // Built lazily so it is created after MainDispatcherRule has installed the test Main dispatcher.
    private val vm by lazy {
        SettingsViewModel(
            ObserveUserPreferencesUseCase(repo),
            UpdateDisplayPreferencesUseCase(repo),
            SetDistanceGoalUseCase(repo),
            AppInfo(versionName = "0.1.0", versionCode = 1, isDebugBuild = true),
        )
    }

    /** Keeps the WhileSubscribed state flow active, as the screen does in production. */
    private fun TestScope.subscribe() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
    }

    private suspend fun state() = vm.uiState.filterNotNull().first()

    @Test
    fun `theme units and keep awake are persisted`() = runTest {
        subscribe()
        vm.setTheme(ThemePreference.DARK)
        vm.setUnitSystem(UnitSystem.IMPERIAL)
        vm.setKeepScreenAwake(false)
        vm.setHighContrastRide(true)
        assertEquals(
            UserPreferences(
                theme = ThemePreference.DARK, unitSystem = UnitSystem.IMPERIAL,
                keepScreenAwakeDuringRide = false, highContrastRide = true,
            ),
            repo.state.value,
        )
        assertEquals(ThemePreference.DARK, state().preferences.theme)
    }

    @Test
    fun `goal editor opens with current value in display units`() = runTest {
        subscribe()
        vm.setUnitSystem(UnitSystem.IMPERIAL)
        repo.setWeeklyGoalMeters(80_467.2) // 50 mi
        vm.openGoalEditor(GoalPeriod.WEEKLY)
        assertEquals(GoalEditorState(GoalPeriod.WEEKLY, "50"), state().goalEditor)
    }

    @Test
    fun `invalid goal shows error and keeps editor open`() = runTest {
        subscribe()
        vm.openGoalEditor(GoalPeriod.DAILY)
        vm.onGoalInputChange("0")
        vm.saveGoal()
        assertEquals(GoalValidation.TooSmall, state().goalEditor?.error)
        assertEquals(UserPreferences.DEFAULT_DAILY_GOAL_METERS, repo.state.value.dailyGoalMeters, 0.0)

        vm.onGoalInputChange("30")
        assertNull("Editing clears the error", state().goalEditor?.error)
    }

    @Test
    fun `valid goal is saved and editor closes`() = runTest {
        subscribe()
        vm.openGoalEditor(GoalPeriod.DAILY)
        vm.onGoalInputChange("35")
        vm.saveGoal()
        assertEquals(35_000.0, repo.state.value.dailyGoalMeters, 1e-9)
        assertNull(state().goalEditor)
    }
}
