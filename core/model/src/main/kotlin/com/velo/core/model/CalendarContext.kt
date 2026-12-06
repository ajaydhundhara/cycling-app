package com.velo.core.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * The user's local calendar right now: the current local date-time (in the device's current
 * time zone) and the first day of the week for their locale.
 *
 * Rides are stored in UTC. Every local grouping (today, this week, this month, date-range export)
 * is derived from this at the moment it is shown, so a time-zone change regroups past rides into
 * the new zone instead of mixing zones.
 */
data class CalendarContext(
    val now: ZonedDateTime,
    val firstDayOfWeek: DayOfWeek,
) {
    val zone: ZoneId get() = now.zone
    val today: LocalDate get() = now.toLocalDate()
}
