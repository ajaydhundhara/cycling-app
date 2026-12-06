package com.velo.domain.usecase

import com.velo.core.model.UnitSystem
import com.velo.core.model.UserPreferences
import com.velo.domain.repository.fake.FakeUserPreferencesRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class SetDistanceGoalUseCaseTest {
    private val repository = FakeUserPreferencesRepository()
    private val useCase = SetDistanceGoalUseCase(repository)

    @Test
    fun `valid metric daily goal is stored in metres`() = runTest {
        val result = useCase("25", UnitSystem.METRIC, GoalPeriod.DAILY)
        assertEquals(GoalValidation.Valid(25_000.0), result)
        assertEquals(25_000.0, repository.state.value.dailyGoalMeters, 1e-9)
    }

    @Test
    fun `imperial weekly goal is converted from miles`() = runTest {
        val result = useCase("50", UnitSystem.IMPERIAL, GoalPeriod.WEEKLY)
        assertEquals(GoalValidation.Valid(80_467.2), result)
        assertEquals(80_467.2, repository.state.value.weeklyGoalMeters, 1e-6)
    }

    @Test
    fun `comma decimal separator is accepted`() {
        assertEquals(GoalValidation.Valid(12_500.0), useCase.validate("12,5", UnitSystem.METRIC, GoalPeriod.DAILY))
    }

    @Test
    fun `invalid input is rejected and not persisted`() = runTest {
        assertEquals(GoalValidation.NotANumber, useCase("abc", UnitSystem.METRIC, GoalPeriod.DAILY))
        assertEquals(GoalValidation.NotANumber, useCase("", UnitSystem.METRIC, GoalPeriod.DAILY))
        assertEquals(GoalValidation.NotANumber, useCase("NaN", UnitSystem.METRIC, GoalPeriod.DAILY))
        assertEquals(GoalValidation.TooSmall, useCase("0", UnitSystem.METRIC, GoalPeriod.DAILY))
        assertEquals(GoalValidation.TooSmall, useCase("-5", UnitSystem.METRIC, GoalPeriod.DAILY))
        assertEquals(GoalValidation.TooLarge, useCase("1001", UnitSystem.METRIC, GoalPeriod.DAILY))
        assertEquals(UserPreferences.DEFAULT_DAILY_GOAL_METERS, repository.state.value.dailyGoalMeters, 1e-9)
    }

    @Test
    fun `weekly limit is larger than daily limit`() {
        assertEquals(GoalValidation.Valid(2_000_000.0), useCase.validate("2000", UnitSystem.METRIC, GoalPeriod.WEEKLY))
        assertEquals(GoalValidation.TooLarge, useCase.validate("2000", UnitSystem.METRIC, GoalPeriod.DAILY))
    }
}
