package com.velo.domain.analytics

import com.velo.core.model.CalendarContext
import com.velo.core.model.RideSession
import java.time.LocalDate
import java.time.ZoneId

/** Totals of one calendar period `[start, endExclusive)`. */
data class PeriodBucket(
    val period: AnalyticsPeriod,
    val start: LocalDate,
    val endExclusive: LocalDate,
    val totals: RideTotals,
) {
    operator fun contains(date: LocalDate): Boolean = date >= start && date < endExclusive
}

/** Progress towards a distance goal. [progress] is a raw ratio and may exceed 1. */
data class GoalStatus(val goalMeters: Double, val achievedMeters: Double) {
    val progress: Double get() = if (goalMeters > 0) achievedMeters / goalMeters else 0.0
    val isMet: Boolean get() = goalMeters > 0 && achievedMeters >= goalMeters
    val remainingMeters: Double get() = (goalMeters - achievedMeters).coerceAtLeast(0.0)
}

/**
 * Goal tracking for today and this week.
 *
 * A streak counts consecutive periods that met the goal, ending with the current period if it is
 * already met, otherwise with the previous one (the current day or week is not over yet, so it
 * does not break a streak).
 */
data class GoalSummary(
    val today: GoalStatus,
    val thisWeek: GoalStatus,
    val dailyStreakDays: Int,
    val weeklyStreakWeeks: Int,
    /** Days of the current week (up to today) on which the daily goal was met. */
    val daysMetThisWeek: Int,
)

/** Everything the Progress screen shows for one period type. */
data class ProgressReport(
    val period: AnalyticsPeriod,
    /** Most recent [ProgressReportBuilder.bucketCount] periods, oldest first; the last one is the current period. */
    val buckets: List<PeriodBucket>,
    /** The goal that applies to one bucket of [period]: daily for DAY, weekly for WEEK, none for MONTH. */
    val bucketGoalMeters: Double?,
    val goals: GoalSummary,
    val records: PersonalRecords,
    val allTime: RideTotals,
) {
    val current: PeriodBucket get() = buckets.last()
    val previous: PeriodBucket? get() = buckets.getOrNull(buckets.size - 2)
    val hasRides: Boolean get() = allTime.rideCount > 0

    /** How many of the shown buckets met [bucketGoalMeters]; null when no goal applies. */
    val bucketsMeetingGoal: Int?
        get() = bucketGoalMeters?.takeIf { it > 0 }?.let { goal -> buckets.count { it.totals.distanceMeters >= goal } }
}

/**
 * Rides grouped by the local date on which they **started**, in one zone.
 *
 * A ride that crosses midnight belongs entirely to its start date (DECISIONS D-031): splitting it
 * would need per-point distance, which sensor-only rides do not have.
 */
class DailyRideIndex private constructor(
    val zone: ZoneId,
    private val byDate: Map<LocalDate, RideTotals>,
    val rides: List<RideSession>,
) {
    fun totalsOn(date: LocalDate): RideTotals = byDate[date] ?: RideTotals.EMPTY

    /** Totals for local dates `[start, endExclusive)`. */
    fun totalsBetween(start: LocalDate, endExclusive: LocalDate): RideTotals =
        byDate.entries.fold(RideTotals.EMPTY) { acc, (date, totals) ->
            if (date >= start && date < endExclusive) acc + totals else acc
        }

    val dates: Set<LocalDate> get() = byDate.keys

    fun localDateOf(ride: RideSession): LocalDate = CalendarPeriods.localDate(ride.startedAt, zone)

    companion object {
        /** Indexes the counted rides (CountedRides) among [rides] in [zone]. */
        fun build(rides: List<RideSession>, zone: ZoneId): DailyRideIndex {
            val counted = rides.filter(CountedRides::isCounted)
            val byDate = counted.groupBy { CalendarPeriods.localDate(it.startedAt, zone) }
                .mapValues { (_, list) -> RideTotals.of(list) }
            return DailyRideIndex(zone, byDate, counted)
        }
    }
}

object RideAnalytics {

