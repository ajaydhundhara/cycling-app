package com.velo.feature.ridedetails

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.velo.core.common.MetricFormatter
import com.velo.core.common.UnitConversions
import com.velo.core.designsystem.component.EmptyState
import com.velo.core.designsystem.component.MetricTile
import com.velo.core.designsystem.component.SectionHeader
import com.velo.core.designsystem.component.StatusLevel
import com.velo.core.designsystem.component.StatusPill
import com.velo.core.designsystem.component.TimeSeriesChart
import com.velo.core.designsystem.component.VeloCard
import com.velo.core.designsystem.theme.VeloTheme
import com.velo.core.model.MeasurementSource
import com.velo.core.model.RideSensorSample
import com.velo.core.model.RideSession
import com.velo.core.model.RideStatus
import com.velo.core.model.RideTrackPoint
import com.velo.core.model.TrackingMode
import com.velo.core.model.UnitSystem
import com.velo.domain.analytics.RideTotals
import com.velo.domain.calculation.route.RouteShapeBuilder
import com.velo.domain.calculation.series.ChartSeries
import com.velo.domain.calculation.series.RideChartsBuilder
import com.velo.domain.calculation.series.SpeedSource
import com.velo.domain.usecase.RideDetails
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val NO_VALUE = "–"

/** What the details screen can ask its host to do. */
internal data class RideDetailsActions(
    val onBack: () -> Unit,
    val onExport: (String) -> Unit,
    val onDelete: () -> Unit,
    val onMessageShown: () -> Unit,
)

@Composable
internal fun RideDetailsRoute(onBack: () -> Unit, onExportRide: (String) -> Unit, viewModel: RideDetailsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    LaunchedEffect(deleted) { if (deleted) onBack() }
    RideDetailsScreen(
        state = state,
        actions = RideDetailsActions(onBack, onExportRide, viewModel::delete, viewModel::onMessageShown),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RideDetailsScreen(
    state: RideDetailsUiState,
    actions: RideDetailsActions,
    modifier: Modifier = Modifier,
    zone: ZoneId = ZoneId.systemDefault(),
) {
    val snackbar = remember { SnackbarHostState() }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val ready = state as? RideDetailsUiState.Ready
    val messageText = ready?.message?.let {
        stringResource(
            when (it) {
                RideDetailsMessage.STILL_RECORDING -> R.string.details_delete_recording
                RideDetailsMessage.DELETE_FAILED -> R.string.details_delete_failed
            },
        )
    }
    LaunchedEffect(messageText) {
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
                title = { Text(stringResource(R.string.details_title)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.details_back))
                    }
                },
                actions = {
                    if (ready != null && !ready.details.isRecording) {
                        IconButton(onClick = { actions.onExport(ready.details.ride.id.toString()) }) {
                            Icon(Icons.Outlined.FileUpload, contentDescription = stringResource(R.string.details_export))
                        }
                        IconButton(onClick = { confirmDelete = true }, enabled = !ready.deleting) {
                            Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.details_delete))
                        }
                    }
                },
                windowInsets = WindowInsets(0),
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        when (state) {
            RideDetailsUiState.Loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            RideDetailsUiState.NotFound -> Box(Modifier.fillMaxSize().padding(padding).padding(VeloTheme.spacing.screenHorizontal)) {
                EmptyState(
                    icon = Icons.Outlined.Route,
                    title = stringResource(R.string.details_not_found_title),
                    message = stringResource(R.string.details_not_found_message),
                )
            }
            is RideDetailsUiState.Ready -> DetailsContent(state, zone, Modifier.padding(padding))
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.details_delete_title)) },
            text = { Text(stringResource(R.string.details_delete_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    actions.onDelete()
                }) { Text(stringResource(R.string.details_delete_confirm), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.details_cancel)) } },
        )
    }
}

