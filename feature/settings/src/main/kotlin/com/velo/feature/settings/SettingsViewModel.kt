package com.velo.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.velo.core.common.MetricFormatter
import com.velo.core.model.AppInfo
import com.velo.core.model.ThemePreference
import com.velo.core.model.UnitSystem
import com.velo.domain.usecase.GoalPeriod
import com.velo.domain.usecase.GoalValidation
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import com.velo.domain.usecase.SetDistanceGoalUseCase
import com.velo.domain.usecase.UpdateDisplayPreferencesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Shared by the Profile and Settings screens. */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val observeUserPreferences: ObserveUserPreferencesUseCase,
    private val updatePreferences: UpdateDisplayPreferencesUseCase,
    private val setDistanceGoal: SetDistanceGoalUseCase,
    private val appInfo: AppInfo,
) : ViewModel() {

    private val goalEditor = MutableStateFlow<GoalEditorState?>(null)

    /** Null until preferences are first loaded. */
    val uiState: StateFlow<SettingsUiState?> =
        combine(observeUserPreferences(), goalEditor) { prefs, editor ->
            SettingsUiState(preferences = prefs, appInfo = appInfo, goalEditor = editor)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setTheme(theme: ThemePreference) {
        viewModelScope.launch { updatePreferences.setTheme(theme) }
    }

    fun setUnitSystem(unitSystem: UnitSystem) {
        viewModelScope.launch { updatePreferences.setUnitSystem(unitSystem) }
    }

    fun setKeepScreenAwake(enabled: Boolean) {
        viewModelScope.launch { updatePreferences.setKeepScreenAwakeDuringRide(enabled) }
    }

    fun setHighContrastRide(enabled: Boolean) {
        viewModelScope.launch { updatePreferences.setHighContrastRide(enabled) }
    }

    fun openGoalEditor(period: GoalPeriod) {
        viewModelScope.launch {
            val prefs = observeUserPreferences().first()
            val current = when (period) {
                GoalPeriod.DAILY -> prefs.dailyGoalMeters
                GoalPeriod.WEEKLY -> prefs.weeklyGoalMeters
            }
            goalEditor.value = GoalEditorState(period, MetricFormatter.goalValue(current, prefs.unitSystem))
        }
    }

    fun onGoalInputChange(input: String) {
        goalEditor.update { it?.copy(input = input, error = null) }
    }

    fun dismissGoalEditor() {
        goalEditor.value = null
    }

    fun saveGoal() {
        val editor = goalEditor.value ?: return
        viewModelScope.launch {
            val unitSystem = observeUserPreferences().first().unitSystem
            when (val result = setDistanceGoal(editor.input, unitSystem, editor.period)) {
                is GoalValidation.Valid -> goalEditor.value = null
                else -> goalEditor.update { it?.copy(error = result) }
            }
        }
    }
}
