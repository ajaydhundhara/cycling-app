package com.velo.feature.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.velo.core.common.MetricFormatter
import com.velo.core.common.UnitConversions
import com.velo.core.designsystem.component.BarEntry
import com.velo.core.designsystem.component.EmptyState
import com.velo.core.designsystem.component.GoalProgress
import com.velo.core.designsystem.component.LineEntry
import com.velo.core.designsystem.component.MetricTile
import com.velo.core.designsystem.component.SectionHeader
import com.velo.core.designsystem.component.SimpleBarChart
import com.velo.core.designsystem.component.SimpleLineChart
import com.velo.core.designsystem.component.VeloCard
import com.velo.core.designsystem.theme.VeloTheme
import com.velo.core.model.CalendarContext
import com.velo.core.model.RideSession
import com.velo.core.model.RideStatus
import com.velo.core.model.TrackingMode
import com.velo.core.model.UnitSystem
import com.velo.domain.analytics.AnalyticsPeriod
import com.velo.domain.analytics.GoalStatus
import com.velo.domain.analytics.PeriodBucket
import com.velo.domain.analytics.PeriodRecord
import com.velo.domain.analytics.ProgressReport
import com.velo.domain.analytics.ProgressReportBuilder
import com.velo.domain.analytics.RideRecord
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID

internal val AnalyticsPeriod.label: Int
    get() = when (this) {
        AnalyticsPeriod.DAY -> R.string.progress_daily
        AnalyticsPeriod.WEEK -> R.string.progress_weekly
        AnalyticsPeriod.MONTH -> R.string.progress_monthly
    }

private const val NO_VALUE = "–"

@Composable
internal fun ProgressRoute(viewModel: ProgressViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ProgressScreen(state, onSelectPeriod = viewModel::selectPeriod)
}

@Composable
internal fun ProgressScreen(state: ProgressUiState, onSelectPeriod: (AnalyticsPeriod) -> Unit, modifier: Modifier = Modifier) {
    val spacing = VeloTheme.spacing
    val locale = LocalConfiguration.current.locales[0]
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = spacing.screenHorizontal, vertical = spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.lg),
    ) {
        item(key = "title") {
            Text(
                stringResource(R.string.progress_title),
                style = MaterialTheme.typography.headlineLarge,
                color = VeloTheme.colors.textPrimary,
                modifier = Modifier.semantics { heading() },
            )
        }
        val selected = (state as? ProgressUiState.Ready)?.period ?: AnalyticsPeriod.WEEK
        item(key = "periods") {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                AnalyticsPeriod.entries.forEachIndexed { index, item ->
                    SegmentedButton(
                        selected = item == selected,
                        onClick = { onSelectPeriod(item) },
                        shape = SegmentedButtonDefaults.itemShape(index, AnalyticsPeriod.entries.size),
                    ) { Text(stringResource(item.label)) }
                }
            }
        }
        when (state) {
            ProgressUiState.Loading -> item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(spacing.xl), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            is ProgressUiState.Ready -> if (!state.report.hasRides) {
                item(key = "empty") {
                    EmptyState(
                        icon = Icons.Outlined.Insights,
                        title = stringResource(R.string.progress_empty_title),
                        message = stringResource(R.string.progress_empty_message),
                    )
                }
            } else {
                val report = state.report
                item(key = "summary") { SummaryCard(report, state.unitSystem, locale) }
                item(key = "goals") { GoalsCard(report, state.unitSystem, locale) }
                item(key = "distance") { DistanceChartCard(report, state.unitSystem, locale) }
                item(key = "speed") { SpeedChartCard(report, state.unitSystem, locale) }
                item(key = "records") { RecordsCard(report, state.unitSystem, locale) }
            }
        }
    }
}

