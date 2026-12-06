package com.velo.feature.export

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.velo.core.common.MetricFormatter
import com.velo.core.designsystem.component.SectionHeader
import com.velo.core.designsystem.component.VeloCard
import com.velo.core.designsystem.component.VeloPrimaryButton
import com.velo.core.designsystem.theme.VeloTheme
import com.velo.core.model.RideSession
import com.velo.core.model.RideStatus
import com.velo.core.model.TrackingMode
import com.velo.domain.usecase.ExportBlocker
import com.velo.domain.usecase.ExportFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import java.util.UUID

/** `ACTION_CREATE_DOCUMENT` with a MIME type chosen per launch (the stock contract fixes it at creation). */
internal class CreateDocument : ActivityResultContract<DocumentRequest, Uri?>() {
    override fun createIntent(context: Context, input: DocumentRequest): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType(input.mimeType)
            .putExtra(Intent.EXTRA_TITLE, input.fileName)

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
        intent?.data.takeIf { resultCode == Activity.RESULT_OK }
}

internal data class ExportActions(
    val onBack: () -> Unit = {},
    val onSelectFormat: (ExportFormat) -> Unit = {},
    val onSelectScope: (ScopeType) -> Unit = {},
    val onSelectRange: (LocalDate, LocalDate) -> Unit = { _, _ -> },
    val onSelectRide: (UUID) -> Unit = {},
    val onExport: () -> Unit = {},
    val onMessageShown: () -> Unit = {},
)

@Composable
internal fun ExportRoute(onBack: () -> Unit, viewModel: ExportViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var pickerMissing by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(CreateDocument()) { uri -> viewModel.onDocumentChosen(uri?.toString()) }
    ExportScreen(
        state = state,
        pickerMissing = pickerMissing,
        actions = ExportActions(
            onBack = onBack,
            onSelectFormat = viewModel::selectFormat,
            onSelectScope = viewModel::selectScope,
            onSelectRange = viewModel::selectRange,
            onSelectRide = viewModel::selectRide,
            onExport = {
                viewModel.documentRequest()?.let { request ->
                    try {
                        launcher.launch(request)
                    } catch (_: ActivityNotFoundException) {
                        pickerMissing = true
                    }
                }
            },
            onMessageShown = {
                pickerMissing = false
                viewModel.onMessageShown()
            },
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExportScreen(state: ExportUiState, actions: ExportActions, modifier: Modifier = Modifier, pickerMissing: Boolean = false) {
    val snackbar = remember { SnackbarHostState() }
    val messageText = state.message?.let { message ->
        when (message) {
            is ExportMessage.Done -> pluralStringResource(R.plurals.export_done, message.rides, message.rides)
            ExportMessage.Failed -> stringResource(R.string.export_failed)
        }
    } ?: if (pickerMissing) stringResource(R.string.export_picker_unavailable) else null
    LaunchedEffect(messageText) {
        if (messageText != null) {
            snackbar.showSnackbar(messageText)
            actions.onMessageShown()
        }
    }
    var showRangePicker by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.export_title)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.export_back))
                    }
                },
                windowInsets = WindowInsets(0),
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        ExportContent(state, actions, onChooseDates = { showRangePicker = true }, Modifier.padding(padding))
    }
    if (showRangePicker) {
        RangePickerDialog(
            initial = state.selection.range,
            onDismiss = { showRangePicker = false },
            onConfirm = { first, last ->
                showRangePicker = false
                actions.onSelectRange(first, last)
            },
        )
    }
}

