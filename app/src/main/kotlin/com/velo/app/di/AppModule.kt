package com.velo.app.di

import com.velo.app.BuildConfig
import com.velo.core.common.ApplicationScope
import com.velo.core.common.Dispatcher
import com.velo.core.common.VeloDispatcher
import com.velo.core.model.AppInfo
import com.velo.core.tracking.TrackingEngineConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.time.Clock
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Dispatcher(VeloDispatcher.IO)
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @Dispatcher(VeloDispatcher.Default)
    fun provideDefaultDispatcher(): CoroutineDispatcher = Dispatchers.Default

    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(
        @Dispatcher(VeloDispatcher.Default) dispatcher: CoroutineDispatcher,
    ): CoroutineScope = CoroutineScope(SupervisorJob() + dispatcher)

    /** Wall clock in the device's current zone. Inject this rather than calling `now()` directly. */
    @Provides
    fun provideClock(): Clock = Clock.systemDefaultZone()

    /** GPS filter thresholds and persistence batching; defaults are documented in docs/TRACKING_ENGINE.md. */
    @Provides
    fun provideTrackingEngineConfig(): TrackingEngineConfig = TrackingEngineConfig()

    @Provides
    fun provideAppInfo(): AppInfo = AppInfo(
        versionName = BuildConfig.VERSION_NAME,
        versionCode = BuildConfig.VERSION_CODE.toLong(),
        isDebugBuild = BuildConfig.DEBUG,
    )
}
