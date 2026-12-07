package com.velo.service.ridetracking

import android.app.Application
import android.app.Notification
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import android.content.pm.ServiceInfo
import com.velo.core.model.GpsSignal
import com.velo.core.model.SensorSignal
import com.velo.core.model.TrackingMode
import com.velo.core.model.LiveRideState
import com.velo.core.model.TrackingStatus
import com.velo.core.model.UnitSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS")
class RideNotificationTest {
    private val active = LiveRideState(
        status = TrackingStatus.ACTIVE,
        distanceMeters = 12_345.0,
        elapsedDurationMillis = 2_530_000,
        gpsSignal = GpsSignal.GOOD,
    )

    @Test
    fun `active ride shows distance, elapsed time, pause and finish`() {
        val c = rideNotificationContent(active, UnitSystem.METRIC, null, Locale.US)
        assertEquals(RideNotificationTitle.RECORDING, c.title)
        assertEquals("12.35 km · 42:10", c.metrics)
        assertNull(c.gpsWarning)
        assertEquals(listOf(RideNotificationAction.PAUSE, RideNotificationAction.FINISH), c.actions)
    }

    @Test
    fun `changes the notification does not show give equal content so the update is skipped`() {
        val base = rideNotificationContent(active, UnitSystem.METRIC, null, Locale.US)
        // Speed, a sub-second elapsed change and a distance change below display precision.
        val sameText = active.copy(currentSpeedMps = 9.1, elapsedDurationMillis = 2_530_400, distanceMeters = 12_346.0)
        assertEquals(base, rideNotificationContent(sameText, UnitSystem.METRIC, null, Locale.US))
        val nextSecond = active.copy(elapsedDurationMillis = 2_531_000)
        assertTrue(base != rideNotificationContent(nextSecond, UnitSystem.METRIC, null, Locale.US))
    }

    @Test
    fun `imperial units are respected`() {
        assertEquals("7.67 mi · 42:10", rideNotificationContent(active, UnitSystem.IMPERIAL, null, Locale.US).metrics)
    }

    @Test
    fun `paused and recovered rides offer resume`() {
        val paused = rideNotificationContent(active.copy(status = TrackingStatus.PAUSED), UnitSystem.METRIC, null)
        assertEquals(RideNotificationTitle.PAUSED, paused.title)
        assertEquals(listOf(RideNotificationAction.RESUME, RideNotificationAction.FINISH), paused.actions)
        val recovered = rideNotificationContent(active.copy(status = TrackingStatus.PAUSED, recoveredFromInterruption = true), UnitSystem.METRIC, null)
        assertEquals(RideNotificationTitle.RECOVERED, recovered.title)
    }

    @Test
    fun `gps problems are shown only while recording`() {
        GpsSignal.entries.forEach { signal ->
            val c = rideNotificationContent(active.copy(gpsSignal = signal), UnitSystem.METRIC, null)
            val expected = signal in setOf(GpsSignal.ACQUIRING, GpsSignal.WEAK, GpsSignal.LOST)
            assertEquals(signal.name, expected, c.gpsWarning == signal)
        }
        assertNull(rideNotificationContent(active.copy(status = TrackingStatus.PAUSED, gpsSignal = GpsSignal.LOST), UnitSystem.METRIC, null).gpsWarning)
    }

    @Test
    fun `idle engine shows restoring without actions`() {
        val c = rideNotificationContent(LiveRideState.Idle, UnitSystem.METRIC, null)
        assertEquals(RideNotificationTitle.RESTORING, c.title)
        assertTrue(c.actions.isEmpty())
    }

    @Test
    fun `built notification is ongoing with service actions`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val notifications = RideNotifications(app).apply { ensureChannel() }
        val n = notifications.build(rideNotificationContent(active, UnitSystem.METRIC, RideProblem.SAVE_FAILED, Locale.US))

        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(RideNotifications.CHANNEL_ID, n.channelId)
        assertEquals("Recording ride", n.extras.getCharSequence(NotificationCompat.EXTRA_TITLE).toString())
        assertEquals("The ride could not be saved. Tap Finish to try again.", n.extras.getCharSequence(NotificationCompat.EXTRA_TEXT).toString())
        assertEquals(listOf("Pause", "Finish"), n.actions.map { it.title.toString() })
        val pauseIntent = shadowOf(n.actions[0].actionIntent).savedIntent
        assertEquals(RideTrackingService.ACTION_PAUSE, pauseIntent.action)
        assertEquals(RideTrackingService::class.java.name, pauseIntent.component!!.className)
        assertEquals(RideTrackingService.ACTION_FINISH, shadowOf(n.actions[1].actionIntent).savedIntent.action)
    }

    @Test
    fun `sensor problems are shown only while recording`() {
        val sensorRide = active.copy(trackingMode = TrackingMode.SENSORS_ONLY, gpsSignal = GpsSignal.OFF)
        SensorSignal.entries.forEach { signal ->
            val c = rideNotificationContent(sensorRide.copy(sensorSignal = signal), UnitSystem.METRIC, null)
            val expected = signal !in setOf(SensorSignal.OFF, SensorSignal.RECEIVING)
            assertEquals(signal.name, expected, c.sensorWarning == signal)
            assertNull("GPS is not used in sensor-only mode", c.gpsWarning)
        }
        val paused = sensorRide.copy(status = TrackingStatus.PAUSED, sensorSignal = SensorSignal.RECONNECTING)
        assertNull(rideNotificationContent(paused, UnitSystem.METRIC, null).sensorWarning)

        val app = ApplicationProvider.getApplicationContext<Application>()
        val n = RideNotifications(app).build(
            rideNotificationContent(sensorRide.copy(sensorSignal = SensorSignal.RECONNECTING), UnitSystem.METRIC, null, Locale.US),
        )
        assertTrue(n.extras.getCharSequence(NotificationCompat.EXTRA_TEXT).toString().endsWith("Sensor disconnected, reconnecting"))
    }

    @Test
    fun `foreground service types follow the tracking mode and permissions`() {
        val location = ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
        val device = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
        fun types(mode: TrackingMode?, loc: Boolean = true, bt: Boolean = true, sdk: Int = 36) =
            RideTrackingService.foregroundServiceTypes(mode, sdk, loc, bt)
        assertEquals(location, types(TrackingMode.GPS_ONLY))
        assertEquals(device, types(TrackingMode.SENSORS_ONLY))
        assertEquals(location or device, types(TrackingMode.HYBRID))
        assertEquals("hybrid without Bluetooth permission still records GPS", location, types(TrackingMode.HYBRID, bt = false))
        assertNull(types(TrackingMode.GPS_ONLY, loc = false))
        assertNull(types(TrackingMode.SENSORS_ONLY, bt = false))
        assertEquals("sticky restart: from permissions", location or device, types(null))
        assertEquals(device, types(null, loc = false))
        assertNull(types(null, loc = false, bt = false))
        assertEquals("before Android 10 no types are passed", 0, types(TrackingMode.SENSORS_ONLY, sdk = 28))
    }
}
