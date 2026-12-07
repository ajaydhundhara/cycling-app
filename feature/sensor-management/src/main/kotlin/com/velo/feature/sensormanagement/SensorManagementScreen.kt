package com.velo.feature.sensormanagement

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.automirrored.outlined.BluetoothSearching
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.velo.core.common.MetricFormatter
import com.velo.core.designsystem.component.MetricTile
import com.velo.core.designsystem.component.SettingsRow
import com.velo.core.designsystem.component.StatusLevel
import com.velo.core.designsystem.component.StatusPill
import com.velo.core.designsystem.component.VeloCard
import com.velo.core.designsystem.component.VeloPrimaryButton
import com.velo.core.designsystem.theme.VeloTheme
import com.velo.core.model.BicycleSettings
import com.velo.core.model.BluetoothAdapterState
import com.velo.core.model.BluetoothAvailability
import com.velo.core.model.CscFeatures
import com.velo.core.model.SensorConnectionState
import com.velo.core.model.SensorType
import com.velo.core.model.UnitSystem
import com.velo.core.permissions.BluetoothPermissionPurpose
import com.velo.core.permissions.BluetoothPermissionResult
import com.velo.core.permissions.openAppSettings
import com.velo.core.permissions.rememberBluetoothPermissionRequest
import com.velo.core.permissions.requestBluetoothEnable
import com.velo.domain.repository.sensor.ScanFailure
import com.velo.domain.usecase.SavedSensor

/** Typical rollout values (ETRTO tables); the dialog recommends measuring the actual wheel. */
internal val WHEEL_PRESETS = listOf(
    "700×23C" to 2096,
    "700×25C" to 2105,
    "700×28C" to 2136,
    "700×32C" to 2155,
    "26×2.00" to 2055,
)

@Composable
internal fun SensorManagementRoute(
    onBack: () -> Unit,
    viewModel: SensorManagementViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var permanentlyDenied by rememberSaveable { mutableStateOf(false) }
    val permission = rememberBluetoothPermissionRequest(BluetoothPermissionPurpose.SCAN_AND_CONNECT) { result ->
        permanentlyDenied = result == BluetoothPermissionResult.PERMANENTLY_DENIED
        viewModel.refreshBluetooth()
    }
    LifecycleResumeEffect(Unit) {
        viewModel.refreshBluetooth()
        onPauseOrDispose { }
    }
    // Never keep scanning or a test connection running while the screen is not visible.
    LifecycleStartEffect(Unit) {
        onStopOrDispose {
            viewModel.stopScan()
            viewModel.stopPreview()
        }
    }
    SensorManagementScreen(
        state = state,
        permanentlyDenied = permanentlyDenied,
        onBack = onBack,
        actions = SensorActions(
            onRequestPermission = permission::request,
            onOpenAppSettings = { context.openAppSettings() },
            onTurnOnBluetooth = { context.requestBluetoothEnable() },
            onStartScan = viewModel::startScan,
            onStopScan = viewModel::stopScan,
            onPreview = viewModel::openPreview,
            onClosePreview = viewModel::stopPreview,
            onSavePreview = viewModel::saveSensorBeingPreviewed,
            onForget = viewModel::askForget,
            onConfirmForget = viewModel::confirmForget,
            onDismissForget = viewModel::dismissForget,
            onEditWheel = viewModel::openWheelEditor,
            onWheelInput = viewModel::onWheelInputChange,
            onSaveWheel = viewModel::saveWheel,
            onDismissWheel = viewModel::dismissWheelEditor,
            onMessageShown = viewModel::onMessageShown,
        ),
    )
}

internal data class SensorActions(
    val onRequestPermission: () -> Unit = {},
    val onOpenAppSettings: () -> Unit = {},
    val onTurnOnBluetooth: () -> Unit = {},
    val onStartScan: () -> Unit = {},
    val onStopScan: () -> Unit = {},
    val onPreview: (address: String, name: String?) -> Unit = { _, _ -> },
    val onClosePreview: () -> Unit = {},
    val onSavePreview: () -> Unit = {},
    val onForget: (com.velo.core.model.SensorDevice) -> Unit = {},
    val onConfirmForget: () -> Unit = {},
    val onDismissForget: () -> Unit = {},
    val onEditWheel: (Int) -> Unit = {},
    val onWheelInput: (String) -> Unit = {},
    val onSaveWheel: () -> Unit = {},
    val onDismissWheel: () -> Unit = {},
    val onMessageShown: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SensorManagementScreen(
    state: SensorManagementUiState?,
    permanentlyDenied: Boolean,
    onBack: () -> Unit,
    actions: SensorActions,
    modifier: Modifier = Modifier,
) {
    val snackbar = remember { SnackbarHostState() }
    val messageText = state?.message?.let { stringResource(it.label()) }
    LaunchedEffect(state?.message) {
        if (messageText != null) {
            snackbar.showSnackbar(messageText)
            actions.onMessageShown()
        }
    }
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.sensors_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.sensors_back))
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
            SensorContent(state, permanentlyDenied, actions, Modifier.padding(padding))
            state.wheelEditor?.let { WheelDialog(it, actions) }
            state.confirmForget?.let { device ->
                AlertDialog(
                    onDismissRequest = actions.onDismissForget,
                    title = { Text(stringResource(R.string.sensors_forget_title, device.displayName)) },
                    text = { Text(stringResource(R.string.sensors_forget_text)) },
                    confirmButton = { TextButton(onClick = actions.onConfirmForget) { Text(stringResource(R.string.sensors_forget)) } },
                    dismissButton = { TextButton(onClick = actions.onDismissForget) { Text(stringResource(R.string.sensors_cancel)) } },
                )
            }
        }
    }
}

