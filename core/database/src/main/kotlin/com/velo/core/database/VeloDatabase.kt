package com.velo.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import com.velo.core.database.dao.BicycleSettingsDao
import com.velo.core.database.dao.RideDao
import com.velo.core.database.dao.SensorDao
import com.velo.core.database.entity.BicycleSettingsEntity
import com.velo.core.database.entity.RideSensorSampleEntity
import com.velo.core.database.entity.RideSessionEntity
import com.velo.core.database.entity.RideTrackPointEntity
import com.velo.core.database.entity.SensorDeviceEntity
import com.velo.core.database.entity.TrackingStateEntity

/**
 * VELO local database. Schemas are exported to `core/database/schemas/` and committed.
 * Every version bump must add a [Migration] to [ALL_MIGRATIONS] plus a migration test;
 * destructive migration is never enabled (ride history is irreplaceable).
 */
@Database(
    entities = [
        RideSessionEntity::class,
        RideTrackPointEntity::class,
        TrackingStateEntity::class,
        SensorDeviceEntity::class,
        RideSensorSampleEntity::class,
        BicycleSettingsEntity::class,
    ],
    version = VeloDatabase.VERSION,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class VeloDatabase : RoomDatabase() {
    abstract fun rideDao(): RideDao
    abstract fun sensorDao(): SensorDao
    abstract fun bicycleSettingsDao(): BicycleSettingsDao

    companion object {
        const val VERSION = 1
        const val NAME = "velo.db"

        /** Registered migrations, oldest first. Empty while only version 1 exists. */
        val ALL_MIGRATIONS: Array<Migration> = emptyArray()
    }
}
