package com.velo.feature.home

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsBike
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.velo.core.common.MetricFormatter
import com.velo.core.designsystem.component.BarEntry
import com.velo.core.designsystem.component.EmptyState
import com.velo.core.designsystem.component.GoalProgress
import com.velo.core.designsystem.component.MapPlaceholder
import com.velo.core.designsystem.component.MetricTile
import com.velo.core.designsystem.component.MetricValue
import com.velo.core.designsystem.component.SectionHeader
import com.velo.core.designsystem.component.SimpleBarChart
import com.velo.core.designsystem.component.VeloCard
import com.velo.core.designsystem.component.VeloPrimaryButton
import com.velo.core.designsystem.theme.VeloTheme
import com.velo.core.model.DayPeriod
import com.velo.core.model.TrackingMode
import com.velo.core.model.UnitSystem
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

@Composable
internal fun HomeRoute(
    onStartRide: () -> Unit,
    onEditGoals: () -> Unit,
    onOpenRide: ((String) -> Unit)?,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreen(uiState = uiState, onStartRide = onStartRide, onEditGoals = onEditGoals, onOpenRide = onOpenRide)
}

@Composable
internal fun HomeScreen(
    uiState: HomeUiState,
    onStartRide: () -> Unit,
    onEditGoals: () -> Unit,
    onOpenRide: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    when (uiState) {
        HomeUiState.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        is HomeUiState.Ready -> HomeContent(uiState, onStartRide, onEditGoals, onOpenRide, modifier)
    }
}

@Composable
private fun HomeContent(
    state: HomeUiState.Ready,
    onStartRide: () -> Unit,
    onEditGoals: () -> Unit,
    onOpenRide: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val spacing = VeloTheme.spacing
    val locale = LocalConfiguration.current.locales[0]
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = spacing.screenHorizontal, vertical = spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.lg),
    ) {
        item(key = "greeting") { Greeting(state.dayPeriod, state.date, locale) }
        item(key = "today") { TodayCard(state.today, state.unitSystem, locale) }
        item(key = "goal") { DailyGoalCard(state, locale, onEditGoals) }
        item(key = "weekly") { WeeklyCard(state, locale) }
        item(key = "recent-header") {
            SectionHeader(title = stringResource(R.string.home_recent_rides), modifier = Modifier.padding(top = spacing.sm))
        }
        if (state.recentRides.isEmpty()) {
            item(key = "recent-empty") {
                VeloCard(Modifier.fillMaxWidth()) {
                    EmptyState(icon = Icons.Outlined.History, title = null, message = stringResource(R.string.home_recent_empty))
                }
            }
        } else {
            item(key = "latest-route") {
                // Route rendering needs the deferred map provider (DECISIONS D-011 / O-1).
                MapPlaceholder(message = stringResource(R.string.home_route_preview_unavailable), height = 120.dp)
            }
            items(state.recentRides, key = { it.id }) { ride ->
                RecentRideCard(ride, state.unitSystem, locale, onClick = onOpenRide?.let { open -> { open(ride.id) } })
            }
        }
        item(key = "start") {
            VeloPrimaryButton(
                text = stringResource(R.string.home_start_cycling),
                onClick = onStartRide,
                icon = Icons.AutoMirrored.Outlined.DirectionsBike,
                modifier = Modifier.padding(top = spacing.sm),
            )
        }
    }
}

@Composable
private fun Greeting(dayPeriod: DayPeriod, date: LocalDate, locale: Locale) {
    val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)
    val greeting = stringResource(
        when (dayPeriod) {
            DayPeriod.MORNING -> R.string.home_greeting_morning
            DayPeriod.AFTERNOON -> R.string.home_greeting_afternoon
            DayPeriod.EVENING -> R.string.home_greeting_evening
            DayPeriod.NIGHT -> R.string.home_greeting_night
        },
    )
    Column(verticalArrangement = Arrangement.spacedBy(VeloTheme.spacing.xs)) {
        Text(date.format(formatter), style = MaterialTheme.typography.labelLarge, color = VeloTheme.colors.textSecondary)
        Text(
            greeting,
            style = MaterialTheme.typography.headlineLarge,
            color = VeloTheme.colors.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
    }
}

