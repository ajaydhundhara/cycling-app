package com.velo.service.ridetracking

import android.app.Application
import android.app.Notification
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import com.velo.core.model.GpsSignal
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
}
