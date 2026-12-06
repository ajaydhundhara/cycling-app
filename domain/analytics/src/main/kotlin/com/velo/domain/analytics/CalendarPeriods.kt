package com.velo.domain.analytics

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

enum class AnalyticsPeriod { DAY, WEEK, MONTH }

/**
 * Local calendar arithmetic. Periods are defined on [LocalDate]s, so a day is always one
 * calendar day whether it lasts 23, 24 or 25 hours (DST), and a week starts on the locale's
 * first day of the week.
 */
object CalendarPeriods {

    /** The local date on which [instant] falls in [zone]. */
    fun localDate(instant: Instant, zone: ZoneId): LocalDate = instant.atZone(zone).toLocalDate()

    /** First day of the period that contains [date]. */
    fun startOf(date: LocalDate, period: AnalyticsPeriod, firstDayOfWeek: DayOfWeek): LocalDate = when (period) {
        AnalyticsPeriod.DAY -> date
        AnalyticsPeriod.WEEK -> date.with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
        AnalyticsPeriod.MONTH -> date.withDayOfMonth(1)
    }

    fun plus(start: LocalDate, period: AnalyticsPeriod, count: Long): LocalDate = when (period) {
        AnalyticsPeriod.DAY -> start.plusDays(count)
        AnalyticsPeriod.WEEK -> start.plusWeeks(count)
        AnalyticsPeriod.MONTH -> start.plusMonths(count)
    }

    /**
     * The instants `[from, to)` covering local dates `[start, endExclusive)` in [zone].
     * `atStartOfDay` resolves DST gaps (a day starting at 01:00) correctly.
     */
    fun instantRange(start: LocalDate, endExclusive: LocalDate, zone: ZoneId): Pair<Instant, Instant> =
        start.atStartOfDay(zone).toInstant() to endExclusive.atStartOfDay(zone).toInstant()
}
