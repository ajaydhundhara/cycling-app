package com.velo.feature.settings

import com.velo.core.model.AppInfo
import com.velo.core.model.UserPreferences
import com.velo.domain.usecase.GoalPeriod
import com.velo.domain.usecase.GoalValidation

data class GoalEditorState(
    val period: GoalPeriod,
    val input: String,
    val error: GoalValidation? = null,
)

data class SettingsUiState(
    val preferences: UserPreferences,
    val appInfo: AppInfo,
    val goalEditor: GoalEditorState? = null,
)
