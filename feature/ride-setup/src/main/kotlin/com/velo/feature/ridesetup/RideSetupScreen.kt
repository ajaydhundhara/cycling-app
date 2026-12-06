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
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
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
import com.velo.core.permissions.BluetoothPermissionPurpose
import com.velo.core.permissions.openAppSettings
import com.velo.core.permissions.rememberBluetoothPermissionRequest
import com.velo.core.permissions.requestBluetoothEnable
import com.velo.core.permissions.openLocationSettings
import com.velo.core.permissions.rememberNotificationPermissionRequest
import com.velo.core.permissions.rememberLocationPermissionRequest

@Composable
internal fun RideSetupRoute(
    onRideStarted: () -> Unit,
    onOpenLiveRide: () -> Unit,
    onOpenSensors: () -> Unit,
    viewModel: RideSetupViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val permissionRequest = rememberLocationPermissionRequest(viewModel::onPermissionResult)
    val bluetoothRequest = rememberBluetoothPermissionRequest(BluetoothPermissionPurpose.CONNECT, viewModel::onBluetoothPermissionResult)
    // The ride notification needs this on Android 13+; the ride starts whatever the answer.
    val notificationRequest = rememberNotificationPermissionRequest { viewModel.startRide() }
    LaunchedEffect(uiState.openLiveRide) {
        if (uiState.openLiveRide) {
            onRideStarted()
            viewModel.onLiveRideOpened()
        }
    }
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshAvailability()
        onPauseOrDispose {}
    }
    RideSetupScreen(
        uiState = uiState,
        onSelectMode = viewModel::selectMode,
        onStartRide = notificationRequest::requestIfNeeded,
        onOpenLiveRide = onOpenLiveRide,
        onGpsAction = { action ->
            when (action) {
                GpsAction.REQUEST_PERMISSION -> permissionRequest.request()
                GpsAction.OPEN_APP_SETTINGS -> context.openAppSettings()
                GpsAction.OPEN_LOCATION_SETTINGS -> context.openLocationSettings()
            }
        },
        onSensorAction = { action ->
            when (action) {
                SensorAction.MANAGE_SENSORS -> onOpenSensors()
                SensorAction.REQUEST_PERMISSION -> bluetoothRequest.request()
                SensorAction.OPEN_APP_SETTINGS -> context.openAppSettings()
                SensorAction.TURN_ON_BLUETOOTH -> context.requestBluetoothEnable()
            }
        },
    )
}

/** The fix the rider can apply for the current [SensorReadiness]. */
internal enum class SensorAction { MANAGE_SENSORS, REQUEST_PERMISSION, OPEN_APP_SETTINGS, TURN_ON_BLUETOOTH }

internal fun SensorReadiness.action(): SensorAction? = when (this) {
    SensorReadiness.NO_SENSOR, SensorReadiness.NO_SPEED_SENSOR, SensorReadiness.READY -> SensorAction.MANAGE_SENSORS
    SensorReadiness.PERMISSION_REQUIRED -> SensorAction.REQUEST_PERMISSION
    SensorReadiness.PERMISSION_BLOCKED -> SensorAction.OPEN_APP_SETTINGS
    SensorReadiness.BLUETOOTH_OFF -> SensorAction.TURN_ON_BLUETOOTH
    SensorReadiness.NOT_NEEDED, SensorReadiness.BLUETOOTH_UNSUPPORTED -> null
}

/** The fix the rider can apply for the current [GpsReadiness]. */
internal enum class GpsAction { REQUEST_PERMISSION, OPEN_APP_SETTINGS, OPEN_LOCATION_SETTINGS }

internal fun GpsReadiness.action(): GpsAction? = when (this) {
    GpsReadiness.PERMISSION_REQUIRED, GpsReadiness.PRECISE_LOCATION_REQUIRED -> GpsAction.REQUEST_PERMISSION
    GpsReadiness.PERMISSION_BLOCKED -> GpsAction.OPEN_APP_SETTINGS
    GpsReadiness.LOCATION_OFF -> GpsAction.OPEN_LOCATION_SETTINGS
    GpsReadiness.CHECKING, GpsReadiness.READY -> null
}

