package com.velo.core.location

import android.Manifest
import android.app.Application
import android.content.Context
import android.location.Location
import android.location.LocationManager
import androidx.test.core.app.ApplicationProvider
import com.google.android.gms.location.FusedLocationProviderClient
import com.velo.core.model.LocationAvailability
import com.velo.core.model.LocationPermission
import com.velo.domain.repository.location.LocationUnavailableException
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class LocationTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val locationManager = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private fun setLocationEnabled(enabled: Boolean) = shadowOf(locationManager).setLocationEnabled(enabled)

    @Test
    fun `full fix maps every field`() {
        val location = Location("fused").apply {
            latitude = 52.52; longitude = 13.405; altitude = 34.5; accuracy = 4.2f
            speed = 6.5f; speedAccuracyMetersPerSecond = 0.4f; time = 1_780_000_000_000; elapsedRealtimeNanos = 123_456_789
        }
        val s = location.toSample()
        assertEquals(52.52, s.latitude, 0.0)
        assertEquals(13.405, s.longitude, 0.0)
        assertEquals(34.5, s.altitudeMeters!!, 0.0)
        assertEquals(4.2f, s.horizontalAccuracyMeters!!, 0f)
        assertEquals(6.5f, s.speedMps!!, 0f)
        assertEquals(0.4f, s.speedAccuracyMps!!, 0f)
        assertEquals(1_780_000_000_000, s.timeMillis)
        assertEquals(123_456_789, s.elapsedRealtimeNanos)
    }

    @Test
    fun `missing optional fields map to null not zero`() {
        val s = Location("fused").apply { latitude = 1.0; longitude = 2.0 }.toSample()
        assertNull(s.altitudeMeters)
        assertNull(s.horizontalAccuracyMeters)
        assertNull(s.speedMps)
        assertNull(s.speedAccuracyMps)
    }

    @Test
    fun `availability reflects permissions and location switch`() = runTest {
        setLocationEnabled(false)
        val checker = AndroidLocationAvailability(app)
        assertEquals(LocationAvailability(LocationPermission.DENIED, false), checker.current)

        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        assertEquals(LocationPermission.APPROXIMATE, checker.current.permission)

        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        setLocationEnabled(true)
        checker.refresh()
        val available = checker.availability.first()
        assertEquals(LocationAvailability(LocationPermission.PRECISE, true), available)
        assertEquals(true, available.canTrack)
    }

    @Test
    fun `start without permission fails without touching play services`() = runTest {
        setLocationEnabled(true)
        val client = mockk<FusedLocationProviderClient>()
        val provider = FusedLocationProvider(AndroidLocationAvailability(app)) { client }
        try {
            provider.start()
            fail("expected LocationUnavailableException")
        } catch (expected: LocationUnavailableException) {
        }
        verify(exactly = 0) { client.requestLocationUpdates(any(), any<com.google.android.gms.location.LocationCallback>(), any()) }
    }

    @Test
    fun `start with location switched off fails`() = runTest {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        setLocationEnabled(false)
        val provider = FusedLocationProvider(AndroidLocationAvailability(app)) { mockk() }
        val result = runCatching { provider.start() }
        assertEquals(LocationUnavailableException::class, result.exceptionOrNull()!!::class)
    }

    @Test
    fun `stop before start is a no-op`() = runTest {
        val provider = FusedLocationProvider(AndroidLocationAvailability(app)) { error("client must not be created") }
        provider.stop()
    }
}
