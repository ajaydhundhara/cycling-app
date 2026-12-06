package com.velo.core.database.repository

import com.velo.core.database.dao.BicycleSettingsDao
import com.velo.core.database.dao.SensorDao
import com.velo.core.database.entity.toEntity
import com.velo.core.database.entity.toModel
import com.velo.core.model.BicycleSettings
import com.velo.core.model.RideSensorSample
import com.velo.core.model.SensorDevice
import com.velo.domain.repository.BicycleSettingsRepository
import com.velo.domain.repository.SensorDeviceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject

internal class RoomBicycleSettingsRepository @Inject constructor(
    private val dao: BicycleSettingsDao,
) : BicycleSettingsRepository {
    override val settings: Flow<BicycleSettings> = dao.observe().map { it?.toModel() ?: BicycleSettings.default() }

    override suspend fun update(settings: BicycleSettings) {
        require(settings.wheelCircumferenceMm in BicycleSettings.MIN_WHEEL_CIRCUMFERENCE_MM..BicycleSettings.MAX_WHEEL_CIRCUMFERENCE_MM) {
            "Wheel circumference out of range: ${settings.wheelCircumferenceMm} mm"
        }
        require(settings.bicycleName.isNotBlank()) { "Bicycle name must not be blank" }
        dao.upsert(settings.toEntity())
    }
}

internal class RoomSensorDeviceRepository @Inject constructor(
    private val dao: SensorDao,
) : SensorDeviceRepository {
    override fun observeDevices() = dao.observeAll().map { list -> list.map { it.toModel() } }
    override suspend fun upsert(device: SensorDevice) = dao.upsert(device.toEntity())
    override suspend fun delete(id: UUID) = dao.delete(id)
    override suspend fun addSamples(samples: List<RideSensorSample>) = dao.insertSamples(samples.map { it.toEntity() })
    override suspend fun getSamples(rideId: UUID) = dao.getSamples(rideId).map { it.toModel() }
}
