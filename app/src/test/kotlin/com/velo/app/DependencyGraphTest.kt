package com.velo.app

import com.velo.core.location.FusedLocationProvider
import com.velo.core.model.TrackingStatus
import com.velo.core.tracking.RideTrackingEngine
import com.velo.domain.repository.BicycleSettingsRepository
import com.velo.domain.repository.MonotonicClock
import com.velo.domain.repository.RideRepository
import com.velo.domain.repository.SensorDeviceRepository
import com.velo.domain.repository.location.LocationProvider
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.inject.Inject

/** The production Hilt graph provides the M2/M3 data and tracking layer. */
@HiltAndroidTest
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class)
class DependencyGraphTest {
    @get:Rule
    val hiltRule = HiltAndroidRule(this)

    @Inject lateinit var engine: RideTrackingEngine
    @Inject lateinit var engineAgain: RideTrackingEngine
    @Inject lateinit var locationProvider: LocationProvider
    @Inject lateinit var rideRepository: RideRepository
    @Inject lateinit var bicycleSettingsRepository: BicycleSettingsRepository
    @Inject lateinit var sensorDeviceRepository: SensorDeviceRepository
    @Inject lateinit var monotonicClock: MonotonicClock

    @Before fun inject() = hiltRule.inject()

    @Test
    fun trackingLayerIsWired() = runTest {
        assertSame("engine must be a singleton", engine, engineAgain)
        assertTrue(locationProvider is FusedLocationProvider)
        assertEquals(TrackingStatus.IDLE, engine.state.value.status)
        assertNull(rideRepository.getRecoveryState())
        val t1 = monotonicClock.elapsedRealtimeNanos()
        assertTrue(monotonicClock.elapsedRealtimeNanos() >= t1)
    }
}
