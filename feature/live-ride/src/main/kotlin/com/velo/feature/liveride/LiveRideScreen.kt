package com.velo.feature.liveride

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsBike
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.velo.core.common.MetricFormatter
import com.velo.core.designsystem.component.EmptyState
import com.velo.core.designsystem.component.MapPlaceholder
import com.velo.core.designsystem.component.MetricTile
import com.velo.core.designsystem.component.MetricValue
import com.velo.core.designsystem.component.StatusLevel
import com.velo.core.designsystem.component.StatusPill
import com.velo.core.designsystem.component.VeloCard
import com.velo.core.designsystem.component.VeloPrimaryButton
import com.velo.core.designsystem.theme.VeloTheme
import com.velo.core.model.GpsSignal
import com.velo.core.model.MeasurementSource
import com.velo.core.model.SensorSignal
import com.velo.core.model.TrackingMode
import com.velo.core.model.LiveRideState
import com.velo.core.model.RideSession
import com.velo.core.model.TrackingStatus
import com.velo.core.model.UnitSystem
import java.time.Instant
import java.util.UUID

@Composable
internal fun LiveRideRoute(
    onDone: () -> Unit,
    onOpenRideSetup: () -> Unit,
    onViewRide: (String) -> Unit,
    viewModel: LiveRideViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val keepScreenOn = (uiState as? LiveRideUiState.Riding)?.keepScreenOn == true
    val view = LocalView.current
    DisposableEffect(keepScreenOn) {
        view.keepScreenOn = keepScreenOn
        onDispose { view.keepScreenOn = false }
    }
    LiveRideScreen(
        uiState = uiState,
        onPause = viewModel::pause,
        onResume = viewModel::resume,
        onFinish = viewModel::finish,
        onDone = {
            viewModel.dismissSummary()
            onDone()
        },
        onOpenRideSetup = onOpenRideSetup,
        onSetHighContrast = viewModel::setHighContrast,
        onViewRide = { id ->
            viewModel.dismissSummary()
            onViewRide(id)
        },
    )
}

