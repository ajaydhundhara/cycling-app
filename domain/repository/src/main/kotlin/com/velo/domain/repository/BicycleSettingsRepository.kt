package com.velo.domain.repository

import com.velo.core.model.BicycleSettings
import kotlinx.coroutines.flow.Flow

interface BicycleSettingsRepository {
    /** Emits defaults until the user saves settings. */
    val settings: Flow<BicycleSettings>

    suspend fun update(settings: BicycleSettings)
}
