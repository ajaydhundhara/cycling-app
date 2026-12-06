package com.velo.domain.usecase

import com.velo.core.model.BicycleSettings
import com.velo.domain.repository.BicycleSettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject

class ObserveBicycleSettingsUseCase @Inject constructor(
    private val repository: BicycleSettingsRepository,
) {
    operator fun invoke(): Flow<BicycleSettings> = repository.settings.distinctUntilChanged()
}
