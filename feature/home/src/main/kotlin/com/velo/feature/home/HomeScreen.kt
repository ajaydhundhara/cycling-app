package com.velo.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.velo.core.common.MetricFormatter
import com.velo.core.designsystem.component.EmptyState
import com.velo.core.designsystem.component.MetricValue
import com.velo.core.designsystem.component.SectionHeader
import com.velo.core.designsystem.component.VeloCard
import com.velo.core.designsystem.component.VeloPrimaryButton
import com.velo.core.designsystem.theme.VeloTheme
import com.velo.core.model.DayPeriod
import com.velo.core.model.UnitSystem
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
internal fun HomeRoute(
    onStartRide: () -> Unit,
    onEditGoals: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreen(uiState = uiState, onStartRide = onStartRide, onEditGoals = onEditGoals)
}

@Composable
internal fun HomeScreen(
    uiState: HomeUiState,
    onStartRide: () -> Unit,
    onEditGoals: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (uiState) {
        HomeUiState.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        is HomeUiState.Ready -> HomeContent(uiState, onStartRide, onEditGoals, modifier)
    }
}

@Composable
private fun HomeContent(
    state: HomeUiState.Ready,
    onStartRide: () -> Unit,
    onEditGoals: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = VeloTheme.spacing
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = spacing.screenHorizontal, vertical = spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.lg),
    ) {
        item { Greeting(state.dayPeriod, state.date) }
        item {
            VeloCard(Modifier.fillMaxWidth()) {
                SectionHeader(title = stringResource(R.string.home_today))
                EmptyState(
                    icon = Icons.AutoMirrored.Outlined.DirectionsBike,
                    title = stringResource(R.string.home_today_empty_title),
                    message = stringResource(R.string.home_today_empty_message),
                )
            }
        }
        item { DailyGoalCard(state.dailyGoalMeters, state.unitSystem, onEditGoals) }
        item {
            VeloCard(Modifier.fillMaxWidth()) {
                SectionHeader(title = stringResource(R.string.home_weekly_distance))
                EmptyState(
                    icon = Icons.Outlined.BarChart,
                    title = null,
                    message = stringResource(R.string.home_weekly_empty),
                )
            }
        }
        item {
            VeloCard(Modifier.fillMaxWidth()) {
                SectionHeader(title = stringResource(R.string.home_recent_rides))
                EmptyState(
                    icon = Icons.Outlined.History,
                    title = null,
                    message = stringResource(R.string.home_recent_empty),
                )
            }
        }
        item {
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
private fun Greeting(dayPeriod: DayPeriod, date: LocalDate) {
    val locale = LocalConfiguration.current.locales[0]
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
        Text(
            text = date.format(formatter),
            style = MaterialTheme.typography.labelLarge,
            color = VeloTheme.colors.textSecondary,
        )
        Text(
            text = greeting,
            style = MaterialTheme.typography.headlineLarge,
            color = VeloTheme.colors.textPrimary,
            modifier = Modifier.semantics { heading() },
        )
    }
}

@Composable
private fun DailyGoalCard(goalMeters: Double, unitSystem: UnitSystem, onEditGoals: () -> Unit) {
    VeloCard(Modifier.fillMaxWidth(), onClick = onEditGoals) {
        SectionHeader(
            title = stringResource(R.string.home_daily_goal),
            trailing = { TextButton(onClick = onEditGoals) { Text(stringResource(R.string.home_goal_edit)) } },
        )
        MetricValue(
            value = MetricFormatter.goalValue(goalMeters, unitSystem),
            unit = MetricFormatter.distanceUnit(unitSystem),
            valueStyle = VeloTheme.metricTypography.large,
        )
    }
}

@Preview(name = "Home – dark")
@Composable
private fun HomePreviewDark() {
    VeloTheme(darkTheme = true) {
        HomeScreen(
            uiState = HomeUiState.Ready(DayPeriod.MORNING, LocalDate.of(2026, 6, 1), UnitSystem.METRIC, 20_000.0),
            onStartRide = {},
            onEditGoals = {},
        )
    }
}