@Composable
private fun ExportContent(state: ExportUiState, actions: ExportActions, onChooseDates: () -> Unit, modifier: Modifier) {
    val spacing = VeloTheme.spacing
    val locale = LocalConfiguration.current.locales[0]
    val selection = state.selection
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = spacing.screenHorizontal, vertical = spacing.lg),
        verticalArrangement = Arrangement.spacedBy(spacing.lg),
    ) {
        item(key = "intro") {
            Text(stringResource(R.string.export_intro), style = MaterialTheme.typography.bodyMedium, color = VeloTheme.colors.textSecondary)
        }
        item(key = "format") {
            VeloCard(Modifier.fillMaxWidth()) {
                SectionHeader(title = stringResource(R.string.export_format))
                Column(Modifier.selectableGroup()) {
                    ExportFormat.entries.forEach { format ->
                        Choice(
                            title = stringResource(format.title),
                            description = stringResource(format.description),
                            selected = selection.format == format,
                            onClick = { actions.onSelectFormat(format) },
                        )
                    }
                }
            }
        }
        item(key = "scope") {
            VeloCard(Modifier.fillMaxWidth()) {
                SectionHeader(title = stringResource(R.string.export_scope))
                Column(Modifier.selectableGroup()) {
                    ScopeType.entries.forEach { type ->
                        Choice(
                            title = stringResource(type.title),
                            description = null,
                            selected = selection.scopeType == type,
                            onClick = { actions.onSelectScope(type) },
                        )
                    }
                }
                when (selection.scopeType) {
                    ScopeType.DATE_RANGE -> Column(Modifier.padding(top = spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
                        val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
                        OutlinedButton(onClick = onChooseDates) {
                            Text(
                                selection.range?.let { stringResource(R.string.export_range_value, dateFormat.format(it.first), dateFormat.format(it.second)) }
                                    ?: stringResource(R.string.export_choose_dates),
                            )
                        }
                        Text(stringResource(R.string.export_range_hint), style = MaterialTheme.typography.bodySmall, color = VeloTheme.colors.textSecondary)
                    }
                    ScopeType.SINGLE_RIDE -> Text(
                        stringResource(if (state.rides.isEmpty()) R.string.export_no_rides_saved else R.string.export_choose_ride),
                        style = MaterialTheme.typography.bodySmall,
                        color = VeloTheme.colors.textSecondary,
                        modifier = Modifier.padding(top = spacing.sm),
                    )
                    ScopeType.ALL -> Unit
                }
            }
        }
        item(key = "plan") { PlanCard(state, actions) }
        if (selection.scopeType == ScopeType.SINGLE_RIDE) {
            items(state.rides, key = { it.id }) { ride ->
                RideChoice(ride, selected = ride.id == selection.rideId, state, locale) { actions.onSelectRide(ride.id) }
            }
        }
    }
}

@Composable
private fun PlanCard(state: ExportUiState, actions: ExportActions) {
    val spacing = VeloTheme.spacing
    val plan = state.plan
    VeloCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            if (plan != null) {
                val blocker = plan.blocker
                if (blocker != null) {
                    Text(stringResource(blocker.message), style = MaterialTheme.typography.bodyMedium, color = VeloTheme.colors.warning)
                } else {
                    val exported = plan.rides.size - plan.ridesWithoutRoute
                    val summary = buildString {
                        append(pluralStringResource(R.plurals.export_plan_rides, exported, exported))
                        if (plan.format.needsRoute) {
                            val points = plan.pointCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                            append(" · ").append(pluralStringResource(R.plurals.export_plan_points, points, points))
                        }
                    }
                    Text(summary, style = MaterialTheme.typography.titleMedium, color = VeloTheme.colors.textPrimary)
                    if (plan.ridesWithoutRoute > 0) {
                        Text(
                            pluralStringResource(R.plurals.export_plan_without_route, plan.ridesWithoutRoute, plan.ridesWithoutRoute),
                            style = MaterialTheme.typography.bodySmall,
                            color = VeloTheme.colors.textSecondary,
                        )
                    }
                    Text(stringResource(R.string.export_file_name, plan.suggestedFileName), style = MaterialTheme.typography.bodySmall, color = VeloTheme.colors.textSecondary)
                }
            }
            VeloPrimaryButton(
                text = stringResource(if (state.exporting) R.string.export_in_progress else R.string.export_action),
                onClick = actions.onExport,
                icon = Icons.Outlined.IosShare,
                enabled = state.canExport,
            )
        }
    }
}