@Composable
internal fun RideSetupScreen(
    uiState: RideSetupUiState,
    onSelectMode: (TrackingMode) -> Unit,
    onGpsAction: (GpsAction) -> Unit,
    modifier: Modifier = Modifier,
    onSensorAction: (SensorAction) -> Unit = {},
    onStartRide: () -> Unit = {},
    onOpenLiveRide: () -> Unit = {},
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
                val usesGps = uiState.selectedMode.usesGps
                if (usesGps) {
                    Row(Modifier.padding(top = spacing.md)) {
                        StatusPill(
                            text = "${stringResource(R.string.ride_setup_gps)} · ${stringResource(uiState.gpsReadiness.label())}",
                            level = uiState.gpsReadiness.level(),
                            icon = Icons.Outlined.GpsFixed,
                        )
                    }
                }
                uiState.gpsReadiness.explanation()?.takeIf { usesGps }?.let { explanation ->
                    Text(
                        stringResource(explanation),
                        style = MaterialTheme.typography.bodySmall,
                        color = VeloTheme.colors.textSecondary,
                        modifier = Modifier.padding(top = spacing.sm),
                    )
                }
                uiState.gpsReadiness.action()?.takeIf { usesGps }?.let { action ->
                    OutlinedButton(onClick = { onGpsAction(action) }, modifier = Modifier.padding(top = spacing.sm)) {
                        Text(stringResource(action.label()))
                    }
                }
                val sensors = uiState.sensorReadiness
                Row(Modifier.padding(top = spacing.sm)) {
                    StatusPill(
                        text = "${stringResource(R.string.ride_setup_bluetooth)} · ${stringResource(sensors.label())}",
                        level = sensors.level(),
                        icon = Icons.Outlined.Bluetooth,
                    )
                }
                sensors.explanation(uiState.selectedMode)?.let { explanation ->
                    Text(
                        stringResource(explanation),
                        style = MaterialTheme.typography.bodySmall,
                        color = VeloTheme.colors.textSecondary,
                        modifier = Modifier.padding(top = spacing.sm),
                    )
                }
                if (sensors == SensorReadiness.READY && uiState.sensorNames.isNotEmpty()) {
                    Text(
                        uiState.sensorNames.joinToString(", "),
                        style = MaterialTheme.typography.bodySmall,
                        color = VeloTheme.colors.textSecondary,
                        modifier = Modifier.padding(top = spacing.sm),
                    )
                }
                sensors.action()?.let { action ->
                    OutlinedButton(onClick = { onSensorAction(action) }, modifier = Modifier.padding(top = spacing.sm)) {
                        Text(stringResource(action.label()))
                    }
                }
            }
        }
        item {
            VeloCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = spacing.sm)) {
                SettingsRow(
                    title = stringResource(R.string.ride_setup_wheel_circumference),
                    supporting = stringResource(R.string.ride_setup_bicycle),
                    icon = Icons.AutoMirrored.Outlined.DirectionsBike,
                    value = uiState.wheelCircumferenceMm?.let { stringResource(R.string.ride_setup_wheel_mm, it) }
                        ?: stringResource(R.string.ride_setup_loading),
                    onClick = { onSensorAction(SensorAction.MANAGE_SENSORS) },
                )
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                if (uiState.startBlocker == StartBlocker.RIDE_IN_PROGRESS) {
                    VeloPrimaryButton(
                        text = stringResource(R.string.ride_setup_open_current_ride),
                        onClick = onOpenLiveRide,
                        icon = Icons.AutoMirrored.Outlined.DirectionsBike,
                    )
                } else {
                    VeloPrimaryButton(
                        text = stringResource(if (uiState.isStarting) R.string.ride_setup_starting else R.string.ride_setup_start),
                        onClick = onStartRide,
                        enabled = uiState.canStartRide,
                        icon = Icons.AutoMirrored.Outlined.DirectionsBike,
                    )
                }
                val explanation = uiState.startError?.let { it.message() } ?: uiState.startBlocker?.message()
                explanation?.let {
                    Text(
                        stringResource(it),
                        style = MaterialTheme.typography.bodySmall,
                        color = VeloTheme.colors.textSecondary,
                    )
                }
            }
        }
    }
}

private fun StartBlocker.message() = when (this) {
    StartBlocker.RIDE_IN_PROGRESS -> R.string.ride_setup_ride_in_progress
    StartBlocker.GPS_NOT_READY -> R.string.ride_setup_gps_not_ready
    StartBlocker.NO_SENSOR -> R.string.ride_setup_no_sensor
    StartBlocker.BLUETOOTH_NOT_READY -> R.string.ride_setup_bluetooth_not_ready
}

private fun StartError.message() = when (this) {
    StartError.LOCATION_UNAVAILABLE -> R.string.ride_setup_start_location_unavailable
    StartError.NO_SENSOR -> R.string.ride_setup_no_sensor
    StartError.BLUETOOTH_UNAVAILABLE -> R.string.ride_setup_bluetooth_not_ready
    StartError.FAILED -> R.string.ride_setup_start_failed
}

