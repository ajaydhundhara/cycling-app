package com.velo.core.database.di

import android.content.Context
import androidx.room.Room
import com.velo.core.database.VeloDatabase
import com.velo.core.database.dao.BicycleSettingsDao
import com.velo.core.database.dao.RideDao
import com.velo.core.database.dao.SensorDao
import com.velo.core.database.repository.RoomBicycleSettingsRepository
import com.velo.core.database.repository.RoomRideRepository
import com.velo.core.database.repository.RoomSensorDeviceRepository
import com.velo.domain.repository.BicycleSettingsRepository
import com.velo.domain.repository.RideRepository
import com.velo.domain.repository.SensorDeviceRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): VeloDatabase =
        Room.databaseBuilder(context, VeloDatabase::class.java, VeloDatabase.NAME)
            .addMigrations(*VeloDatabase.ALL_MIGRATIONS)
            .build()

    @Provides fun provideRideDao(db: VeloDatabase): RideDao = db.rideDao()
    @Provides fun provideSensorDao(db: VeloDatabase): SensorDao = db.sensorDao()
    @Provides fun provideBicycleSettingsDao(db: VeloDatabase): BicycleSettingsDao = db.bicycleSettingsDao()
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class RepositoryBindingModule {
    @Binds @Singleton abstract fun bindRideRepository(impl: RoomRideRepository): RideRepository
    @Binds @Singleton abstract fun bindBicycleSettingsRepository(impl: RoomBicycleSettingsRepository): BicycleSettingsRepository
    @Binds @Singleton abstract fun bindSensorDeviceRepository(impl: RoomSensorDeviceRepository): SensorDeviceRepository
}
