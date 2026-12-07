package com.velo.feature.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.ScreenLockPortrait
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.velo.core.common.MetricFormatter
import com.velo.core.designsystem.component.SettingsRow
import com.velo.core.designsystem.component.SettingsSwitchRow
import com.velo.core.designsystem.component.VeloCard
import com.velo.core.designsystem.theme.VeloTheme
import com.velo.core.model.ThemePreference
import com.velo.core.model.UnitSystem
import com.velo.domain.usecase.GoalPeriod

@Composable
internal fun SettingsRoute(
    onBack: () -> Unit,
    onOpenSensors: () -> Unit,
    onOpenExport: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    SettingsScreen(
        state = state,
        onBack = onBack,
        actions = SettingsActions(
            onOpenSensors = onOpenSensors,
            onOpenExport = onOpenExport,
            onThemeChange = viewModel::setTheme,
            onUnitSystemChange = viewModel::setUnitSystem,
            onKeepScreenAwakeChange = viewModel::setKeepScreenAwake,
            onHighContrastRideChange = viewModel::setHighContrastRide,
            onOpenLocationSettings = {
                // The system's location switch and accuracy options; some devices have no such screen.
                runCatching { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
            },
            onEditGoal = viewModel::openGoalEditor,
            onGoalInputChange = viewModel::onGoalInputChange,
            onSaveGoal = viewModel::saveGoal,
            onDismissGoal = viewModel::dismissGoalEditor,
        ),
    )
}

internal data class SettingsActions(
    val onThemeChange: (ThemePreference) -> Unit = {},
    val onUnitSystemChange: (UnitSystem) -> Unit = {},
    val onKeepScreenAwakeChange: (Boolean) -> Unit = {},
    val onHighContrastRideChange: (Boolean) -> Unit = {},
    val onOpenLocationSettings: () -> Unit = {},
    val onEditGoal: (GoalPeriod) -> Unit = {},
    val onGoalInputChange: (String) -> Unit = {},
    val onSaveGoal: () -> Unit = {},
    val onDismissGoal: () -> Unit = {},
    val onOpenSensors: () -> Unit = {},
    val onOpenExport: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(
    state: SettingsUiState?,
    onBack: () -> Unit,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        // Insets are handled by the app-level scaffold.
        contentWindowInsets = WindowInsets(0),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.settings_back))
                    }
                },
                windowInsets = WindowInsets(0),
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        if (state == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            SettingsContent(state, actions, Modifier.padding(padding))
            state.goalEditor?.let { editor ->
                GoalEditorDialog(
                    state = editor,
                    unitSystem = state.preferences.unitSystem,
                    onInputChange = actions.onGoalInputChange,
                    onSave = actions.onSaveGoal,
                    onDismiss = actions.onDismissGoal,
                )
            }
        }
    }
}

