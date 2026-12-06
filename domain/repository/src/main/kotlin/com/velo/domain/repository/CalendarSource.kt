package com.velo.domain.repository

import com.velo.core.model.CalendarContext
import kotlinx.coroutines.flow.Flow

/**
 * The user's current local calendar (time zone, date, first day of week).
 *
 * Emits immediately, again whenever the time zone, the clock, the date or the locale changes,
 * and at least once a minute so "today" rolls over at local midnight.
 */
interface CalendarSource {
    fun observe(): Flow<CalendarContext>
}
