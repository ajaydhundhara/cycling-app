package com.velo.domain.usecase

import com.velo.core.model.ThemePreference
import com.velo.core.model.TrackingMode
import com.velo.core.model.UnitSystem
import com.velo.domain.repository.UserPreferencesRepository
import javax.inject.Inject

/** Updates simple, unvalidated preferences (theme, units, screen, high contrast, tracking mode). */
class UpdateDisplayPreferencesUseCase @Inject constructor(
    private val repository: UserPreferencesRepository,
) {
    suspend fun setTheme(theme: ThemePreference) = repository.setTheme(theme)
    suspend fun setUnitSystem(unitSystem: UnitSystem) = repository.setUnitSystem(unitSystem)
    suspend fun setKeepScreenAwakeDuringRide(enabled: Boolean) = repository.setKeepScreenAwakeDuringRide(enabled)
    suspend fun setHighContrastRide(enabled: Boolean) = repository.setHighContrastRide(enabled)
    suspend fun setPreferredTrackingMode(mode: TrackingMode) = repository.setPreferredTrackingMode(mode)
}
