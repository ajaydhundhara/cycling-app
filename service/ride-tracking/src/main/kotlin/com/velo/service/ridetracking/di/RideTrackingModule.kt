package com.velo.service.ridetracking.di

import com.velo.domain.repository.tracking.RideSessionController
import com.velo.service.ridetracking.ServiceRideSessionController
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class RideTrackingModule {
    @Binds
    abstract fun bindRideSessionController(impl: ServiceRideSessionController): RideSessionController
}