@Composable
private fun DetailsContent(state: RideDetailsUiState.Ready, zone: ZoneId, modifier: Modifier) {
    val spacing = VeloTheme.spacing
    val locale = LocalConfiguration.current.locales[0]
    val details = state.details
    val units = state.unitSystem
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = spacing.screenHorizontal, vertical = spacing.lg),
        verticalArrangement = Arrangement.spacedBy(spacing.lg),
    ) {
        item(key = "header") { Header(details.ride, zone, locale) }
        item(key = "metrics") { MetricsCard(details.ride, units, locale) }
        item(key = "route") { RouteCard(details) }
        details.charts.speed?.let { series ->
            item(key = "speed") { SpeedChartCard(series, details.charts.speedSource, units, locale) }
        }
        details.charts.elevation?.let { series ->
            item(key = "elevation") { ElevationChartCard(series, units, locale) }
        }
        details.charts.cadence?.let { series ->
            item(key = "cadence") { CadenceChartCard(series, locale) }
        }
        if (details.charts.isEmpty) {
            item(key = "no-charts") { NoteCard(stringResource(R.string.details_no_charts)) }
        }
        item(key = "info") { InfoCard(details) }
    }
}

@Composable
private fun Header(ride: RideSession, zone: ZoneId, locale: Locale) {
    val start = ride.startedAt.atZone(zone)
    val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
    val timeRange = ride.endedAt?.let {
        stringResource(R.string.details_time_range, time.format(start), time.format(it.atZone(zone)))
    } ?: time.format(start)
    Column(verticalArrangement = Arrangement.spacedBy(VeloTheme.spacing.xs)) {
        Text(
            DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale).format(start),
            style = MaterialTheme.typography.headlineSmall,
            color = VeloTheme.colors.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
        Text(timeRange, style = MaterialTheme.typography.bodyMedium, color = VeloTheme.colors.textSecondary)
        when (ride.status) {
            RideStatus.INTERRUPTED -> {
                StatusPill(stringResource(R.string.details_interrupted), StatusLevel.WARNING, Modifier.padding(top = VeloTheme.spacing.sm))
                Text(stringResource(R.string.details_interrupted_note), style = MaterialTheme.typography.bodySmall, color = VeloTheme.colors.textSecondary)
            }
            RideStatus.ACTIVE, RideStatus.PAUSED ->
                StatusPill(stringResource(R.string.details_recording), StatusLevel.OK, Modifier.padding(top = VeloTheme.spacing.sm))
            RideStatus.COMPLETED -> Unit
        }
    }
}

