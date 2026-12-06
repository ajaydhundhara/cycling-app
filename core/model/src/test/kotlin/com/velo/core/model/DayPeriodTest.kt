package com.velo.core.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

class DayPeriodTest {
    @Test
    fun `boundaries map to expected periods`() {
        assertEquals(DayPeriod.NIGHT, DayPeriod.of(LocalTime.of(4, 59)))
        assertEquals(DayPeriod.MORNING, DayPeriod.of(LocalTime.of(5, 0)))
        assertEquals(DayPeriod.MORNING, DayPeriod.of(LocalTime.of(11, 59)))
        assertEquals(DayPeriod.AFTERNOON, DayPeriod.of(LocalTime.of(12, 0)))
        assertEquals(DayPeriod.AFTERNOON, DayPeriod.of(LocalTime.of(16, 59)))
        assertEquals(DayPeriod.EVENING, DayPeriod.of(LocalTime.of(17, 0)))
        assertEquals(DayPeriod.EVENING, DayPeriod.of(LocalTime.of(21, 59)))
        assertEquals(DayPeriod.NIGHT, DayPeriod.of(LocalTime.of(22, 0)))
        assertEquals(DayPeriod.NIGHT, DayPeriod.of(LocalTime.MIDNIGHT))
    }
}
