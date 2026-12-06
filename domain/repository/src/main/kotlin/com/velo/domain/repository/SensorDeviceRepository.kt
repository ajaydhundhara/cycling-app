package com.velo.domain.repository

import com.velo.core.model.RideSensorSample
import com.velo.core.model.SensorDevice
import kotlinx.coroutines.flow.Flow
import java.util.UUID

/** Persistence for known BLE sensors and their ride samples. BLE itself arrives in Milestone 7. */
interface SensorDeviceRepository {
    fun observeDevices(): Flow<List<SensorDevice>>
    suspend fun upsert(device: SensorDevice)
    suspend fun delete(id: UUID)
    suspend fun addSamples(samples: List<RideSensorSample>)
    suspend fun getSamples(rideId: UUID): List<RideSensorSample>
}
