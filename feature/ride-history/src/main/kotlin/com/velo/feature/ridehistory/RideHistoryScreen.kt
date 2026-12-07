package com.velo.feature.ridehistory

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.velo.core.common.MetricFormatter
import com.velo.core.designsystem.component.DateRangePickerDialog
import com.velo.core.designsystem.component.EmptyState
import com.velo.core.designsystem.component.MetricTile
import com.velo.core.designsystem.component.StatusLevel
import com.velo.core.designsystem.component.StatusPill
import com.velo.core.designsystem.component.VeloCard
import com.velo.core.designsystem.theme.VeloTheme
import com.velo.core.model.CalendarContext
import com.velo.core.model.RideSession
import com.velo.core.model.RideStatus
import com.velo.core.model.TrackingMode
import com.velo.core.model.UnitSystem
import com.velo.domain.analytics.RideTotals
import com.velo.domain.usecase.HistoryFilter
import com.velo.domain.usecase.HistorySection
import com.velo.domain.usecase.RideHistory
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import java.util.UUID

private const val NO_VALUE = "–"

@Composable
internal fun RideHistoryRoute(onOpenRide: (String) -> Unit, viewModel: RideHistoryViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    RideHistoryScreen(state, onSelectFilter = viewModel::selectFilter, onOpenRide = onOpenRide)
}

@Composable
internal fun RideHistoryScreen(
    state: RideHistoryUiState,
    onSelectFilter: (HistoryFilter) -> Unit,
    onOpenRide: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = VeloTheme.spacing
    val locale = LocalConfiguration.current.locales[0]
    var showRangePicker by rememberSaveable { mutableStateOf(false) }
    val ready = state as? RideHistoryUiState.Ready
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = spacing.screenHorizontal, vertical = spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        item(key = "title") {
            Text(
                stringResource(R.string.history_title),
                style = MaterialTheme.typography.headlineLarge,
                color = VeloTheme.colors.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
        }
        item(key = "filters") {
            FilterRow(
                selected = ready?.history?.filter ?: HistoryFilter.Last7Days,
                dates = ready?.history?.dates,
                locale = locale,
                onSelect = onSelectFilter,
                onChooseDates = { showRangePicker = true },
            )
        }
        when (state) {
            RideHistoryUiState.Loading -> item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(spacing.xl), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            is RideHistoryUiState.Ready -> {
                val history = state.history
                if (history.sections.isEmpty()) {
                    item(key = "empty") {
                        EmptyState(
                            icon = Icons.Outlined.History,
                            title = stringResource(if (history.hasAnyRides) R.string.history_none_in_period_title else R.string.history_empty_title),
                            message = stringResource(if (history.hasAnyRides) R.string.history_none_in_period_message else R.string.history_empty_message),
                        )
                    }
                } else {
                    item(key = "summary") { SummaryCard(history.totals, state.unitSystem, locale) }
                    history.sections.forEach { section ->
                        item(key = "month-${section.month}") { MonthHeader(section, locale) }
                        items(section.rides, key = { it.id.toString() }) { ride ->
                            RideRow(ride, history.calendar.zone, state.unitSystem, locale, onClick = { onOpenRide(ride.id.toString()) })
                        }
                    }
                }
            }
        }
    }
    if (showRangePicker) {
        val custom = ready?.history?.filter as? HistoryFilter.Custom
        DateRangePickerDialog(
            initial = custom?.let { it.first to it.last },
            title = stringResource(R.string.history_date_picker_title),
            confirmLabel = stringResource(R.string.history_ok),
            dismissLabel = stringResource(R.string.history_cancel),
            onDismiss = { showRangePicker = false },
            onConfirm = { first, last ->
                showRangePicker = false
                onSelectFilter(HistoryFilter.Custom(first, last))
            },
        )
    }
}

@Composable
private fun FilterRow(
    selected: HistoryFilter,
    dates: ClosedRange<LocalDate>?,
    locale: Locale,
    onSelect: (HistoryFilter) -> Unit,
    onChooseDates: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(VeloTheme.spacing.sm),
    ) {
        listOf(
            HistoryFilter.Last7Days to R.string.history_filter_7_days,
            HistoryFilter.Last30Days to R.string.history_filter_30_days,
            HistoryFilter.All to R.string.history_filter_all,
        ).forEach { (filter, label) ->
            FilterChip(selected = selected == filter, onClick = { onSelect(filter) }, label = { Text(stringResource(label)) })
        }
        val custom = selected is HistoryFilter.Custom
        val customLabel = if (custom && dates != null) {
            val format = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
            if (dates.start == dates.endInclusive) {
                format.format(dates.start)
            } else {
                stringResource(R.string.history_range_value, format.format(dates.start), format.format(dates.endInclusive))
            }
        } else {
            stringResource(R.string.history_filter_custom)
        }
        FilterChip(
            selected = custom,
            onClick = onChooseDates,
            label = { Text(customLabel) },
            leadingIcon = { Icon(Icons.Outlined.DateRange, contentDescription = null) },
        )
    }
}

@Composable
private fun SummaryCard(totals: RideTotals, units: UnitSystem, locale: Locale) {
    val spacing = VeloTheme.spacing
    val distance = MetricFormatter.distance(totals.distanceMeters, units, locale)
    val speed = totals.averageSpeedMps?.let { MetricFormatter.speed(it, units, locale) }
    VeloCard(Modifier.fillMaxWidth()) {
        Text(
            pluralStringResource(R.plurals.history_ride_count, totals.rideCount, totals.rideCount),
            style = MaterialTheme.typography.titleMedium,
            color = VeloTheme.colors.textPrimary,
        )
        Row(Modifier.fillMaxWidth().padding(top = spacing.md), horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
            MetricTile(stringResource(R.string.history_distance), distance.value, distance.unit, Modifier.weight(1f))
            MetricTile(stringResource(R.string.history_moving_time), MetricFormatter.duration(totals.movingDurationMillis), null, Modifier.weight(1f))
            MetricTile(stringResource(R.string.history_average_speed), speed?.value ?: NO_VALUE, speed?.unit ?: MetricFormatter.speedUnit(units), Modifier.weight(1f))
        }
    }
}

