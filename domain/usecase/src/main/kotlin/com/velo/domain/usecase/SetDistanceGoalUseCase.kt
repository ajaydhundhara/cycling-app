package com.velo.domain.usecase

import com.velo.core.common.UnitConversions
import com.velo.core.model.UnitSystem
import com.velo.domain.repository.UserPreferencesRepository
import javax.inject.Inject

enum class GoalPeriod { DAILY, WEEKLY }

sealed interface GoalValidation {
    data class Valid(val meters: Double) : GoalValidation
    data object NotANumber : GoalValidation
    data object TooSmall : GoalValidation
    data object TooLarge : GoalValidation
}

/**
 * Validates and stores a distance goal entered in the user's display unit.
 * Limits are generous but reject obviously invalid input (zero, negative, absurd).
 */
class SetDistanceGoalUseCase @Inject constructor(
    private val repository: UserPreferencesRepository,
) {
    fun validate(input: String, unitSystem: UnitSystem, period: GoalPeriod): GoalValidation {
        val value = input.trim().replace(',', '.').toDoubleOrNull()
            ?: return GoalValidation.NotANumber
        if (value.isNaN() || value.isInfinite()) return GoalValidation.NotANumber
        val meters = UnitConversions.distanceToMeters(value, unitSystem)
        return when {
            meters < MIN_GOAL_METERS -> GoalValidation.TooSmall
            meters > maxFor(period) -> GoalValidation.TooLarge
            else -> GoalValidation.Valid(meters)
        }
    }

    /** Returns the validation result; persists only when [GoalValidation.Valid]. */
    suspend operator fun invoke(input: String, unitSystem: UnitSystem, period: GoalPeriod): GoalValidation {
        val result = validate(input, unitSystem, period)
        if (result is GoalValidation.Valid) {
            when (period) {
                GoalPeriod.DAILY -> repository.setDailyGoalMeters(result.meters)
                GoalPeriod.WEEKLY -> repository.setWeeklyGoalMeters(result.meters)
            }
        }
        return result
    }

    companion object {
        const val MIN_GOAL_METERS = 500.0
        const val MAX_DAILY_GOAL_METERS = 1_000_000.0
        const val MAX_WEEKLY_GOAL_METERS = 5_000_000.0

        fun maxFor(period: GoalPeriod) = when (period) {
            GoalPeriod.DAILY -> MAX_DAILY_GOAL_METERS
            GoalPeriod.WEEKLY -> MAX_WEEKLY_GOAL_METERS
        }
    }
}