@Composable
private fun SummaryCard(report: ProgressReport, units: UnitSystem, locale: Locale) {
    val spacing = VeloTheme.spacing
    val current = report.current
    val totals = current.totals
    val distance = MetricFormatter.distance(totals.distanceMeters, units, locale)
    val speed = totals.averageSpeedMps?.let { MetricFormatter.speed(it, units, locale) }
    val perRide = totals.averageDistancePerRideMeters?.let { MetricFormatter.distance(it, units, locale) }
    val elevation = MetricFormatter.elevation(totals.elevationGainMeters, units, locale)
    VeloCard(Modifier.fillMaxWidth()) {
        SectionHeader(
            title = stringResource(
                when (report.period) {
                    AnalyticsPeriod.DAY -> R.string.progress_current_day
                    AnalyticsPeriod.WEEK -> R.string.progress_current_week
                    AnalyticsPeriod.MONTH -> R.string.progress_current_month
                },
            ),
        )
        Text(periodRangeText(current, locale), style = MaterialTheme.typography.labelMedium, color = VeloTheme.colors.textSecondary)
        MetricTile(
            stringResource(R.string.progress_metric_distance),
            distance.value,
            distance.unit,
            Modifier.padding(top = spacing.md),
            VeloTheme.metricTypography.large,
        )
        Row(Modifier.fillMaxWidth().padding(top = spacing.lg), horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
            MetricTile(stringResource(R.string.progress_metric_rides), totals.rideCount.toString(), null, Modifier.weight(0.7f), VeloTheme.metricTypography.small)
            MetricTile(stringResource(R.string.progress_metric_moving_time), MetricFormatter.duration(totals.movingDurationMillis), null, Modifier.weight(1f), VeloTheme.metricTypography.small)
            MetricTile(stringResource(R.string.progress_metric_avg_speed), speed?.value ?: NO_VALUE, speed?.unit, Modifier.weight(1f), VeloTheme.metricTypography.small)
        }
        Row(Modifier.fillMaxWidth().padding(top = spacing.md), horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
            MetricTile(
                stringResource(R.string.progress_metric_elevation),
                elevation.value,
                elevation.unit,
                Modifier.weight(1f),
                VeloTheme.metricTypography.small,
            )
            MetricTile(stringResource(R.string.progress_metric_avg_distance), perRide?.value ?: NO_VALUE, perRide?.unit, Modifier.weight(1f), VeloTheme.metricTypography.small)
        }
        report.previous?.let { previous ->
            val prev = MetricFormatter.distance(previous.totals.distanceMeters, units, locale)
            Text(
                stringResource(
                    when (report.period) {
                        AnalyticsPeriod.DAY -> R.string.progress_previous_day
                        AnalyticsPeriod.WEEK -> R.string.progress_previous_week
                        AnalyticsPeriod.MONTH -> R.string.progress_previous_month
                    },
                    prev.value,
                    prev.unit,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = VeloTheme.colors.textSecondary,
                modifier = Modifier.padding(top = spacing.md),
            )
        }
        Text(
            stringResource(R.string.progress_avg_speed_note),
            style = MaterialTheme.typography.bodySmall,
            color = VeloTheme.colors.textSecondary,
            modifier = Modifier.padding(top = spacing.sm),
        )
    }
}

@Composable
private fun GoalsCard(report: ProgressReport, units: UnitSystem, locale: Locale) {
    val spacing = VeloTheme.spacing
    val goals = report.goals
    VeloCard(Modifier.fillMaxWidth()) {
        SectionHeader(title = stringResource(R.string.progress_goals))
        Column(Modifier.padding(top = spacing.sm), verticalArrangement = Arrangement.spacedBy(spacing.md)) {
            GoalRow(R.string.progress_goal_daily, goals.today, units, locale)
            GoalRow(R.string.progress_goal_weekly, goals.thisWeek, units, locale)
            Text(pluralStringResource(R.plurals.progress_daily_streak, goals.dailyStreakDays, goals.dailyStreakDays), style = MaterialTheme.typography.bodyMedium)
            Text(pluralStringResource(R.plurals.progress_weekly_streak, goals.weeklyStreakWeeks, goals.weeklyStreakWeeks), style = MaterialTheme.typography.bodyMedium)
            val met = report.bucketsMeetingGoal
            val detail = when {
                report.period == AnalyticsPeriod.MONTH -> stringResource(R.string.progress_no_monthly_goal)
                met == null -> null
                report.period == AnalyticsPeriod.DAY -> pluralStringResource(R.plurals.progress_goal_met_days, report.buckets.size, met, report.buckets.size)
                else -> pluralStringResource(R.plurals.progress_goal_met_weeks, report.buckets.size, met, report.buckets.size)
            }
            detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = VeloTheme.colors.textSecondary) }
        }
    }
}

@Composable
private fun GoalRow(label: Int, status: GoalStatus, units: UnitSystem, locale: Locale) {
    val done = MetricFormatter.distance(status.achievedMeters, units, locale).value
    val goal = MetricFormatter.goalValue(status.goalMeters, units, locale)
    val unit = MetricFormatter.distanceUnit(units)
    GoalProgress(
        label = stringResource(label),
        progress = status.progress.toFloat(),
        detail = stringResource(if (status.isMet) R.string.progress_goal_detail_met else R.string.progress_goal_detail, done, goal, unit),
    )
}

