package com.velo.core.location.di

import com.velo.core.location.AndroidMonotonicClock
import com.velo.core.location.FusedLocationProvider
import com.velo.domain.repository.MonotonicClock
import com.velo.domain.repository.location.LocationProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class LocationModule {
    @Binds
    abstract fun bindLocationProvider(impl: FusedLocationProvider): LocationProvider

    @Binds
    abstract fun bindMonotonicClock(impl: AndroidMonotonicClock): MonotonicClock
}