@Composable
internal fun LiveRideScreen(
    uiState: LiveRideUiState,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onFinish: () -> Unit,
    onDone: () -> Unit,
    onOpenRideSetup: () -> Unit,
    modifier: Modifier = Modifier,
    onViewRide: ((String) -> Unit)? = null,
    onSetHighContrast: (Boolean) -> Unit = {},
) {
    when (uiState) {
        LiveRideUiState.Loading -> Unit
        LiveRideUiState.NoRide -> EmptyState(
            icon = Icons.AutoMirrored.Outlined.DirectionsBike,
            title = stringResource(R.string.live_no_ride_title),
            message = stringResource(R.string.live_no_ride_message),
            modifier = modifier,
            action = {
                VeloPrimaryButton(text = stringResource(R.string.live_open_ride_setup), onClick = onOpenRideSetup)
            },
        )
        // High contrast keeps the app's light/dark choice: black on white or white on black (D-040).
        is LiveRideUiState.Riding -> VeloTheme(darkTheme = VeloTheme.colors.isDark, highContrast = uiState.highContrast) {
            RidingDashboard(uiState, onPause, onResume, onFinish, onSetHighContrast, modifier.background(MaterialTheme.colorScheme.background))
        }
        is LiveRideUiState.Finished -> RideSummary(uiState, onDone, onViewRide, modifier)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RidingDashboard(
    state: LiveRideUiState.Riding,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onFinish: () -> Unit,
    onSetHighContrast: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val ride = state.ride
    val units = state.unitSystem
    val spacing = VeloTheme.spacing
    val active = ride.status == TrackingStatus.ACTIVE
    var confirmFinish by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.screenHorizontal, vertical = spacing.lg),
        verticalArrangement = Arrangement.spacedBy(spacing.lg),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                StatusPill(
                    text = stringResource(
                        when {
                            !active -> R.string.live_status_paused
                            ride.isMoving -> R.string.live_status_recording
                            else -> R.string.live_status_stopped
                        },
                    ),
                    level = if (active) StatusLevel.OK else StatusLevel.WARNING,
                    icon = if (active) Icons.Outlined.FiberManualRecord else Icons.Outlined.Pause,
                )
                if (ride.trackingMode?.usesGps != false) {
                    StatusPill(
                        text = stringResource(ride.gpsSignal.label()),
                        level = ride.gpsSignal.level(),
                        icon = Icons.Outlined.GpsFixed,
                    )
                }
                if (ride.trackingMode?.usesSensors == true && active) {
                    StatusPill(
                        text = stringResource(ride.sensorSignal.label()),
                        level = ride.sensorSignal.level(),
                        icon = Icons.Outlined.Bluetooth,
                    )
                }
            }
            IconToggleButton(
                checked = state.highContrast,
                onCheckedChange = onSetHighContrast,
                modifier = Modifier.size(spacing.largeTouchTarget),
            ) {
                Icon(Icons.Outlined.Contrast, contentDescription = stringResource(R.string.live_high_contrast))
            }
        }

        if (!active && ride.recoveredFromInterruption) {
            Notice(stringResource(R.string.live_recovered_title), stringResource(R.string.live_recovered_message))
        }
        if (active && ride.gpsSignal == GpsSignal.LOST && ride.speedSource != MeasurementSource.BLUETOOTH_SENSOR) {
            Notice(null, stringResource(R.string.live_gps_lost_message))
        }
        if (active && ride.trackingMode == TrackingMode.SENSORS_ONLY && ride.sensorSignal != SensorSignal.RECEIVING) {
            Notice(null, stringResource(R.string.live_sensor_missing_message))
        }
        state.message?.let { Notice(null, stringResource(it.label())) }

        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                stringResource(R.string.live_current_speed),
                style = MaterialTheme.typography.labelLarge,
                color = VeloTheme.colors.textSecondary,
            )
            val speed = MetricFormatter.speed(ride.currentSpeedMps, units)
            MetricValue(
                value = speed.value,
                unit = speed.unit,
                valueStyle = VeloTheme.metricTypography.hero,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            // In hybrid mode the rider should know which source the speed currently comes from.
            if (active && ride.trackingMode == TrackingMode.HYBRID) {
                ride.speedSource?.let { source ->
                    Text(
                        stringResource(if (source == MeasurementSource.BLUETOOTH_SENSOR) R.string.live_speed_from_sensor else R.string.live_speed_from_gps),
                        style = MaterialTheme.typography.labelMedium,
                        color = VeloTheme.colors.textSecondary,
                    )
                }
            }
        }

        val distance = MetricFormatter.distance(ride.distanceMeters, units)
        val avg = MetricFormatter.speed(ride.averageSpeedMps, units)
        val max = MetricFormatter.speed(ride.maxSpeedMps, units)
        MetricGrid(
            listOf(
                Triple(stringResource(R.string.live_distance), distance.value, distance.unit),
                Triple(stringResource(R.string.live_moving_time), MetricFormatter.duration(ride.movingDurationMillis), null),
                Triple(stringResource(R.string.live_elapsed_time), MetricFormatter.duration(ride.elapsedDurationMillis), null),
                Triple(stringResource(R.string.live_average_speed), avg.value, avg.unit),
                Triple(stringResource(R.string.live_max_speed), max.value, max.unit),
                if (ride.trackingMode == TrackingMode.SENSORS_ONLY) {
                    cadenceTile(ride.cadenceRpm, active)
                } else {
                    elevationTile(ride.elevationGainMeters, units)
                },
            ) + if (ride.trackingMode == TrackingMode.HYBRID) listOf(cadenceTile(ride.cadenceRpm, active)) else emptyList(),
        )

        MapPlaceholder(message = stringResource(R.string.live_map_unavailable), height = 120.dp)

        VeloPrimaryButton(
            text = stringResource(if (active) R.string.live_pause else R.string.live_resume),
            onClick = if (active) onPause else onResume,
            enabled = !state.commandInProgress,
            icon = if (active) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
        )
        OutlinedButton(
            onClick = { confirmFinish = true },
            enabled = !state.commandInProgress,
            modifier = Modifier.fillMaxWidth().heightIn(min = spacing.largeTouchTarget),
        ) { Text(stringResource(R.string.live_finish)) }
    }

    if (confirmFinish) {
        AlertDialog(
            onDismissRequest = { confirmFinish = false },
            title = { Text(stringResource(R.string.live_finish_confirm_title)) },
            text = { Text(stringResource(R.string.live_finish_confirm_message)) },
            confirmButton = {
                TextButton(onClick = { confirmFinish = false; onFinish() }) { Text(stringResource(R.string.live_finish_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmFinish = false }) { Text(stringResource(R.string.live_keep_riding)) }
            },
        )
    }
}

@Composable
private fun RideSummary(state: LiveRideUiState.Finished, onDone: () -> Unit, onViewRide: ((String) -> Unit)?, modifier: Modifier) {
    val ride = state.ride
    val units = state.unitSystem
    val spacing = VeloTheme.spacing
    val distance = MetricFormatter.distance(ride.totalDistanceMeters, units)
    val avg = MetricFormatter.speed(ride.averageSpeedMps, units)
    val max = MetricFormatter.speed(ride.maxSpeedMps, units)
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.screenHorizontal, vertical = spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.lg),
    ) {
        Text(
            stringResource(R.string.live_summary_title),
            style = MaterialTheme.typography.headlineLarge,
            color = VeloTheme.colors.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
        MetricGrid(
            listOf(
                Triple(stringResource(R.string.live_distance), distance.value, distance.unit),
                Triple(stringResource(R.string.live_moving_time), MetricFormatter.duration(ride.movingDurationMillis), null),
                Triple(stringResource(R.string.live_elapsed_time), MetricFormatter.duration(ride.elapsedDurationMillis), null),
                Triple(stringResource(R.string.live_average_speed), avg.value, avg.unit),
                Triple(stringResource(R.string.live_max_speed), max.value, max.unit),
                elevationTile(ride.elevationGainMeters, units),
            ),
        )
        VeloPrimaryButton(text = stringResource(R.string.live_done), onClick = onDone)
        onViewRide?.let { view ->
            OutlinedButton(onClick = { view(ride.id.toString()) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.live_view_details))
            }
        }
    }
}