@Composable
private fun DistanceChartCard(report: ProgressReport, units: UnitSystem, locale: Locale) {
    val unit = MetricFormatter.distanceUnit(units)
    val values = report.buckets.map { UnitConversions.distanceFromMeters(it.totals.distanceMeters, units) }
    val goal = report.bucketGoalMeters?.let { UnitConversions.distanceFromMeters(it, units) }
    val top = maxOf(values.maxOrNull() ?: 0.0, goal ?: 0.0)
    val title = stringResource(R.string.progress_distance_chart)
    val noRides = stringResource(R.string.progress_chart_no_rides)
    val description = stringResource(
        R.string.progress_chart_description,
        title,
        report.buckets.zip(values).joinToString("; ") { (b, v) ->
            bucketLabel(b, locale) + " " + if (b.totals.rideCount == 0) noRides else String.format(locale, "%.1f %s", v, unit)
        },
    )
    VeloCard(Modifier.fillMaxWidth()) {
        SectionHeader(title = title)
        SimpleBarChart(
            entries = report.buckets.zip(values).mapIndexed { i, (b, v) -> BarEntry(bucketLabel(b, locale), v, highlighted = i == values.lastIndex) },
            contentDescription = description,
            referenceValue = goal,
            topLabel = stringResource(R.string.progress_chart_scale, String.format(locale, "%.1f", top), unit),
            modifier = Modifier.padding(top = VeloTheme.spacing.md),
        )
        if (goal != null && goal > 0) {
            Text(stringResource(R.string.progress_chart_goal_line), style = MaterialTheme.typography.bodySmall, color = VeloTheme.colors.textSecondary)
        }
    }
}

@Composable
private fun SpeedChartCard(report: ProgressReport, units: UnitSystem, locale: Locale) {
    val unit = MetricFormatter.speedUnit(units)
    val values = report.buckets.map { b -> b.totals.averageSpeedMps?.let { UnitConversions.speedFromMps(it, units) } }
    val title = stringResource(R.string.progress_speed_chart)
    val noRides = stringResource(R.string.progress_chart_no_rides)
    val description = stringResource(
        R.string.progress_chart_description,
        title,
        report.buckets.zip(values).joinToString("; ") { (b, v) ->
            bucketLabel(b, locale) + " " + (v?.let { String.format(locale, "%.1f %s", it, unit) } ?: noRides)
        },
    )
    VeloCard(Modifier.fillMaxWidth()) {
        SectionHeader(title = title)
        SimpleLineChart(
            entries = report.buckets.zip(values).mapIndexed { i, (b, v) -> LineEntry(bucketLabel(b, locale), v, highlighted = i == values.lastIndex) },
            contentDescription = description,
            topLabel = stringResource(R.string.progress_chart_scale, String.format(locale, "%.1f", values.filterNotNull().maxOrNull() ?: 0.0), unit),
            modifier = Modifier.padding(top = VeloTheme.spacing.md),
        )
        Text(stringResource(R.string.progress_speed_gaps), style = MaterialTheme.typography.bodySmall, color = VeloTheme.colors.textSecondary)
    }
}

@Composable
private fun RecordsCard(report: ProgressReport, units: UnitSystem, locale: Locale) {
    val r = report.records
    val zone = ZoneId.systemDefault()
    val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    fun rideDate(record: RideRecord) = dateFormat.format(record.startedAt.atZone(zone))
    fun distanceText(m: Double) = MetricFormatter.distance(m, units, locale).let { "${it.value} ${it.unit}" }
    fun speedText(mps: Double) = MetricFormatter.speed(mps, units, locale).let { "${it.value} ${it.unit}" }
    fun period(record: PeriodRecord) = periodRangeText(
        PeriodBucket(record.period, record.start, com.velo.domain.analytics.CalendarPeriods.plus(record.start, record.period, 1), com.velo.domain.analytics.RideTotals.EMPTY),
        locale,
    )
    val rows = buildList {
        r.longestDistance?.let { add(Triple(R.string.progress_record_longest, distanceText(it.value), rideDate(it))) }
        r.longestMovingTime?.let { add(Triple(R.string.progress_record_longest_time, MetricFormatter.duration(it.value.toLong()), rideDate(it))) }
        r.fastestAverageSpeed?.let { add(Triple(R.string.progress_record_fastest_avg, speedText(it.value), rideDate(it))) }
        r.topSpeed?.let { add(Triple(R.string.progress_record_top_speed, speedText(it.value), rideDate(it))) }
        r.mostElevationGain?.let { add(Triple(R.string.progress_record_elevation, MetricFormatter.elevation(it.value, units, locale).let { e -> "${e.value} ${e.unit}" }, rideDate(it))) }
        r.bestDay?.let { add(Triple(R.string.progress_record_best_day, distanceText(it.distanceMeters), period(it))) }
        r.bestWeek?.let { add(Triple(R.string.progress_record_best_week, distanceText(it.distanceMeters), period(it))) }
        r.bestMonth?.let { add(Triple(R.string.progress_record_best_month, distanceText(it.distanceMeters), period(it))) }
    }
    VeloCard(Modifier.fillMaxWidth()) {
        SectionHeader(title = stringResource(R.string.progress_records))
        Column(Modifier.padding(top = VeloTheme.spacing.sm), verticalArrangement = Arrangement.spacedBy(VeloTheme.spacing.md)) {
            rows.forEach { (label, value, date) -> RecordRow(stringResource(label), value, date) }
            r.longestStreak?.let {
                RecordRow(
                    stringResource(R.string.progress_record_streak_label),
                    pluralStringResource(R.plurals.progress_record_streak, it.days, it.days),
                    dateFormat.format(it.first) + " – " + dateFormat.format(it.last),
                )
            }
            val all = MetricFormatter.distance(report.allTime.distanceMeters, units, locale)
            Text(
                pluralStringResource(R.plurals.progress_all_time, report.allTime.rideCount, report.allTime.rideCount, all.value, all.unit),
                style = MaterialTheme.typography.bodySmall,
                color = VeloTheme.colors.textSecondary,
            )
        }
    }
}