@Composable
private fun TodayCard(today: TodayStats?, unitSystem: UnitSystem, locale: Locale) {
    VeloCard(Modifier.fillMaxWidth()) {
        SectionHeader(title = stringResource(R.string.home_today))
        if (today == null) {
            EmptyState(
                icon = Icons.AutoMirrored.Outlined.DirectionsBike,
                title = stringResource(R.string.home_today_empty_title),
                message = stringResource(R.string.home_today_empty_message),
            )
            return@VeloCard
        }
        val spacing = VeloTheme.spacing
        val distance = MetricFormatter.distance(today.distanceMeters, unitSystem, locale)
        val speed = today.averageSpeedMps?.let { MetricFormatter.speed(it, unitSystem, locale) }
        MetricTile(
            label = stringResource(R.string.home_metric_distance),
            value = distance.value,
            unit = distance.unit,
            valueStyle = VeloTheme.metricTypography.large,
            modifier = Modifier.padding(top = spacing.md),
        )
        Row(Modifier.fillMaxWidth().padding(top = spacing.lg), horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
            MetricTile(stringResource(R.string.home_metric_avg_speed), speed?.value ?: NO_VALUE, speed?.unit, Modifier.weight(1f), VeloTheme.metricTypography.small)
            MetricTile(stringResource(R.string.home_metric_moving_time), MetricFormatter.duration(today.movingDurationMillis), null, Modifier.weight(1f), VeloTheme.metricTypography.small)
            MetricTile(stringResource(R.string.home_metric_rides), today.rideCount.toString(), null, Modifier.weight(0.6f), VeloTheme.metricTypography.small)
        }
    }
}

@Composable
private fun DailyGoalCard(state: HomeUiState.Ready, locale: Locale, onEditGoals: () -> Unit) {
    val unit = MetricFormatter.distanceUnit(state.unitSystem)
    val goal = MetricFormatter.goalValue(state.dailyGoalMeters, state.unitSystem, locale)
    VeloCard(Modifier.fillMaxWidth(), onClick = onEditGoals) {
        SectionHeader(
            title = stringResource(R.string.home_daily_goal),
            trailing = { TextButton(onClick = onEditGoals) { Text(stringResource(R.string.home_goal_edit)) } },
        )
        val today = state.today
        if (today == null) {
            MetricValue(value = goal, unit = unit, valueStyle = VeloTheme.metricTypography.large)
        } else {
            val done = MetricFormatter.distance(today.distanceMeters, state.unitSystem, locale).value
            GoalProgress(
                label = stringResource(R.string.home_daily_goal),
                progress = state.dailyGoalProgress,
                detail = stringResource(R.string.home_goal_detail, done, goal, unit),
                modifier = Modifier.padding(top = VeloTheme.spacing.sm),
            )
        }
    }
}

@Composable
private fun WeeklyCard(state: HomeUiState.Ready, locale: Locale) {
    VeloCard(Modifier.fillMaxWidth()) {
        SectionHeader(title = stringResource(R.string.home_weekly_distance))
        if (!state.hasWeeklyData) {
            EmptyState(icon = Icons.Outlined.BarChart, title = null, message = stringResource(R.string.home_weekly_empty))
        } else {
            SimpleBarChart(
                entries = state.weeklyDistance.map {
                    BarEntry(
                        label = it.day.getDisplayName(TextStyle.NARROW, locale),
                        value = it.distanceMeters,
                        highlighted = it.isToday,
                    )
                },
                contentDescription = stringResource(R.string.home_weekly_chart_description),
                modifier = Modifier.padding(top = VeloTheme.spacing.md),
            )
        }
    }
}