    /** The [count] most recent periods ending with the one containing today, oldest first. */
    fun buckets(index: DailyRideIndex, period: AnalyticsPeriod, calendar: CalendarContext, count: Int): List<PeriodBucket> {
        require(count > 0)
        val currentStart = CalendarPeriods.startOf(calendar.today, period, calendar.firstDayOfWeek)
        return (count - 1 downTo 0).map { back ->
            val start = CalendarPeriods.plus(currentStart, period, -back.toLong())
            val end = CalendarPeriods.plus(start, period, 1)
            PeriodBucket(period, start, end, index.totalsBetween(start, end))
        }
    }

    fun goals(index: DailyRideIndex, calendar: CalendarContext, dailyGoalMeters: Double, weeklyGoalMeters: Double): GoalSummary {
        val today = calendar.today
        val weekStart = CalendarPeriods.startOf(today, AnalyticsPeriod.WEEK, calendar.firstDayOfWeek)
        val todayStatus = GoalStatus(dailyGoalMeters, index.totalsOn(today).distanceMeters)
        val weekStatus = GoalStatus(weeklyGoalMeters, index.totalsBetween(weekStart, weekStart.plusWeeks(1)).distanceMeters)

        val earliest = index.dates.minOrNull()

        /** Consecutive met periods going back from the current one ([at] maps 0, -1, -2 … to period starts). */
        fun streak(currentMet: Boolean, lowerBound: LocalDate?, at: (Long) -> LocalDate, met: (LocalDate) -> Boolean): Int {
            if (lowerBound == null) return 0
            var n = 0
            var back = if (currentMet) 0L else 1L
            while (true) {
                val start = at(-back)
                if (start < lowerBound || !met(start)) return n
                n++
                back++
            }
        }

        val dailyStreak = if (dailyGoalMeters <= 0) 0 else streak(
            todayStatus.isMet,
            earliest,
            { today.plusDays(it) },
            { index.totalsOn(it).distanceMeters >= dailyGoalMeters },
        )
        val weeklyStreak = if (weeklyGoalMeters <= 0) 0 else streak(
            weekStatus.isMet,
            earliest?.let { CalendarPeriods.startOf(it, AnalyticsPeriod.WEEK, calendar.firstDayOfWeek) },
            { weekStart.plusWeeks(it) },
            { index.totalsBetween(it, it.plusWeeks(1)).distanceMeters >= weeklyGoalMeters },
        )
        val daysMet = if (dailyGoalMeters <= 0) 0 else generateSequence(weekStart) { it.plusDays(1) }
            .takeWhile { it <= today }
            .count { index.totalsOn(it).distanceMeters >= dailyGoalMeters }
        return GoalSummary(todayStatus, weekStatus, dailyStreak, weeklyStreak, daysMet)
    }
}

/** Builds a [ProgressReport]; bucket counts per period are chosen for a phone-width chart. */
object ProgressReportBuilder {
    fun bucketCount(period: AnalyticsPeriod): Int = when (period) {
        AnalyticsPeriod.DAY -> 7
        AnalyticsPeriod.WEEK -> 8
        AnalyticsPeriod.MONTH -> 12
    }

    fun build(
        rides: List<RideSession>,
        period: AnalyticsPeriod,
        calendar: CalendarContext,
        dailyGoalMeters: Double,
        weeklyGoalMeters: Double,
    ): ProgressReport {
        val index = DailyRideIndex.build(rides, calendar.zone)
        return ProgressReport(
            period = period,
            buckets = RideAnalytics.buckets(index, period, calendar, bucketCount(period)),
            bucketGoalMeters = when (period) {
                AnalyticsPeriod.DAY -> dailyGoalMeters
                AnalyticsPeriod.WEEK -> weeklyGoalMeters
                AnalyticsPeriod.MONTH -> null
            },
            goals = RideAnalytics.goals(index, calendar, dailyGoalMeters, weeklyGoalMeters),
            records = PersonalRecordFinder.find(index, calendar.firstDayOfWeek),
            allTime = RideTotals.of(index.rides),
        )
    }
}