@Composable
private fun SensorContent(
    state: SensorManagementUiState,
    permanentlyDenied: Boolean,
    actions: SensorActions,
    modifier: Modifier = Modifier,
) {
    val spacing = VeloTheme.spacing
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = spacing.screenHorizontal, vertical = spacing.lg),
        verticalArrangement = Arrangement.spacedBy(spacing.lg),
    ) {
        item { BluetoothCard(state.bluetooth, permanentlyDenied, actions) }
        item { WheelCard(state.wheelCircumferenceMm, actions) }
        item { SectionTitle(stringResource(R.string.sensors_saved_title)) }
        if (state.saved.isEmpty()) {
            item { Text(stringResource(R.string.sensors_saved_empty), color = VeloTheme.colors.textSecondary) }
        }
        items(state.saved, key = { it.device.id }) { sensor ->
            SavedSensorCard(sensor, state, actions)
        }
        state.preview?.takeIf { !it.isSaved }?.let { preview ->
            item(key = "preview") { PreviewCard(preview, state.unitSystem, actions) }
        }
        item { SectionTitle(stringResource(R.string.sensors_add_title)) }
        item { ScanSection(state, actions) }
        items(state.scan.found, key = { "found-${it.address}" }) { found ->
            VeloCard(contentPadding = PaddingValues(0.dp)) {
                SettingsRow(
                    title = found.name ?: stringResource(R.string.sensors_unnamed),
                    supporting = "${found.address} · ${stringResource(R.string.sensors_signal, found.rssi)}",
                    icon = Icons.Outlined.Sensors,
                    value = stringResource(R.string.sensors_check),
                    onClick = { actions.onPreview(found.address, found.name) },
                )
            }
        }
        item {
            Text(
                stringResource(R.string.sensors_compat_note),
                style = MaterialTheme.typography.bodySmall,
                color = VeloTheme.colors.textSecondary,
            )
        }
    }
}



@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = VeloTheme.colors.textPrimary,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun BluetoothCard(bt: BluetoothAvailability, permanentlyDenied: Boolean, actions: SensorActions) {
    val spacing = VeloTheme.spacing
    VeloCard {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.sensors_bluetooth), style = MaterialTheme.typography.titleMedium)
                val (label, level) = when {
                    bt.adapter == BluetoothAdapterState.UNSUPPORTED -> R.string.sensors_bt_unsupported to StatusLevel.UNAVAILABLE
                    !bt.canConnect || !bt.canScan -> R.string.sensors_bt_permission to StatusLevel.WARNING
                    bt.adapter == BluetoothAdapterState.OFF -> R.string.sensors_bt_off to StatusLevel.WARNING
                    else -> R.string.sensors_bt_ready to StatusLevel.OK
                }
                StatusPill(text = stringResource(label), level = level, icon = Icons.Outlined.Bluetooth)
            }
            val legacy = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
            val description = when {
                bt.adapter == BluetoothAdapterState.UNSUPPORTED -> R.string.sensors_bt_unsupported_desc
                (!bt.canConnect || !bt.canScan) && permanentlyDenied -> R.string.sensors_bt_denied_desc
                !bt.canConnect || !bt.canScan -> if (legacy) R.string.sensors_bt_permission_legacy_desc else R.string.sensors_bt_permission_desc
                bt.adapter == BluetoothAdapterState.OFF -> R.string.sensors_bt_off_desc
                else -> R.string.sensors_bt_ready_desc
            }
            Text(stringResource(description), color = VeloTheme.colors.textSecondary, style = MaterialTheme.typography.bodyMedium)
            when {
                bt.adapter == BluetoothAdapterState.UNSUPPORTED -> Unit
                (!bt.canConnect || !bt.canScan) && permanentlyDenied ->
                    OutlinedButton(onClick = actions.onOpenAppSettings) { Text(stringResource(R.string.sensors_bt_open_settings)) }
                !bt.canConnect || !bt.canScan ->
                    OutlinedButton(onClick = actions.onRequestPermission) { Text(stringResource(R.string.sensors_bt_allow)) }
                bt.adapter == BluetoothAdapterState.OFF ->
                    OutlinedButton(onClick = actions.onTurnOnBluetooth) { Text(stringResource(R.string.sensors_bt_turn_on)) }
            }
        }
    }
}

