package com.velo.feature.home

import com.velo.core.model.DayPeriod
import com.velo.core.model.UnitSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class HomeUiStateTest {
    private fun ready(goal: Double = 20_000.0, today: TodayStats? = null, weekly: List<DayDistance> = emptyList()) =
        HomeUiState.Ready(DayPeriod.MORNING, LocalDate.of(2026, 6, 1), UnitSystem.METRIC, goal, today, weekly)

    @Test
    fun `goal progress is zero without rides`() {
        assertEquals(0f, ready().dailyGoalProgress, 0f)
    }

    @Test
    fun `goal progress is a raw ratio and may exceed one`() {
        assertEquals(0.5f, ready(today = TodayStats(10_000.0, 1, 1.0, 1)).dailyGoalProgress, 1e-6f)
        assertEquals(1.5f, ready(today = TodayStats(30_000.0, 1, 1.0, 1)).dailyGoalProgress, 1e-6f)
    }

    @Test
    fun `non positive goal yields zero progress`() {
        assertEquals(0f, ready(goal = 0.0, today = TodayStats(10_000.0, 1, 1.0, 1)).dailyGoalProgress, 0f)
    }

    @Test
    fun `weekly data requires at least one non zero day`() {
        val zeros = DayOfWeek.entries.map { DayDistance(it, 0.0, false) }
        assertFalse(ready(weekly = zeros).hasWeeklyData)
        assertTrue(ready(weekly = zeros.map { if (it.day == DayOfWeek.MONDAY) it.copy(distanceMeters = 1.0) else it }).hasWeeklyData)
    }
}