@Composable
private fun RecentRideCard(ride: RecentRide, unitSystem: UnitSystem, locale: Locale, onClick: (() -> Unit)?) {
    val spacing = VeloTheme.spacing
    val when_ = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withLocale(locale)
        .withZone(ZoneId.systemDefault())
        .format(ride.startedAt)
    val mode = stringResource(
        when (ride.trackingMode) {
            TrackingMode.GPS_ONLY -> R.string.home_ride_tracking_gps
            TrackingMode.SENSORS_ONLY -> R.string.home_ride_tracking_sensors
            TrackingMode.HYBRID -> R.string.home_ride_tracking_hybrid
        },
    )
    val distance = MetricFormatter.distance(ride.distanceMeters, unitSystem, locale)
    val speed = ride.averageSpeedMps?.let { MetricFormatter.speed(it, unitSystem, locale) }
    VeloCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Text("$when_ · $mode", style = MaterialTheme.typography.labelMedium, color = VeloTheme.colors.textSecondary)
        Row(Modifier.fillMaxWidth().padding(top = spacing.sm), horizontalArrangement = Arrangement.spacedBy(spacing.md)) {
            MetricTile(stringResource(R.string.home_metric_distance), distance.value, distance.unit, Modifier.weight(1f), VeloTheme.metricTypography.small)
            MetricTile(stringResource(R.string.home_metric_moving_time), MetricFormatter.duration(ride.movingDurationMillis), null, Modifier.weight(1f), VeloTheme.metricTypography.small)
            MetricTile(stringResource(R.string.home_metric_avg_speed), speed?.value ?: NO_VALUE, speed?.unit, Modifier.weight(1f), VeloTheme.metricTypography.small)
        }
    }
}

/** Shown instead of a number when there is no value (never a fabricated 0). */
private const val NO_VALUE = "–"

// ---- Previews (sample data is used only here and in tests) ----

internal object HomePreviewData {
    val withRides = HomeUiState.Ready(
        dayPeriod = DayPeriod.MORNING,
        date = LocalDate.of(2026, 6, 5),
        unitSystem = UnitSystem.METRIC,
        dailyGoalMeters = 20_000.0,
        today = TodayStats(distanceMeters = 14_620.0, movingDurationMillis = 2_700_000, averageSpeedMps = 5.41, rideCount = 1),
        weeklyDistance = DayOfWeek.entries.mapIndexed { i, d ->
            DayDistance(d, listOf(12_000.0, 0.0, 24_500.0, 8_000.0, 14_620.0, 0.0, 0.0)[i], isToday = d == DayOfWeek.FRIDAY)
        },
        recentRides = listOf(
            RecentRide("a", Instant.parse("2026-06-05T05:30:00Z"), 14_620.0, 2_700_000, 5.41, TrackingMode.GPS_ONLY),
            RecentRide("b", Instant.parse("2026-06-03T16:10:00Z"), 24_500.0, 3_960_000, 6.19, TrackingMode.HYBRID),
        ),
    )
    val newUser = HomeUiState.Ready(DayPeriod.EVENING, LocalDate.of(2026, 6, 5), UnitSystem.METRIC, 20_000.0)
}

@Preview(name = "Home – with rides, dark")
@Composable
private fun HomeWithRidesDarkPreview() {
    VeloTheme(darkTheme = true) { HomeScreen(HomePreviewData.withRides, {}, {}, {}) }
}

@Preview(name = "Home – with rides, light")
@Composable
private fun HomeWithRidesLightPreview() {
    VeloTheme(darkTheme = false) { HomeScreen(HomePreviewData.withRides, {}, {}, {}) }
}

@Preview(name = "Home – new user")
@Composable
private fun HomeNewUserPreview() {
    VeloTheme(darkTheme = true) { HomeScreen(HomePreviewData.newUser, {}, {}, {}) }
}
