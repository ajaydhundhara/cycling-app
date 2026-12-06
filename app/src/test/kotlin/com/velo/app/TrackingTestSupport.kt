package com.velo.app

import android.os.Looper
import com.velo.core.model.LocationAvailability
import com.velo.core.model.LocationPermission
import com.velo.core.model.LocationSample
import com.velo.domain.repository.fake.FakeLocationProvider
import org.robolectric.Shadows.shadowOf

/** Waits for work on the engine's background scope and on the main looper (service, Room). */
internal fun awaitUntil(timeoutMillis: Long = 10_000, message: String = "condition", condition: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMillis
    while (true) {
        shadowOf(Looper.getMainLooper()).idle()
        if (condition()) return
        check(System.currentTimeMillis() < deadline) { "Timed out waiting for $message" }
        Thread.sleep(10)
    }
}

internal fun grantedLocation() = FakeLocationProvider(LocationAvailability(LocationPermission.PRECISE, locationServicesEnabled = true))

/** A good fix at [nowNanos] on the test's monotonic clock. */
internal fun fix(nowNanos: Long, metersNorth: Double) = LocationSample(
    latitude = 52.52 + metersNorth / 111_195.0,
    longitude = 13.405,
    altitudeMeters = 34.0,
    horizontalAccuracyMeters = 4f,
    speedMps = 5f,
    speedAccuracyMps = 0.5f,
    timeMillis = System.currentTimeMillis(),
    elapsedRealtimeNanos = nowNanos,
)
