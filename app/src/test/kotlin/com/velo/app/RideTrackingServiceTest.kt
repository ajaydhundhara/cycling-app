package com.velo.app

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import com.velo.core.location.di.LocationModule
import com.velo.core.model.LocationAvailability
import com.velo.core.model.LocationPermission
import com.velo.core.model.RideSession
import com.velo.core.model.RideStatus
import com.velo.core.model.StartResult
import com.velo.core.model.TrackingMode
import com.velo.core.model.TrackingRecoveryState
import com.velo.core.model.TrackingStatus
import com.velo.domain.repository.MonotonicClock
import com.velo.domain.repository.RideRepository
import com.velo.domain.repository.location.LocationProvider
import com.velo.domain.repository.tracking.RideSessionController
import com.velo.service.ridetracking.RideNotifications
import com.velo.service.ridetracking.RideTrackingService
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.android.testing.UninstallModules
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

/**
 * The real service, engine, Room database and notification wired by Hilt. Only the GPS source and
 * the monotonic clock are replaced, so fixes can be fed in deterministically.
 */
@HiltAndroidTest
@UninstallModules(LocationModule::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = HiltTestApplication::class, qualifiers = "en-rUS")
class RideTrackingServiceTest {
    @get:Rule
    val hiltRule = HiltAndroidRule(this)

    private val location = grantedLocation()

    @BindValue @JvmField
    val locationProvider: LocationProvider = location

    @BindValue @JvmField
    val monotonicClock: MonotonicClock = MonotonicClock { System.nanoTime() }

