package com.velo.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.velo.core.database.entity.BicycleSettingsEntity
import com.velo.core.database.entity.RideSensorSampleEntity
import com.velo.core.database.entity.SensorDeviceEntity
import kotlinx.coroutines.flow.Flow
import java.util.UUID

@Dao
abstract class SensorDao {
    @Query("SELECT * FROM sensor_device ORDER BY display_name")
    abstract fun observeAll(): Flow<List<SensorDeviceEntity>>

    @Query("SELECT COUNT(*) FROM sensor_device WHERE id = :id")
    protected abstract suspend fun countById(id: UUID): Int

    @Insert
    protected abstract suspend fun insert(device: SensorDeviceEntity)

    @Update
    protected abstract suspend fun update(device: SensorDeviceEntity)

    /**
     * Inserts or updates by primary key. Room's `@Upsert` is not used here: it turns any unique
     * constraint failure into an update by id, which would silently drop a second device that
     * reuses an address. This version lets the `device_address` constraint fail loudly.
     */
    @Transaction
    open suspend fun upsert(device: SensorDeviceEntity) {
        if (countById(device.id) == 0) insert(device) else update(device)
    }

    @Query("DELETE FROM sensor_device WHERE id = :id")
    abstract suspend fun delete(id: UUID)

    @Insert
    abstract suspend fun insertSamples(samples: List<RideSensorSampleEntity>)

    @Query("SELECT * FROM ride_sensor_sample WHERE ride_id = :rideId ORDER BY recorded_at, id")
    abstract suspend fun getSamples(rideId: UUID): List<RideSensorSampleEntity>
}

@Dao
interface BicycleSettingsDao {
    @Query("SELECT * FROM bicycle_settings WHERE id = ${BicycleSettingsEntity.SINGLETON_ID}")
    fun observe(): Flow<BicycleSettingsEntity?>

    @Upsert
    suspend fun upsert(settings: BicycleSettingsEntity)
}
