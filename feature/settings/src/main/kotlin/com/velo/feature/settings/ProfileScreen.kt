package com.velo.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsBike
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.velo.core.common.MetricFormatter
import com.velo.core.designsystem.component.SettingsRow
import com.velo.core.designsystem.theme.VeloTheme

@Composable
internal fun ProfileRoute(
    onOpenSettings: () -> Unit,
    onOpenSensors: () -> Unit,
    onOpenExport: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ProfileScreen(state = state, onOpenSettings = onOpenSettings, onOpenSensors = onOpenSensors, onOpenExport = onOpenExport)
}

@Composable
internal fun ProfileScreen(
    state: SettingsUiState?,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenSensors: () -> Unit = {},
    onOpenExport: () -> Unit = {},
) {
    val spacing = VeloTheme.spacing
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = spacing.screenHorizontal, vertical = spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.lg),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Text(
                    stringResource(R.string.profile_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = VeloTheme.colors.textPrimary,
                    modifier = Modifier.semantics { heading() },
                )
                Text(stringResource(R.string.profile_subtitle), style = MaterialTheme.typography.bodyMedium, color = VeloTheme.colors.textSecondary)
            }
        }
        if (state != null) {
            val prefs = state.preferences
            val unit = MetricFormatter.distanceUnit(prefs.unitSystem)
            item {
                SettingsSection(stringResource(R.string.profile_goals)) {
                    SettingsRow(
                        title = stringResource(R.string.profile_daily_goal),
                        icon = Icons.Outlined.Flag,
                        value = "${MetricFormatter.goalValue(prefs.dailyGoalMeters, prefs.unitSystem)} $unit",
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    SettingsRow(
                        title = stringResource(R.string.profile_weekly_goal),
                        icon = Icons.Outlined.Flag,
                        value = "${MetricFormatter.goalValue(prefs.weeklyGoalMeters, prefs.unitSystem)} $unit",
                    )
                }
            }
        }
        item {
            SettingsSection(stringResource(R.string.profile_settings)) {
                SettingsRow(
                    title = stringResource(R.string.profile_settings),
                    supporting = stringResource(R.string.profile_settings_desc),
                    icon = Icons.Outlined.Settings,
                    onClick = onOpenSettings,
                )
                SettingsRow(
                    title = stringResource(R.string.profile_bicycle),
                    supporting = stringResource(R.string.profile_bicycle_desc),
                    icon = Icons.AutoMirrored.Outlined.DirectionsBike,
                    onClick = onOpenSensors,
                )
                SettingsRow(
                    title = stringResource(R.string.profile_sensors),
                    supporting = stringResource(R.string.profile_sensors_desc),
                    icon = Icons.Outlined.Bluetooth,
                    onClick = onOpenSensors,
                )
                SettingsRow(
                    title = stringResource(R.string.profile_export),
                    supporting = stringResource(R.string.profile_export_desc),
                    icon = Icons.Outlined.IosShare,
                    onClick = onOpenExport,
                )
            }
        }
    }
}
