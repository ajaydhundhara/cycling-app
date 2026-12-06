package com.velo.core.model

import java.time.LocalTime

/** Part of the day, used for the Home greeting. */
enum class DayPeriod {
    MORNING,
    AFTERNOON,
    EVENING,
    NIGHT;

    companion object {
        fun of(time: LocalTime): DayPeriod = when (time.hour) {
            in 5..11 -> MORNING
            in 12..16 -> AFTERNOON
            in 17..21 -> EVENING
            else -> NIGHT
        }
    }
}