private fun GpsReadiness.label() = when (this) {
    GpsReadiness.CHECKING -> R.string.ride_setup_gps_checking
    GpsReadiness.PERMISSION_REQUIRED, GpsReadiness.PERMISSION_BLOCKED -> R.string.ride_setup_gps_permission_needed
    GpsReadiness.PRECISE_LOCATION_REQUIRED -> R.string.ride_setup_gps_precise_needed
    GpsReadiness.LOCATION_OFF -> R.string.ride_setup_gps_location_off
    GpsReadiness.READY -> R.string.ride_setup_gps_ready
}

private fun GpsReadiness.level() = when (this) {
    GpsReadiness.READY -> StatusLevel.OK
    GpsReadiness.CHECKING -> StatusLevel.UNAVAILABLE
    else -> StatusLevel.WARNING
}

private fun GpsReadiness.explanation() = when (this) {
    GpsReadiness.PERMISSION_REQUIRED -> R.string.ride_setup_gps_permission_explanation
    GpsReadiness.PERMISSION_BLOCKED -> R.string.ride_setup_gps_blocked_explanation
    GpsReadiness.PRECISE_LOCATION_REQUIRED -> R.string.ride_setup_gps_precise_explanation
    GpsReadiness.LOCATION_OFF -> R.string.ride_setup_gps_location_off_explanation
    GpsReadiness.CHECKING, GpsReadiness.READY -> null
}

private fun SensorReadiness.label() = when (this) {
    SensorReadiness.NOT_NEEDED -> R.string.ride_setup_sensors_not_used
    SensorReadiness.BLUETOOTH_UNSUPPORTED -> R.string.ride_setup_sensors_unsupported
    SensorReadiness.NO_SENSOR -> R.string.ride_setup_sensors_none
    SensorReadiness.NO_SPEED_SENSOR -> R.string.ride_setup_sensors_no_speed
    SensorReadiness.PERMISSION_REQUIRED, SensorReadiness.PERMISSION_BLOCKED -> R.string.ride_setup_sensors_permission
    SensorReadiness.BLUETOOTH_OFF -> R.string.ride_setup_sensors_off
    SensorReadiness.READY -> R.string.ride_setup_sensors_ready
}

private fun SensorReadiness.level() = when {
    this == SensorReadiness.READY -> StatusLevel.OK
    this == SensorReadiness.NOT_NEEDED -> StatusLevel.UNAVAILABLE
    else -> StatusLevel.WARNING
}

private fun SensorReadiness.explanation(mode: TrackingMode) = when (this) {
    SensorReadiness.NOT_NEEDED, SensorReadiness.READY -> null
    SensorReadiness.BLUETOOTH_UNSUPPORTED -> R.string.ride_setup_sensors_unsupported_explanation
    SensorReadiness.NO_SENSOR -> R.string.ride_setup_sensors_none_explanation
    SensorReadiness.NO_SPEED_SENSOR -> R.string.ride_setup_sensors_no_speed_explanation
    SensorReadiness.PERMISSION_REQUIRED, SensorReadiness.PERMISSION_BLOCKED, SensorReadiness.BLUETOOTH_OFF ->
        if (mode == TrackingMode.HYBRID) R.string.ride_setup_sensors_hybrid_fallback else R.string.ride_setup_sensors_needed_explanation
}

private fun SensorAction.label() = when (this) {
    SensorAction.MANAGE_SENSORS -> R.string.ride_setup_manage_sensors
    SensorAction.REQUEST_PERMISSION -> R.string.ride_setup_allow_bluetooth
    SensorAction.OPEN_APP_SETTINGS -> R.string.ride_setup_open_app_settings
    SensorAction.TURN_ON_BLUETOOTH -> R.string.ride_setup_turn_on_bluetooth
}

private fun GpsAction.label() = when (this) {
    GpsAction.REQUEST_PERMISSION -> R.string.ride_setup_allow_location
    GpsAction.OPEN_APP_SETTINGS -> R.string.ride_setup_open_app_settings
    GpsAction.OPEN_LOCATION_SETTINGS -> R.string.ride_setup_turn_on_location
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
        RideSetupScreen(
            uiState = RideSetupUiState(
                selectedMode = TrackingMode.HYBRID,
                gpsReadiness = GpsReadiness.PERMISSION_REQUIRED,
                wheelCircumferenceMm = 2105,
            ),
            onSelectMode = {},
            onGpsAction = {},
        )
    }
}
