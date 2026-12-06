package com.velo.domain.repository.fake

import com.velo.core.model.BicycleSettings
import com.velo.domain.repository.BicycleSettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow

class FakeBicycleSettingsRepository(initial: BicycleSettings = BicycleSettings.default()) : BicycleSettingsRepository {
    val state = MutableStateFlow(initial)
    override val settings = state
    override suspend fun update(settings: BicycleSettings) { state.value = settings }
}