@Composable
private fun MetricsCard(ride: RideSession, units: UnitSystem, locale: Locale) {
    val spacing = VeloTheme.spacing
    // Weighted rule (distance ÷ moving time), "–" without moving time; the same as Progress and History.
    val totals = RideTotals.of(ride)
    val distance = MetricFormatter.distance(totals.distanceMeters, units, locale)
    val average = totals.averageSpeedMps?.let { MetricFormatter.speed(it, units, locale) }
    val max = MetricFormatter.speed(totals.maxSpeedMps, units, locale)
    VeloCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.lg)) {
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                MetricTile(stringResource(R.string.details_distance), distance.value, distance.unit, Modifier.weight(1f))
                MetricTile(stringResource(R.string.details_moving_time), MetricFormatter.duration(totals.movingDurationMillis), null, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                MetricTile(stringResource(R.string.details_average_speed), average?.value ?: NO_VALUE, average?.unit ?: MetricFormatter.speedUnit(units), Modifier.weight(1f))
                MetricTile(stringResource(R.string.details_max_speed), max.value, max.unit, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
                MetricTile(stringResource(R.string.details_elapsed_time), MetricFormatter.duration(totals.elapsedDurationMillis), null, Modifier.weight(1f))
                MetricTile(
                    stringResource(R.string.details_elevation_gain),
                    MetricFormatter.elevation(totals.elevationGainMeters, units, locale).value,
                    MetricFormatter.elevationUnit(units),
                    Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun RouteCard(details: RideDetails) {
    val spacing = VeloTheme.spacing
    val route = details.route
    VeloCard(Modifier.fillMaxWidth()) {
        SectionHeader(title = stringResource(R.string.details_route))
        if (route == null) {
            Text(
                stringResource(
                    if (details.ride.trackingMode == TrackingMode.SENSORS_ONLY) R.string.details_no_route_sensors else R.string.details_no_route,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = VeloTheme.colors.textSecondary,
                modifier = Modifier.padding(top = spacing.sm),
            )
        } else {
            val extentKm = maxOf(route.widthMeters, route.heightMeters) / 1000.0
            val segmentsText = pluralStringResource(R.plurals.details_route_segments, route.segments.size, route.segments.size)
            RouteCanvas(
                shape = route,
                contentDescription = stringResource(R.string.details_route_description, String.format(Locale.ROOT, "%.1f", extentKm), segmentsText),
                modifier = Modifier.padding(top = spacing.sm),
            )
            Row(Modifier.padding(top = spacing.sm), horizontalArrangement = Arrangement.spacedBy(spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                LegendDot(VeloTheme.colors.positive, stringResource(R.string.details_route_start))
                LegendDot(VeloTheme.colors.textPrimary, stringResource(R.string.details_route_end))
            }
            Text(
                stringResource(R.string.details_route_note, segmentsText),
                style = MaterialTheme.typography.bodySmall,
                color = VeloTheme.colors.textSecondary,
                modifier = Modifier.padding(top = spacing.xs),
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(VeloTheme.spacing.xs)) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Text(label, style = MaterialTheme.typography.labelMedium, color = VeloTheme.colors.textSecondary)
    }
}

@Composable
private fun ChartCard(title: String, note: String?, content: @Composable () -> Unit) {
    VeloCard(Modifier.fillMaxWidth()) {
        SectionHeader(title = title)
        Box(Modifier.padding(top = VeloTheme.spacing.sm)) { content() }
        note?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = VeloTheme.colors.textSecondary, modifier = Modifier.padding(top = VeloTheme.spacing.sm))
        }
    }
}

@Composable
private fun SpeedChartCard(series: ChartSeries, source: SpeedSource?, units: UnitSystem, locale: Locale) {
    val values = series.values.map { v -> v?.let { UnitConversions.speedFromMps(it, units) } }
    val max = UnitConversions.speedFromMps(series.max, units)
    val unit = MetricFormatter.speedUnit(units)
    fun f(v: Double) = String.format(locale, "%.1f", v)
    val end = MetricFormatter.duration(series.durationMillis)
    ChartCard(
        title = stringResource(R.string.details_speed_chart),
        note = source?.let {
            stringResource(
                when (it) {
                    SpeedSource.GPS -> R.string.details_speed_source_gps
                    SpeedSource.SENSOR -> R.string.details_speed_source_sensor
                    SpeedSource.SENSOR_AND_GPS -> R.string.details_speed_source_mixed
                },
            )
        },
    ) {
        TimeSeriesChart(
            values = values,
            yMin = 0.0,
            yMax = max,
            contentDescription = stringResource(
                R.string.details_chart_description,
                stringResource(R.string.details_speed_chart),
                end,
                "${f(UnitConversions.speedFromMps(series.min, units))} $unit",
                "${f(max)} $unit",
            ),
            topLabel = "${f(max)} $unit",
            bottomLabel = "0",
            startLabel = "0:00",
            endLabel = end,
        )
    }
}

@Composable
private fun ElevationChartCard(series: ChartSeries, units: UnitSystem, locale: Locale) {
    fun f(v: Double) = MetricFormatter.elevation(v, units, locale).let { "${it.value} ${it.unit}" }
    val end = MetricFormatter.duration(series.durationMillis)
    ChartCard(title = stringResource(R.string.details_elevation_chart), note = stringResource(R.string.details_elevation_note)) {
        TimeSeriesChart(
            values = series.values,
            yMin = series.min,
            yMax = series.max,
            contentDescription = stringResource(R.string.details_chart_description, stringResource(R.string.details_elevation_chart), end, f(series.min), f(series.max)),
            topLabel = f(series.max),
            bottomLabel = f(series.min),
            startLabel = "0:00",
            endLabel = end,
        )
    }
}

@Composable
private fun CadenceChartCard(series: ChartSeries, locale: Locale) {
    val unit = stringResource(R.string.details_unit_rpm)
    fun f(v: Double) = String.format(locale, "%.0f %s", v, unit)
    val end = MetricFormatter.duration(series.durationMillis)
    ChartCard(title = stringResource(R.string.details_cadence_chart), note = stringResource(R.string.details_cadence_note)) {
        TimeSeriesChart(
            values = series.values,
            yMin = 0.0,
            yMax = series.max,
            contentDescription = stringResource(R.string.details_chart_description, stringResource(R.string.details_cadence_chart), end, f(series.min), f(series.max)),
            topLabel = f(series.max),
            bottomLabel = "0",
            startLabel = "0:00",
            endLabel = end,
        )
    }
}

@Composable
private fun NoteCard(text: String) {
    VeloCard(Modifier.fillMaxWidth()) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = VeloTheme.colors.textSecondary)
    }
}

@Composable
private fun InfoCard(details: RideDetails) {
    val mode = stringResource(
        when (details.ride.trackingMode) {
            TrackingMode.GPS_ONLY -> R.string.details_mode_gps
            TrackingMode.SENSORS_ONLY -> R.string.details_mode_sensors
            TrackingMode.HYBRID -> R.string.details_mode_hybrid
        },
    )
    VeloCard(Modifier.fillMaxWidth()) {
        SectionHeader(title = stringResource(R.string.details_recording_info))
        Column(Modifier.padding(top = VeloTheme.spacing.sm), verticalArrangement = Arrangement.spacedBy(VeloTheme.spacing.xs)) {
            InfoLine(stringResource(R.string.details_tracking_mode), mode)
            InfoLine(stringResource(R.string.details_gps_points), details.trackPointCount.toString())
            InfoLine(stringResource(R.string.details_sensor_samples), details.sensorSampleCount.toString())
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = VeloTheme.colors.textSecondary, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = VeloTheme.colors.textPrimary)
    }
}

/** Preview and test data only, never used in production. */
internal object RideDetailsPreviewData {
    val zone: ZoneId = ZoneId.of("Europe/Berlin")

    fun details(
        status: RideStatus = RideStatus.COMPLETED,
        mode: TrackingMode = TrackingMode.HYBRID,
        withPoints: Boolean = true,
        withSamples: Boolean = true,
    ): RideDetails {
        val start = Instant.parse("2026-06-09T16:00:00Z")
        val id = UUID.nameUUIDFromBytes("preview".toByteArray())
        val minutes = 62L
        val ride = RideSession.start(id, start, mode).copy(
            status = status,
            endedAt = start.plusSeconds(minutes * 60 + 300),
            totalDistanceMeters = 24_600.0,
            movingDurationMillis = minutes * 60_000,
            elapsedDurationMillis = minutes * 60_000 + 300_000,
            averageSpeedMps = 24_600.0 / (minutes * 60),
            maxSpeedMps = 11.2,
            elevationGainMeters = 182.0,
            gpsPointCount = if (withPoints) 3_720 else 0,
        )
        // A loop of 3 720 one-second points with a pause in the middle (two segments).
        val points = if (!withPoints) emptyList() else (0 until 3_720).map { i ->
            val a = 2 * PI * i / 3_720
            RideTrackPoint(
                rideId = id, latitude = 52.52 + 0.03 * sin(a) + 0.01 * sin(3 * a), longitude = 13.40 + 0.05 * cos(a),
                altitudeMeters = 40.0 + 25 * sin(2 * a), accuracyMeters = 4f, speedMps = 6.6 + 1.5 * sin(5 * a),
                recordedAt = start.plusSeconds(i.toLong() + if (i >= 1_800) 300 else 0), source = MeasurementSource.GPS,
                segment = if (i >= 1_800) 1 else 0,
            )
        }
        val samples = if (!withSamples) emptyList() else (0 until 3_720).map { i ->
            RideSensorSample(rideId = id, sensorId = null, recordedAt = start.plusSeconds(i.toLong()), speedMps = null, cadenceRpm = if (i % 300 < 40) 0 else 84 + i % 7, heartRateBpm = null)
        }
        return RideDetails(
            ride = ride,
            route = RouteShapeBuilder.build(points),
            charts = RideChartsBuilder.build(start, ride.endedAt!!, points, samples),
            trackPointCount = points.size,
            trackSegmentCount = points.map { it.segment }.distinct().size,
            sensorSampleCount = samples.size,
        )
    }
}

private val previewActions = RideDetailsActions(onBack = {}, onExport = {}, onDelete = {}, onMessageShown = {})

@Preview(heightDp = 1800)
@Composable
private fun RideDetailsPreview() {
    VeloTheme(darkTheme = true) {
        RideDetailsScreen(RideDetailsUiState.Ready(RideDetailsPreviewData.details(), UnitSystem.METRIC), previewActions, zone = RideDetailsPreviewData.zone)
    }
}

@Preview
@Composable
private fun RideDetailsSensorsOnlyPreview() {
    VeloTheme(darkTheme = false) {
        RideDetailsScreen(
            RideDetailsUiState.Ready(RideDetailsPreviewData.details(RideStatus.INTERRUPTED, TrackingMode.SENSORS_ONLY, withPoints = false), UnitSystem.IMPERIAL),
            previewActions,
            zone = RideDetailsPreviewData.zone,
        )
    }
}