@Composable
private fun elevationTile(meters: Double, units: UnitSystem): Triple<String, String, String?> {
    val gain = MetricFormatter.elevation(meters.coerceAtLeast(0.0), units)
    return Triple(stringResource(R.string.live_elevation_gain), gain.value, gain.unit)
}

/** Cadence, or a dash when no crank data is arriving (never a fake zero). */
@Composable
private fun cadenceTile(rpm: Int?, active: Boolean): Triple<String, String, String?> = Triple(
    stringResource(R.string.live_cadence),
    rpm?.takeIf { active }?.toString() ?: stringResource(R.string.live_no_value),
    stringResource(R.string.live_unit_rpm),
)

@Composable
private fun MetricGrid(tiles: List<Triple<String, String, String?>>) {
    VeloCard(Modifier.fillMaxWidth()) {
        tiles.chunked(2).forEachIndexed { index, row ->
            Row(Modifier.fillMaxWidth().padding(top = if (index == 0) 0.dp else VeloTheme.spacing.lg)) {
                row.forEach { (label, value, unit) ->
                    MetricTile(label = label, value = value, unit = unit, modifier = Modifier.weight(1f))
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Notice(title: String?, message: String) {
    VeloCard(Modifier.fillMaxWidth()) {
        title?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = VeloTheme.colors.textPrimary) }
        Text(message, style = MaterialTheme.typography.bodyMedium, color = VeloTheme.colors.textSecondary)
    }
}

private fun GpsSignal.label() = when (this) {
    GpsSignal.OFF -> R.string.live_gps_off
    GpsSignal.ACQUIRING -> R.string.live_gps_acquiring
    GpsSignal.GOOD -> R.string.live_gps_good
    GpsSignal.WEAK -> R.string.live_gps_weak
    GpsSignal.LOST -> R.string.live_gps_lost
}

private fun GpsSignal.level() = when (this) {
    GpsSignal.GOOD -> StatusLevel.OK
    GpsSignal.OFF -> StatusLevel.UNAVAILABLE
    else -> StatusLevel.WARNING
}

private fun SensorSignal.label() = when (this) {
    SensorSignal.OFF -> R.string.live_sensor_off
    SensorSignal.BLUETOOTH_UNAVAILABLE -> R.string.live_sensor_bluetooth
    SensorSignal.CONNECTING -> R.string.live_sensor_connecting
    SensorSignal.RECONNECTING -> R.string.live_sensor_reconnecting
    SensorSignal.NO_DATA -> R.string.live_sensor_no_data
    SensorSignal.RECEIVING -> R.string.live_sensor_receiving
}

private fun SensorSignal.level() = when (this) {
    SensorSignal.RECEIVING -> StatusLevel.OK
    SensorSignal.OFF -> StatusLevel.UNAVAILABLE
    else -> StatusLevel.WARNING
}

private fun LiveRideMessage.label() = when (this) {
    LiveRideMessage.LOCATION_UNAVAILABLE -> R.string.live_location_unavailable
    LiveRideMessage.SAVE_FAILED -> R.string.live_save_failed
}

@Preview
@Composable
private fun LiveRidePreview() {
    VeloTheme(darkTheme = true) {
        LiveRideScreen(
            uiState = LiveRideUiState.Riding(
                LiveRideState(
                    status = TrackingStatus.ACTIVE, rideId = UUID.randomUUID(), trackingMode = TrackingMode.GPS_ONLY,
                    startedAt = Instant.EPOCH, distanceMeters = 18_420.0, currentSpeedMps = 7.9, averageSpeedMps = 6.8,
                    maxSpeedMps = 12.4, movingDurationMillis = 2_708_000, elapsedDurationMillis = 2_950_000,
                    elevationGainMeters = 142.0, isMoving = true, gpsSignal = GpsSignal.GOOD,
                ),
                UnitSystem.METRIC,
                keepScreenOn = true,
            ),
            onPause = {}, onResume = {}, onFinish = {}, onDone = {}, onOpenRideSetup = {},
        )
    }
}

@Preview
@Composable
private fun RideSummaryPreview() {
    VeloTheme(darkTheme = false) {
        LiveRideScreen(
            uiState = LiveRideUiState.Finished(
                RideSession.start(UUID.randomUUID(), Instant.EPOCH, TrackingMode.GPS_ONLY)
                    .copy(totalDistanceMeters = 24_600.0, movingDurationMillis = 3_480_000, elapsedDurationMillis = 3_900_000, averageSpeedMps = 7.07, maxSpeedMps = 13.2, elevationGainMeters = 210.0),
                UnitSystem.METRIC,
            ),
            onPause = {}, onResume = {}, onFinish = {}, onDone = {}, onOpenRideSetup = {},
        )
    }
}