@Composable
private fun WheelCard(circumferenceMm: Int, actions: SensorActions) {
    VeloCard {
        Column(verticalArrangement = Arrangement.spacedBy(VeloTheme.spacing.sm)) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.sensors_wheel), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.sensors_wheel_value, circumferenceMm),
                        style = VeloTheme.metricTypography.small,
                        color = VeloTheme.colors.textPrimary,
                    )
                }
                OutlinedButton(onClick = { actions.onEditWheel(circumferenceMm) }) { Text(stringResource(R.string.sensors_wheel_edit)) }
            }
            Text(stringResource(R.string.sensors_wheel_desc), color = VeloTheme.colors.textSecondary, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WheelDialog(editor: WheelEditorState, actions: SensorActions) {
    AlertDialog(
        onDismissRequest = actions.onDismissWheel,
        title = { Text(stringResource(R.string.sensors_wheel_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(VeloTheme.spacing.sm)) {
                OutlinedTextField(
                    value = editor.input,
                    onValueChange = actions.onWheelInput,
                    label = { Text(stringResource(R.string.sensors_wheel_dialog_label)) },
                    isError = editor.invalid,
                    supportingText = if (editor.invalid) {
                        {
                            Text(
                                stringResource(
                                    R.string.sensors_wheel_dialog_error,
                                    BicycleSettings.MIN_WHEEL_CIRCUMFERENCE_MM,
                                    BicycleSettings.MAX_WHEEL_CIRCUMFERENCE_MM,
                                ),
                            )
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                )
                Text(stringResource(R.string.sensors_wheel_dialog_hint), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.sensors_wheel_presets), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(VeloTheme.spacing.sm)) {
                    WHEEL_PRESETS.forEach { (label, mm) ->
                        FilterChip(
                            selected = editor.input == mm.toString(),
                            onClick = { actions.onWheelInput(mm.toString()) },
                            label = { Text("$label · $mm") },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = actions.onSaveWheel) { Text(stringResource(R.string.sensors_save)) } },
        dismissButton = { TextButton(onClick = actions.onDismissWheel) { Text(stringResource(R.string.sensors_cancel)) } },
    )
}

@Composable
private fun SavedSensorCard(sensor: SavedSensor, state: SensorManagementUiState, actions: SensorActions) {
    val device = sensor.device
    val previewing = state.preview?.takeIf { it.address == device.deviceAddress }
    VeloCard {
        Column(verticalArrangement = Arrangement.spacedBy(VeloTheme.spacing.sm)) {
            Text(device.displayName, style = MaterialTheme.typography.titleMedium)
            val status = (previewing?.preview?.status ?: sensor.connection)?.state
            Text(
                listOfNotNull(stringResource(device.sensorType.label()), status?.let { stringResource(it.label()) }).joinToString(" · "),
                color = VeloTheme.colors.textSecondary,
                style = MaterialTheme.typography.bodyMedium,
            )
            if (previewing != null) {
                LiveValues(previewing, state.unitSystem)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(VeloTheme.spacing.sm)) {
                if (previewing == null) {
                    OutlinedButton(
                        onClick = { actions.onPreview(device.deviceAddress, device.displayName) },
                        enabled = state.bluetooth.readyToConnect,
                    ) { Text(stringResource(R.string.sensors_test)) }
                } else {
                    OutlinedButton(onClick = actions.onClosePreview) { Text(stringResource(R.string.sensors_preview_close)) }
                }
                TextButton(onClick = { actions.onForget(device) }) { Text(stringResource(R.string.sensors_forget)) }
            }
        }
    }
}

@Composable
private fun PreviewCard(preview: PreviewUiState, unitSystem: UnitSystem, actions: SensorActions) {
    VeloCard {
        Column(verticalArrangement = Arrangement.spacedBy(VeloTheme.spacing.sm)) {
            Text(stringResource(R.string.sensors_preview_title, preview.name), style = MaterialTheme.typography.titleMedium)
            val status = preview.preview?.status?.state ?: SensorConnectionState.CONNECTING
            Text(stringResource(status.label()), color = VeloTheme.colors.textSecondary)
            LiveValues(preview, unitSystem)
            val capabilities = preview.capabilities
            Text(
                if (capabilities != null) {
                    stringResource(R.string.sensors_preview_capabilities, capabilities.describe())
                } else {
                    stringResource(R.string.sensors_preview_unknown_capabilities)
                },
                style = MaterialTheme.typography.bodySmall,
                color = VeloTheme.colors.textSecondary,
            )
            VeloPrimaryButton(
                text = stringResource(R.string.sensors_preview_save),
                onClick = actions.onSavePreview,
                enabled = capabilities?.sensorType != null,
            )
            TextButton(onClick = actions.onClosePreview) { Text(stringResource(R.string.sensors_cancel)) }
        }
    }
}

@Composable
private fun CscFeatures.describe(): String = listOfNotNull(
    if (wheelRevolutionData) stringResource(R.string.sensors_preview_speed) else null,
    if (crankRevolutionData) stringResource(R.string.sensors_preview_cadence) else null,
).joinToString(", ").ifEmpty { stringResource(R.string.sensors_dash) }

@Composable
private fun LiveValues(preview: PreviewUiState, unitSystem: UnitSystem) {
    val p = preview.preview
    if (p == null || p.notificationCount == 0) {
        Text(stringResource(R.string.sensors_preview_no_data), style = MaterialTheme.typography.bodyMedium)
        return
    }
    val dash = stringResource(R.string.sensors_dash)
    Row(horizontalArrangement = Arrangement.spacedBy(VeloTheme.spacing.xl)) {
        val speed = p.speedMps?.let { MetricFormatter.speed(it, unitSystem) }
        MetricTile(
            label = stringResource(R.string.sensors_preview_speed),
            value = speed?.value ?: dash,
            unit = speed?.unit ?: MetricFormatter.speedUnit(unitSystem),
        )
        MetricTile(
            label = stringResource(R.string.sensors_preview_cadence),
            value = p.cadenceRpm?.toString() ?: dash,
            unit = stringResource(R.string.sensors_unit_rpm),
        )
    }
}

@Composable
private fun ScanSection(state: SensorManagementUiState, actions: SensorActions) {
    val scan = state.scan
    Column(verticalArrangement = Arrangement.spacedBy(VeloTheme.spacing.sm)) {
        if (scan.isScanning) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(stringResource(R.string.sensors_scanning), color = VeloTheme.colors.textSecondary)
            OutlinedButton(onClick = actions.onStopScan) { Text(stringResource(R.string.sensors_scan_stop)) }
        } else {
            VeloPrimaryButton(
                text = stringResource(R.string.sensors_scan),
                onClick = actions.onStartScan,
                icon = Icons.AutoMirrored.Outlined.BluetoothSearching,
                enabled = state.bluetooth.readyToScan,
            )
            when {
                !state.bluetooth.readyToScan -> Text(stringResource(R.string.sensors_scan_needs_bluetooth), color = VeloTheme.colors.textSecondary)
                scan.failure == ScanFailure.TOO_FREQUENT -> Text(stringResource(R.string.sensors_scan_throttled), color = VeloTheme.colors.warning)
                scan.failure != null -> Text(stringResource(R.string.sensors_scan_failed), color = VeloTheme.colors.warning)
                scan.finishedEmpty -> Text(stringResource(R.string.sensors_scan_empty), color = VeloTheme.colors.textSecondary)
            }
        }
        if (scan.found.isNotEmpty()) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    }
}

internal fun SensorType.label() = when (this) {
    SensorType.SPEED -> R.string.sensors_type_speed
    SensorType.CADENCE -> R.string.sensors_type_cadence
    SensorType.SPEED_AND_CADENCE -> R.string.sensors_type_speed_cadence
    SensorType.HEART_RATE -> R.string.sensors_type_heart_rate
}

internal fun SensorConnectionState.label() = when (this) {
    SensorConnectionState.DISCONNECTED -> R.string.sensors_state_disconnected
    SensorConnectionState.CONNECTING -> R.string.sensors_state_connecting
    SensorConnectionState.CONNECTED -> R.string.sensors_state_connected
    SensorConnectionState.RECONNECTING -> R.string.sensors_state_reconnecting
    SensorConnectionState.WAITING_FOR_BLUETOOTH -> R.string.sensors_state_waiting
    SensorConnectionState.UNSUPPORTED -> R.string.sensors_state_unsupported
}

private fun SensorMessage.label() = when (this) {
    SensorMessage.SAVED -> R.string.sensors_message_saved
    SensorMessage.SAVE_FAILED -> R.string.sensors_message_save_failed
    SensorMessage.NO_CAPABILITY -> R.string.sensors_message_no_capability
    SensorMessage.FORGOTTEN -> R.string.sensors_message_forgotten
    SensorMessage.WHEEL_SAVED -> R.string.sensors_message_wheel_saved
}
