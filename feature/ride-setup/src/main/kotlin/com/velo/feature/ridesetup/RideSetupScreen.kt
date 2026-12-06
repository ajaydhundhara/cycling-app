package com.velo.feature.ridesetup

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsBike
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.velo.core.designsystem.component.MapPlaceholder
import com.velo.core.designsystem.component.SectionHeader
import com.velo.core.designsystem.component.SettingsRow
import com.velo.core.designsystem.component.StatusLevel
import com.velo.core.designsystem.component.StatusPill
import com.velo.core.designsystem.component.VeloCard
import com.velo.core.designsystem.component.VeloPrimaryButton
import com.velo.core.designsystem.theme.VeloTheme
import com.velo.core.model.TrackingMode

@Composable
internal fun RideSetupRoute(viewModel: RideSetupViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    RideSetupScreen(uiState = uiState, onSelectMode = viewModel::selectMode)
}

@Composable
internal fun RideSetupScreen(
    uiState: RideSetupUiState,
    onSelectMode: (TrackingMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = VeloTheme.spacing
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = spacing.screenHorizontal, vertical = spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.lg),
    ) {
        item {
            Text(
                stringResource(R.string.ride_setup_title),
                style = MaterialTheme.typography.headlineLarge,
                color = VeloTheme.colors.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
        }
        item { MapPlaceholder(message = stringResource(R.string.ride_setup_map_unavailable)) }
        item {
            SectionHeader(stringResource(R.string.ride_setup_tracking_source))
            Column(
                Modifier.padding(top = spacing.sm).selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                TrackingMode.entries.forEach { mode ->
                    TrackingModeOption(mode, selected = mode == uiState.selectedMode, onSelect = { onSelectMode(mode) })
                }
            }
        }
        item {
            VeloCard(Modifier.fillMaxWidth()) {
                SectionHeader(stringResource(R.string.ride_setup_status))
                Row(
                    Modifier.padding(top = spacing.md),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    StatusPill(
                        text = "${stringResource(R.string.ride_setup_gps)} · ${stringResource(R.string.ride_setup_not_checked)}",
                        level = StatusLevel.UNAVAILABLE,
                        icon = Icons.Outlined.GpsFixed,
                    )
                }
                Row(Modifier.padding(top = spacing.sm)) {
                    StatusPill(
                        text = "${stringResource(R.string.ride_setup_bluetooth)} · ${stringResource(R.string.ride_setup_not_checked)}",
                        level = StatusLevel.UNAVAILABLE,
                        icon = Icons.Outlined.Bluetooth,
                    )
                }
            }
        }
        item {
            VeloCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = spacing.sm)) {
                SettingsRow(
                    title = stringResource(R.string.ride_setup_wheel_circumference),
                    supporting = stringResource(R.string.ride_setup_bicycle),
                    icon = Icons.AutoMirrored.Outlined.DirectionsBike,
                    value = stringResource(R.string.ride_setup_not_configured),
                    enabled = false,
                )
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                VeloPrimaryButton(
                    text = stringResource(R.string.ride_setup_start),
                    onClick = {},
                    enabled = uiState.canStartRide,
                    icon = Icons.AutoMirrored.Outlined.DirectionsBike,
                )
                if (!uiState.canStartRide) {
                    Text(
                        stringResource(R.string.ride_setup_recording_unavailable),
                        style = MaterialTheme.typography.bodySmall,
                        color = VeloTheme.colors.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackingModeOption(mode: TrackingMode, selected: Boolean, onSelect: () -> Unit) {
    val (title, description) = when (mode) {
        TrackingMode.GPS_ONLY -> R.string.ride_setup_mode_gps to R.string.ride_setup_mode_gps_desc
        TrackingMode.SENSORS_ONLY -> R.string.ride_setup_mode_sensors to R.string.ride_setup_mode_sensors_desc
        TrackingMode.HYBRID -> R.string.ride_setup_mode_hybrid to R.string.ride_setup_mode_hybrid_desc
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        ),
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(
            Modifier.padding(VeloTheme.spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(VeloTheme.spacing.md),
        ) {
            RadioButton(selected = selected, onClick = null)
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = VeloTheme.colors.textPrimary)
                Text(stringResource(description), style = MaterialTheme.typography.bodySmall, color = VeloTheme.colors.textSecondary)
            }
        }
    }
}

@Preview
@Composable
private fun RideSetupPreview() {
    VeloTheme(darkTheme = true) {
        RideSetupScreen(uiState = RideSetupUiState(selectedMode = TrackingMode.HYBRID), onSelectMode = {})
    }
}
