package com.velo.domain.analytics

import com.velo.core.model.RideSession
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** A record set by one ride. [value] is in SI units (m, ms, m/s). */
data class RideRecord(val rideId: UUID, val startedAt: Instant, val value: Double)

/** A record set by a calendar period (best day / week / month by distance). */
data class PeriodRecord(val period: AnalyticsPeriod, val start: LocalDate, val distanceMeters: Double)

/** Longest run of consecutive local days with at least one ride. */
data class StreakRecord(val days: Int, val first: LocalDate, val last: LocalDate)

/**
 * Personal records over all counted rides. Every field is null until a ride sets it; values are
 * never invented. On a tie the earlier ride keeps the record (it was achieved first).
 */
data class PersonalRecords(
    val longestDistance: RideRecord? = null,
    val longestMovingTime: RideRecord? = null,
    /** Highest ride average speed, among rides of at least [PersonalRecordFinder.MIN_DISTANCE_FOR_AVERAGE_M] and [PersonalRecordFinder.MIN_MOVING_FOR_AVERAGE_MS]. */
    val fastestAverageSpeed: RideRecord? = null,
    val topSpeed: RideRecord? = null,
    val mostElevationGain: RideRecord? = null,
    val bestDay: PeriodRecord? = null,
    val bestWeek: PeriodRecord? = null,
    val bestMonth: PeriodRecord? = null,
    val longestStreak: StreakRecord? = null,
) {
    val isEmpty: Boolean get() = this == PersonalRecords()
}

object PersonalRecordFinder {
    /** A short test ride would otherwise hold the average-speed record with a few noisy metres. */
    const val MIN_DISTANCE_FOR_AVERAGE_M = 5_000.0
    const val MIN_MOVING_FOR_AVERAGE_MS = 10 * 60_000L

    fun find(index: DailyRideIndex, firstDayOfWeek: DayOfWeek): PersonalRecords {
        val rides = index.rides.sortedBy { it.startedAt }
        if (rides.isEmpty()) return PersonalRecords()

        fun best(eligible: (RideSession) -> Boolean = { true }, value: (RideSession) -> Double): RideRecord? {
            var record: RideRecord? = null
            for (ride in rides) {
                if (!eligible(ride)) continue
                val v = value(ride)
                if (!v.isFinite() || v <= 0) continue
                if (record == null || v > record.value) record = RideRecord(ride.id, ride.startedAt, v)
            }
            return record
        }

        fun bestPeriod(period: AnalyticsPeriod): PeriodRecord? = index.dates
            .map { CalendarPeriods.startOf(it, period, firstDayOfWeek) }
            .distinct()
            .sorted()
            .map { start -> PeriodRecord(period, start, index.totalsBetween(start, CalendarPeriods.plus(start, period, 1)).distanceMeters) }
            .filter { it.distanceMeters > 0 }
            .fold(null as PeriodRecord?) { best, p -> if (best == null || p.distanceMeters > best.distanceMeters) p else best }

        return PersonalRecords(
            longestDistance = best { it.totalDistanceMeters },
            longestMovingTime = best { it.movingDurationMillis.toDouble() },
            fastestAverageSpeed = best(
                eligible = { it.totalDistanceMeters >= MIN_DISTANCE_FOR_AVERAGE_M && it.movingDurationMillis >= MIN_MOVING_FOR_AVERAGE_MS },
                value = { it.totalDistanceMeters / (it.movingDurationMillis / 1_000.0) },
            ),
            topSpeed = best { it.maxSpeedMps },
            mostElevationGain = best { it.elevationGainMeters },
            bestDay = bestPeriod(AnalyticsPeriod.DAY),
            bestWeek = bestPeriod(AnalyticsPeriod.WEEK),
            bestMonth = bestPeriod(AnalyticsPeriod.MONTH),
            longestStreak = longestStreak(index.dates),
        )
    }

    private fun longestStreak(dates: Set<LocalDate>): StreakRecord? {
        var best: StreakRecord? = null
        var runStart: LocalDate? = null
        var previous: LocalDate? = null
        for (date in dates.sorted()) {
            if (previous == null || date != previous.plusDays(1)) runStart = date
            val days = (date.toEpochDay() - runStart!!.toEpochDay() + 1).toInt()
            if (best == null || days > best.days) best = StreakRecord(days, runStart, date)
            previous = date
        }
        return best
    }
}