@Composable
private fun SettingsContent(state: SettingsUiState, actions: SettingsActions, modifier: Modifier = Modifier) {
    val spacing = VeloTheme.spacing
    val prefs = state.preferences
    val unit = MetricFormatter.distanceUnit(prefs.unitSystem)
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = spacing.screenHorizontal, vertical = spacing.lg),
        verticalArrangement = Arrangement.spacedBy(spacing.lg),
    ) {
        item {
            SettingsSection(stringResource(R.string.settings_appearance)) {
                Column(Modifier.padding(horizontal = spacing.lg, vertical = spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                    Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.bodyLarge, color = VeloTheme.colors.textPrimary)
                    ChoiceRow(
                        options = listOf(
                            ThemePreference.SYSTEM to stringResource(R.string.settings_theme_system),
                            ThemePreference.LIGHT to stringResource(R.string.settings_theme_light),
                            ThemePreference.DARK to stringResource(R.string.settings_theme_dark),
                        ),
                        selected = prefs.theme,
                        onSelect = actions.onThemeChange,
                    )
                    Text(stringResource(R.string.settings_units), style = MaterialTheme.typography.bodyLarge, color = VeloTheme.colors.textPrimary)
                    ChoiceRow(
                        options = listOf(
                            UnitSystem.METRIC to stringResource(R.string.settings_units_metric),
                            UnitSystem.IMPERIAL to stringResource(R.string.settings_units_imperial),
                        ),
                        selected = prefs.unitSystem,
                        onSelect = actions.onUnitSystemChange,
                    )
                }
            }
        }
        item {
            SettingsSection(stringResource(R.string.settings_goals)) {
                SettingsRow(
                    title = stringResource(R.string.profile_daily_goal),
                    icon = Icons.Outlined.Flag,
                    value = "${MetricFormatter.goalValue(prefs.dailyGoalMeters, prefs.unitSystem)} $unit",
                    onClick = { actions.onEditGoal(GoalPeriod.DAILY) },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                SettingsRow(
                    title = stringResource(R.string.profile_weekly_goal),
                    icon = Icons.Outlined.Flag,
                    value = "${MetricFormatter.goalValue(prefs.weeklyGoalMeters, prefs.unitSystem)} $unit",
                    onClick = { actions.onEditGoal(GoalPeriod.WEEKLY) },
                )
            }
        }
        item {
            SettingsSection(stringResource(R.string.settings_ride)) {
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_keep_awake),
                    supporting = stringResource(R.string.settings_keep_awake_desc),
                    icon = Icons.Outlined.ScreenLockPortrait,
                    checked = prefs.keepScreenAwakeDuringRide,
                    onCheckedChange = actions.onKeepScreenAwakeChange,
                )
                SettingsSwitchRow(
                    title = stringResource(R.string.settings_high_contrast),
                    supporting = stringResource(R.string.settings_high_contrast_desc),
                    icon = Icons.Outlined.Contrast,
                    checked = prefs.highContrastRide,
                    onCheckedChange = actions.onHighContrastRideChange,
                )
                SettingsRow(
                    title = stringResource(R.string.settings_gps),
                    supporting = stringResource(R.string.settings_gps_desc),
                    icon = Icons.Outlined.GpsFixed,
                    onClick = actions.onOpenLocationSettings,
                )
                SettingsRow(
                    title = stringResource(R.string.settings_sensors),
                    supporting = stringResource(R.string.settings_sensors_desc),
                    icon = Icons.Outlined.Bluetooth,
                    onClick = actions.onOpenSensors,
                )
                SettingsRow(
                    title = stringResource(R.string.settings_wheel),
                    supporting = stringResource(R.string.settings_wheel_desc),
                    icon = Icons.Outlined.Straighten,
                    onClick = actions.onOpenSensors,
                )
            }
        }
        item {
            SettingsSection(stringResource(R.string.settings_data)) {
                SettingsRow(
                    title = stringResource(R.string.settings_export),
                    supporting = stringResource(R.string.settings_export_desc),
                    icon = Icons.Outlined.IosShare,
                    onClick = actions.onOpenExport,
                )
                SettingsRow(title = stringResource(R.string.settings_privacy), supporting = stringResource(R.string.settings_privacy_desc), icon = Icons.Outlined.Lock)
            }
        }
        item {
            SettingsSection(stringResource(R.string.settings_about)) {
                SettingsRow(
                    title = stringResource(R.string.settings_version),
                    icon = Icons.Outlined.Info,
                    value = stringResource(R.string.settings_version_value, state.appInfo.versionName, state.appInfo.versionCode.toInt()),
                )
            }
        }
    }
}

@Composable
internal fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(VeloTheme.spacing.sm)) {
        Text(
            title.uppercase(),
            style = VeloTheme.metricTypography.label,
            color = VeloTheme.colors.textSecondary,
            modifier = Modifier.padding(start = VeloTheme.spacing.xs),
        )
        VeloCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = VeloTheme.spacing.xs)) { content() }
    }
}

@Composable
private fun <T> ChoiceRow(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (value, label) ->
            SegmentedButton(
                selected = value == selected,
                onClick = { onSelect(value) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
            ) { Text(label) }
        }
    }
}
