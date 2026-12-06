package com.velo.domain.usecase

import com.velo.core.common.Dispatcher
import com.velo.core.common.VeloDispatcher
import com.velo.core.model.CalendarContext
import com.velo.core.model.RideSession
import com.velo.domain.analytics.AnalyticsPeriod
import com.velo.domain.analytics.CountedRides
import com.velo.domain.analytics.DailyRideIndex
import com.velo.domain.analytics.GoalSummary
import com.velo.domain.analytics.ProgressReport
import com.velo.domain.analytics.ProgressReportBuilder
import com.velo.domain.analytics.RideAnalytics
import com.velo.domain.analytics.RideTotals
import com.velo.domain.repository.CalendarSource
import com.velo.domain.repository.RideRepository
import com.velo.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject

/** Calendar changes that can regroup rides: the date, the zone or the week start, not the minute. */
private fun Flow<CalendarContext>.calendarDays(): Flow<CalendarContext> =
    distinctUntilChanged { a, b -> a.today == b.today && a.zone == b.zone && a.firstDayOfWeek == b.firstDayOfWeek }

/** Analytics for the Progress screen, recomputed when rides, goals or the local calendar change. */
class ObserveProgressUseCase @Inject constructor(
    private val rides: RideRepository,
    private val preferences: UserPreferencesRepository,
    private val calendar: CalendarSource,
    @param:Dispatcher(VeloDispatcher.Default) private val dispatcher: CoroutineDispatcher,
) {
    operator fun invoke(period: AnalyticsPeriod): Flow<ProgressReport> = combine(
        rides.observeRides(CountedRides.STATUSES),
        preferences.userPreferences.map { it.dailyGoalMeters to it.weeklyGoalMeters }.distinctUntilChanged(),
        calendar.observe().calendarDays(),
    ) { list, (daily, weekly), cal ->
        ProgressReportBuilder.build(list, period, cal, daily, weekly)
    }.flowOn(dispatcher)
}

/** One day of the current week on the Home chart. */
data class DayTotals(val date: LocalDate, val totals: RideTotals, val isToday: Boolean)

data class HomeSummary(
    val calendar: CalendarContext,
    /** Null until a ride has been saved today. */
    val today: RideTotals?,
    val week: List<DayTotals>,
    val goals: GoalSummary,
    /** Newest first. */
    val recentRides: List<RideSession>,
)

/** Home dashboard data: today, this week by day, goal progress and the latest rides. */
class ObserveHomeSummaryUseCase @Inject constructor(
    private val rides: RideRepository,
    private val preferences: UserPreferencesRepository,
    private val calendar: CalendarSource,
    @param:Dispatcher(VeloDispatcher.Default) private val dispatcher: CoroutineDispatcher,
) {
    operator fun invoke(recentCount: Int = 3): Flow<HomeSummary> = combine(
        rides.observeRides(CountedRides.STATUSES),
        preferences.userPreferences.map { it.dailyGoalMeters to it.weeklyGoalMeters }.distinctUntilChanged(),
        calendar.observe(),
    ) { list, (daily, weekly), cal ->
        val index = DailyRideIndex.build(list, cal.zone)
        val week = RideAnalytics.buckets(index, AnalyticsPeriod.WEEK, cal, 1).single()
        HomeSummary(
            calendar = cal,
            today = index.totalsOn(cal.today).takeUnless { it.isEmpty },
            week = generateSequence(week.start) { it.plusDays(1) }.takeWhile { it < week.endExclusive }
                .map { DayTotals(it, index.totalsOn(it), it == cal.today) }.toList(),
            goals = RideAnalytics.goals(index, cal, daily, weekly),
            recentRides = index.rides.sortedByDescending { it.startedAt }.take(recentCount),
        )
    }.flowOn(dispatcher)
}