@Composable
private fun RecordRow(label: String, value: String, date: String) {
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(VeloTheme.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = VeloTheme.colors.textPrimary)
            Text(date, style = MaterialTheme.typography.labelSmall, color = VeloTheme.colors.textSecondary)
        }
        Text(value, style = MaterialTheme.typography.titleMedium, color = VeloTheme.colors.textPrimary)
    }
}

internal fun bucketLabel(bucket: PeriodBucket, locale: Locale): String = when (bucket.period) {
    AnalyticsPeriod.DAY -> bucket.start.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
    AnalyticsPeriod.WEEK -> DateTimeFormatter.ofPattern("d MMM", locale).format(bucket.start)
    AnalyticsPeriod.MONTH -> bucket.start.month.getDisplayName(TextStyle.SHORT, locale)
}

internal fun periodRangeText(bucket: PeriodBucket, locale: Locale): String {
    val medium = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    return when (bucket.period) {
        AnalyticsPeriod.DAY -> DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale).format(bucket.start)
        AnalyticsPeriod.WEEK -> medium.format(bucket.start) + " – " + medium.format(bucket.endExclusive.minusDays(1))
        AnalyticsPeriod.MONTH -> DateTimeFormatter.ofPattern("LLLL yyyy", locale).format(bucket.start)
    }
}

// ---- Previews (sample data only here and in tests) ----

internal object ProgressPreviewData {
    private val zone = ZoneId.of("Europe/Berlin")
    private fun ride(day: Int, km: Double, minutes: Long) = RideSession.start(
        UUID.nameUUIDFromBytes("p$day".toByteArray()),
        Instant.parse("2026-06-%02dT06:00:00Z".format(day)),
        TrackingMode.GPS_ONLY,
    ).copy(
        status = RideStatus.COMPLETED,
        totalDistanceMeters = km * 1000,
        movingDurationMillis = minutes * 60_000,
        elapsedDurationMillis = minutes * 66_000,
        maxSpeedMps = 12.0,
        elevationGainMeters = km * 8,
    )

    val rides = listOf(ride(1, 22.0, 55), ride(3, 31.5, 80), ride(4, 12.0, 30), ride(8, 41.0, 100), ride(10, 18.4, 45))
    val calendar = CalendarContext(Instant.parse("2026-06-10T16:00:00Z").atZone(zone), DayOfWeek.MONDAY)

    fun ready(period: AnalyticsPeriod, rides: List<RideSession> = this.rides) = ProgressUiState.Ready(
        period,
        UnitSystem.METRIC,
        ProgressReportBuilder.build(rides, period, calendar, 20_000.0, 100_000.0),
    )
}

@Preview(name = "Progress – weekly, dark")
@Composable
private fun ProgressWeeklyPreview() {
    VeloTheme(darkTheme = true) { ProgressScreen(ProgressPreviewData.ready(AnalyticsPeriod.WEEK), {}) }
}

@Preview(name = "Progress – daily, light")
@Composable
private fun ProgressDailyPreview() {
    VeloTheme(darkTheme = false) { ProgressScreen(ProgressPreviewData.ready(AnalyticsPeriod.DAY), {}) }
}

@Preview(name = "Progress – no rides")
@Composable
private fun ProgressEmptyPreview() {
    VeloTheme(darkTheme = true) { ProgressScreen(ProgressPreviewData.ready(AnalyticsPeriod.WEEK, emptyList()), {}) }
}