@Composable
private fun RideChoice(ride: RideSession, selected: Boolean, state: ExportUiState, locale: Locale, onClick: () -> Unit) {
    val whenText = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withLocale(locale).withZone(ZoneId.systemDefault()).format(ride.startedAt)
    val distance = MetricFormatter.distance(ride.totalDistanceMeters, state.unitSystem, locale)
    val notes = buildList {
        if (ride.status == RideStatus.INTERRUPTED) add(stringResource(R.string.export_ride_interrupted))
        if (ride.gpsPointCount == 0) add(stringResource(R.string.export_ride_no_route))
    }
    VeloCard(Modifier.fillMaxWidth()) {
        Choice(
            title = stringResource(R.string.export_ride_item, whenText, distance.value, distance.unit),
            description = notes.takeIf { it.isNotEmpty() }?.joinToString(" · "),
            selected = selected,
            onClick = onClick,
        )
    }
}

@Composable
private fun Choice(title: String, description: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = VeloTheme.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.padding(start = VeloTheme.spacing.md)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = VeloTheme.colors.textPrimary)
            description?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = VeloTheme.colors.textSecondary) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RangePickerDialog(initial: Pair<LocalDate, LocalDate>?, onDismiss: () -> Unit, onConfirm: (LocalDate, LocalDate) -> Unit) {
    // The Material date picker works in UTC milliseconds at midnight; converting with UTC keeps the
    // chosen calendar dates exact. They are applied in the user's zone by the export plan.
    fun LocalDate.millis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    fun Long.date() = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
    val pickerState = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initial?.first?.millis(),
        initialSelectedEndDateMillis = initial?.second?.millis(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            val start = pickerState.selectedStartDateMillis
            TextButton(enabled = start != null, onClick = {
                val first = start!!.date()
                onConfirm(first, pickerState.selectedEndDateMillis?.date() ?: first)
            }) { Text(stringResource(R.string.export_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.export_cancel)) } },
    ) {
        DateRangePicker(state = pickerState, title = { Text(stringResource(R.string.export_date_picker_title), Modifier.padding(16.dp)) })
    }
}

private val ExportFormat.title: Int
    get() = when (this) {
        ExportFormat.GPX -> R.string.export_format_gpx
        ExportFormat.RIDE_SUMMARY_CSV -> R.string.export_format_summary
        ExportFormat.TRACK_POINTS_CSV -> R.string.export_format_points
    }

private val ExportFormat.description: Int
    get() = when (this) {
        ExportFormat.GPX -> R.string.export_format_gpx_desc
        ExportFormat.RIDE_SUMMARY_CSV -> R.string.export_format_summary_desc
        ExportFormat.TRACK_POINTS_CSV -> R.string.export_format_points_desc
    }

private val ScopeType.title: Int
    get() = when (this) {
        ScopeType.ALL -> R.string.export_scope_all
        ScopeType.DATE_RANGE -> R.string.export_scope_range
        ScopeType.SINGLE_RIDE -> R.string.export_scope_ride
    }

private val ExportBlocker.message: Int
    get() = when (this) {
        ExportBlocker.NO_RIDES -> R.string.export_blocker_no_rides
        ExportBlocker.NO_ROUTE -> R.string.export_blocker_no_route
        ExportBlocker.INVALID_RANGE -> R.string.export_blocker_invalid_range
        ExportBlocker.RIDE_NOT_FOUND -> R.string.export_blocker_ride_not_found
    }

@Preview(name = "Export – one ride")
@Composable
private fun ExportPreview() {
    val ride = RideSession.start(UUID.nameUUIDFromBytes("x".toByteArray()), Instant.parse("2026-06-01T07:30:00Z"), TrackingMode.GPS_ONLY)
        .copy(status = RideStatus.COMPLETED, totalDistanceMeters = 24_600.0, gpsPointCount = 3_100)
    VeloTheme(darkTheme = true) {
        ExportScreen(
            ExportUiState(selection = ExportSelection(scopeType = ScopeType.SINGLE_RIDE, rideId = ride.id), rides = listOf(ride)),
            ExportActions(),
        )
    }
}