@Composable
private fun MonthHeader(section: HistorySection, locale: Locale) {
    Text(
        DateTimeFormatter.ofPattern("LLLL yyyy", locale).format(section.month),
        style = MaterialTheme.typography.titleSmall,
        color = VeloTheme.colors.textSecondary,
        modifier = Modifier.padding(top = VeloTheme.spacing.sm).semantics { heading() },
    )
}

@Composable
private fun RideRow(ride: RideSession, zone: ZoneId, units: UnitSystem, locale: Locale, onClick: () -> Unit) {
    val spacing = VeloTheme.spacing
    val start = ride.startedAt.atZone(zone)
    val dateText = DateTimeFormatter.ofPattern("EEE d MMM", locale).format(start)
    val timeText = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(start)
    val distance = MetricFormatter.distance(ride.totalDistanceMeters, units, locale)
    val totals = RideTotals.of(ride)
    val speed = totals.averageSpeedMps?.let { MetricFormatter.speed(it, units, locale) }
    val duration = MetricFormatter.duration(ride.movingDurationMillis)
    val interrupted = ride.status == RideStatus.INTERRUPTED
    val modeLabel = ride.trackingMode.label?.let { stringResource(it) }
    val interruptedLabel = stringResource(R.string.history_interrupted)
    val description = stringResource(
        R.string.history_ride_description,
        "$dateText $timeText",
        "${distance.value} ${distance.unit}",
        duration,
        speed?.let { "${it.value} ${it.unit}" } ?: NO_VALUE,
    ) + listOfNotNull(if (interrupted) interruptedLabel else null, modeLabel).joinToString("") { ", $it" }
    VeloCard(
        // One spoken phrase per ride; the click action is restated because the text is replaced.
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics {
            contentDescription = description
            role = Role.Button
            onClick { onClick(); true }
        },
        onClick = onClick,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$dateText · $timeText",
                style = MaterialTheme.typography.titleMedium,
                color = VeloTheme.colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (interrupted) StatusPill(text = interruptedLabel, level = StatusLevel.WARNING)
        }
        modeLabel?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = VeloTheme.colors.textSecondary)
        }
        Row(Modifier.fillMaxWidth().padding(top = spacing.sm), horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
            MetricTile(stringResource(R.string.history_distance), distance.value, distance.unit, Modifier.weight(1f))
            MetricTile(stringResource(R.string.history_moving_time), duration, null, Modifier.weight(1f))
            MetricTile(stringResource(R.string.history_average_speed), speed?.value ?: NO_VALUE, speed?.unit ?: MetricFormatter.speedUnit(units), Modifier.weight(1f))
        }
    }
}

/** Only modes other than the default are labelled. */
private val TrackingMode.label: Int?
    get() = when (this) {
        TrackingMode.GPS_ONLY -> null
        TrackingMode.SENSORS_ONLY -> R.string.history_mode_sensors
        TrackingMode.HYBRID -> R.string.history_mode_hybrid
    }

/** Preview data only, never used in production. */
internal object RideHistoryPreviewData {
    private val zone: ZoneId = ZoneId.of("Europe/Berlin")
    val calendar = CalendarContext(LocalDateTime.parse("2026-06-10T18:00:00").atZone(zone), DayOfWeek.MONDAY)

    private fun ride(id: String, start: String, km: Double, minutes: Long, status: RideStatus = RideStatus.COMPLETED, mode: TrackingMode = TrackingMode.GPS_ONLY): RideSession {
        val startedAt = Instant.parse(start)
        return RideSession.start(UUID.nameUUIDFromBytes(id.toByteArray()), startedAt, mode).copy(
            status = status,
            endedAt = startedAt.plusSeconds(minutes * 60 + 300),
            totalDistanceMeters = km * 1000,
            movingDurationMillis = minutes * 60_000,
            elapsedDurationMillis = minutes * 60_000 + 300_000,
            averageSpeedMps = km * 1000 / (minutes * 60.0),
        )
    }

    val rides = listOf(
        ride("a", "2026-06-09T16:00:00Z", 24.6, 62),
        ride("b", "2026-06-06T06:30:00Z", 12.0, 30, RideStatus.INTERRUPTED),
        ride("c", "2026-05-28T17:10:00Z", 41.0, 101, mode = TrackingMode.HYBRID),
    )

    fun history(filter: HistoryFilter = HistoryFilter.All, list: List<RideSession> = rides) = RideHistory(
        filter = filter,
        dates = null,
        calendar = calendar,
        sections = list.groupBy { YearMonth.from(it.startedAt.atZone(zone)) }.map { (m, r) -> HistorySection(m, r) },
        totals = RideTotals.of(list),
        hasAnyRides = list.isNotEmpty(),
    )
}

@Preview
@Composable
private fun RideHistoryScreenPreview() {
    VeloTheme(darkTheme = true) {
        RideHistoryScreen(RideHistoryUiState.Ready(RideHistoryPreviewData.history(), UnitSystem.METRIC), onSelectFilter = {}, onOpenRide = {})
    }
}

@Preview
@Composable
private fun RideHistoryEmptyPreview() {
    VeloTheme(darkTheme = true) {
        RideHistoryScreen(RideHistoryUiState.Ready(RideHistoryPreviewData.history(list = emptyList()), UnitSystem.METRIC), onSelectFilter = {}, onOpenRide = {})
    }
}