    @Inject lateinit var controller: RideSessionController
    @Inject lateinit var rides: RideRepository

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val notificationManager get() = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @Before fun inject() {
        // The fake provider reports location as granted; the platform must agree, because the
        // service only requests the location foreground type when the permission is held.
        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION)
        hiltRule.inject()
    }

    private fun startedServiceIntent() = shadowOf(app).nextStartedService

    private fun runService(controllerIntent: android.content.Intent?): ServiceController<RideTrackingService> =
        Robolectric.buildService(RideTrackingService::class.java, controllerIntent).create().startCommand(0, 1)

    private fun ServiceController<RideTrackingService>.command(action: String, startId: Int) {
        get().onStartCommand(RideTrackingService.intent(app, action), 0, startId)
    }

    private fun rideNotification(): Notification? =
        shadowOf(notificationManager).getNotification(RideNotifications.NOTIFICATION_ID)

    private fun Notification.title() = extras.getCharSequence(NotificationCompat.EXTRA_TITLE).toString()

    private fun startRide(): UUID {
        val result = runBlocking { controller.start(TrackingMode.GPS_ONLY) }
        return (result as StartResult.Started).rideId
    }

    @Test
    fun startingARideRunsTheForegroundServiceWithItsNotification() {
        startRide()
        val intent = startedServiceIntent()
        assertNotNull("service must be started", intent)
        assertEquals(RideTrackingService.ACTION_SHOW, intent.action)
        assertTrue("location updates running", location.isStarted)

        val service = runService(intent)
        val shadow = shadowOf(service.get())
        val foreground = shadow.lastForegroundNotification
        assertNotNull("startForeground called", foreground)
        assertEquals(RideNotifications.NOTIFICATION_ID, shadow.lastForegroundNotificationId)
        awaitUntil(message = "notification shows recording") { rideNotification()?.title() == "Recording ride" }
        val n = rideNotification()!!
        assertTrue(n.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals(listOf("Pause", "Finish"), n.actions.map { it.title.toString() })
    }

    @Test
    fun recordingContinuesWhileTheAppIsInTheBackground() {
        // No activity exists in this test: the service alone keeps the ride and its points flowing.
        val id = startRide()
        runService(startedServiceIntent())
        val t0 = System.nanoTime()
        repeat(5) { i -> location.emit(fix(t0 + i * 1_000_000_000L, metersNorth = i * 5.0)) }
        awaitUntil(message = "fixes processed") { controller.liveState.value.distanceMeters > 0.0 }
        assertEquals(TrackingStatus.ACTIVE, controller.liveState.value.status)
        assertEquals(id, controller.liveState.value.rideId)
    }

    @Test
    fun notificationActionsPauseResumeAndFinish() {
        val id = startRide()
        val service = runService(startedServiceIntent())

        service.command(RideTrackingService.ACTION_PAUSE, 2)
        awaitUntil(message = "paused") { controller.liveState.value.status == TrackingStatus.PAUSED }
        assertTrue("location stopped while paused", !location.isStarted)
        awaitUntil(message = "paused notification") { rideNotification()?.title() == "Ride paused" }
        assertEquals(listOf("Resume", "Finish"), rideNotification()!!.actions.map { it.title.toString() })

        service.command(RideTrackingService.ACTION_RESUME, 3)
        awaitUntil(message = "resumed") { controller.liveState.value.status == TrackingStatus.ACTIVE }
        assertTrue(location.isStarted)

        service.command(RideTrackingService.ACTION_FINISH, 4)
        awaitUntil(message = "finished") { controller.liveState.value.status == TrackingStatus.IDLE }
        awaitUntil(message = "service stopped") { shadowOf(service.get()).isStoppedBySelf }
        assertTrue("foreground removed", shadowOf(service.get()).isForegroundStopped)
        val stored = runBlocking { rides.getRide(id) }!!
        assertEquals(RideStatus.COMPLETED, stored.status)
        assertNull(runBlocking { rides.getRecoveryState() })
    }

    @Test
    fun resumeFromNotificationWithoutLocationStaysPausedAndExplains() {
        startRide()
        val service = runService(startedServiceIntent())
        service.command(RideTrackingService.ACTION_PAUSE, 2)
        awaitUntil(message = "paused") { controller.liveState.value.status == TrackingStatus.PAUSED }
        awaitUntil(message = "paused notification") { rideNotification()?.title() == "Ride paused" }

        location.availabilityState.value = LocationAvailability(LocationPermission.DENIED, true)
        service.command(RideTrackingService.ACTION_RESUME, 3)
        awaitUntil(message = "problem shown, text=${rideNotification()?.extras?.getCharSequence(NotificationCompat.EXTRA_TEXT)} state=${controller.liveState.value.status}") {
            rideNotification()?.extras?.getCharSequence(NotificationCompat.EXTRA_TEXT)?.toString() ==
                "Location is unavailable. Check permission and location settings."
        }
        assertEquals(TrackingStatus.PAUSED, controller.liveState.value.status)
    }

    @Test
    fun permissionDenialStartsNoRideAndNoService() {
        location.availabilityState.value = LocationAvailability(LocationPermission.DENIED, true)
        val result = runBlocking { controller.start(TrackingMode.GPS_ONLY) }
        assertTrue(result is StartResult.LocationUnavailable)
        assertNull(startedServiceIntent())
        assertTrue(runBlocking { rides.observeRides(RideStatus.entries.toSet()).first() }.isEmpty())
        assertEquals(TrackingStatus.IDLE, controller.liveState.value.status)
    }

    @Test
    fun approximateLocationOnlyIsRefusedToo() {
        location.availabilityState.value = LocationAvailability(LocationPermission.APPROXIMATE, true)
        assertTrue(runBlocking { controller.start(TrackingMode.GPS_ONLY) } is StartResult.LocationUnavailable)
        assertNull(startedServiceIntent())
    }

    @Test
    fun systemRestartAfterProcessDeathRecoversTheRidePaused() {
        // State left by a previous process: a ride with points and a recovery pointer, engine gone.
        val id = UUID.randomUUID()
        val started = Instant.now().minusSeconds(600)
        val ride = RideSession.start(id, started, TrackingMode.GPS_ONLY)
            .copy(totalDistanceMeters = 1_234.0, movingDurationMillis = 240_000, elapsedDurationMillis = 300_000)
        runBlocking {
            rides.startRide(ride, TrackingRecoveryState(id, RideStatus.ACTIVE, TrackingMode.GPS_ONLY, 300_000, 240_000, Instant.now().minusSeconds(60)))
        }
        assertEquals(TrackingStatus.IDLE, controller.liveState.value.status)

        // START_STICKY restart delivers a null intent.
        val service = runService(null)
        assertNotNull(shadowOf(service.get()).lastForegroundNotification)
        awaitUntil(message = "recovered") { controller.liveState.value.status == TrackingStatus.PAUSED }
        val live = controller.liveState.value
        assertEquals(id, live.rideId)
        assertTrue(live.recoveredFromInterruption)
        assertEquals(1_234.0, live.distanceMeters, 1e-6)
        assertTrue("elapsed includes the 60 s gap", live.elapsedDurationMillis >= 360_000)
        assertEquals(240_000, live.movingDurationMillis)
        assertTrue("GPS is not running until the rider resumes", !location.isStarted)
        awaitUntil(message = "recovered notification") { rideNotification()?.title() == "Ride paused after an interruption" }
    }

    @Test
    fun systemRestartWithNothingToRecoverStopsTheService() {
        val service = runService(null)
        awaitUntil(message = "service stopped") { shadowOf(service.get()).isStoppedBySelf }
        assertEquals(TrackingStatus.IDLE, controller.liveState.value.status)
    }

    @Test
    fun recoverFromTheAppRestartsTheServiceForTheRecoveredRide() {
        val id = UUID.randomUUID()
        runBlocking {
            rides.startRide(
                RideSession.start(id, Instant.now().minusSeconds(100), TrackingMode.GPS_ONLY),
                TrackingRecoveryState(id, RideStatus.PAUSED, TrackingMode.GPS_ONLY, 90_000, 80_000, Instant.now()),
            )
        }
        runBlocking { controller.recover() }
        assertEquals(TrackingStatus.PAUSED, controller.liveState.value.status)
        assertEquals(RideTrackingService.ACTION_SHOW, startedServiceIntent()?.action)
    }
}
