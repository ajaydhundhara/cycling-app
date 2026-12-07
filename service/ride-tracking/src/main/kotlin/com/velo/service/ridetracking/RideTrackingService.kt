package com.velo.service.ridetracking

import android.Manifest
import android.app.Service
import android.content.Context
import android.content.pm.PackageManager
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.velo.core.model.FinishResult
import com.velo.core.model.TrackingMode
import com.velo.core.model.TrackingStatus
import com.velo.core.model.TransitionResult
import com.velo.core.model.UnitSystem
import com.velo.core.tracking.RideTrackingEngine
import com.velo.domain.repository.UserPreferencesRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

/**
 * Foreground service (type location and/or connectedDevice, by tracking mode) that keeps the ride recording while the screen is off or another
 * app is in front. The [RideTrackingEngine] (an app-scoped singleton) does the tracking; this
 * service keeps the process in the foreground, shows the persistent notification and handles its
 * actions. It stops itself as soon as no ride is in progress.
 *
 * `START_STICKY`: if the system kills the process mid-ride it restarts the service with a null
 * intent, which recovers the ride from the database (paused) and restores the notification.
 */
@AndroidEntryPoint
class RideTrackingService : Service() {

    @Inject lateinit var engine: RideTrackingEngine
    @Inject lateinit var notifications: RideNotifications
    @Inject lateinit var preferences: UserPreferencesRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val problem = MutableStateFlow<RideProblem?>(null)
    private val commands = Mutex()
    private var observeJob: Job? = null
    private var isForeground = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        notifications.ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Enter the foreground first: required within seconds of startForegroundService and on restart.
        if (!enterForeground()) {
            onForegroundRefused()
            return START_NOT_STICKY
        }
        when (intent?.action) {
            null -> scope.launch {
                // Restarted by the system after the process died: restore the ride (paused).
                engine.recover()
                observe()
            }
            ACTION_PAUSE -> command { engine.pause().problem() }
            ACTION_RESUME -> command { engine.resume().problem() }
            ACTION_FINISH -> command { engine.finish().let { if (it is FinishResult.PersistenceFailed) RideProblem.SAVE_FAILED else null } }
            else -> observe() // ACTION_SHOW
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    /**
     * Notification taps can arrive faster than the engine completes them (each may write to the
     * database). Commands run strictly in order so an older result never overwrites a newer one.
     */
    private fun command(block: suspend () -> RideProblem?) {
        scope.launch {
            commands.withLock { problem.value = block() }
            observe()
        }
    }

    private fun TransitionResult.problem() = if (this is TransitionResult.LocationUnavailable) RideProblem.LOCATION_UNAVAILABLE else null

    /** Mirrors the engine into the notification; stops the service once no ride is in progress. */
    private fun observe() {
        if (observeJob?.isActive == true) return
        observeJob = scope.launch {
            combine(
                engine.state,
                preferences.userPreferences.map { it.unitSystem }.distinctUntilChanged(),
                problem,
            ) { state, units, problem ->
                // Only the rendered content matters: the engine emits on every fix and tick, but the
                // notification text changes at most once a second. Reposting identical content costs
                // a system-server IPC and a remote-view inflation each time (docs/BATTERY.md).
                if (state.status == TrackingStatus.IDLE) null else rideNotificationContent(state, units, problem)
            }
                .distinctUntilChanged()
                .collect { content ->
                    if (content == null) stopTracking() else notify(content)
                }
        }
    }

    private fun enterForeground(): Boolean {
        if (isForeground) return true
        val content = rideNotificationContent(engine.state.value, UnitSystem.METRIC, problem = null)
        return try {
            val types = foregroundServiceTypes(
                mode = engine.state.value.trackingMode,
                sdkInt = Build.VERSION.SDK_INT,
                locationGranted = granted(Manifest.permission.ACCESS_FINE_LOCATION) ||
                    granted(Manifest.permission.ACCESS_COARSE_LOCATION),
                bluetoothConnectGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                    granted(Manifest.permission.BLUETOOTH_CONNECT),
            ) ?: return false
            ServiceCompat.startForeground(this, RideNotifications.NOTIFICATION_ID, notifications.build(content), types)
            isForeground = true
            true
        } catch (e: SecurityException) {
            false // location / Bluetooth permission revoked
        } catch (e: IllegalStateException) {
            false // ForegroundServiceStartNotAllowedException: started from the background
        }
    }

    /**
     * Without the foreground the ride cannot keep recording in the background. Pause it so nothing
     * is recorded under false pretences; the ride stays saved and the app offers resume or finish.
     */
    private fun onForegroundRefused() {
        scope.launch {
            if (engine.state.value.status == TrackingStatus.ACTIVE) engine.pause()
            stopSelf()
        }
    }

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun notify(content: RideNotificationContent) {
        val manager = NotificationManagerCompat.from(this)
        if (manager.areNotificationsEnabled()) {
            @Suppress("MissingPermission") // checked by areNotificationsEnabled
            manager.notify(RideNotifications.NOTIFICATION_ID, notifications.build(content))
        }
    }

    private fun stopTracking() {
        observeJob?.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        isForeground = false
        stopSelf()
    }

    companion object {
        const val ACTION_SHOW = "com.velo.action.SHOW_RIDE"
        const val ACTION_PAUSE = "com.velo.action.PAUSE_RIDE"
        const val ACTION_RESUME = "com.velo.action.RESUME_RIDE"
        const val ACTION_FINISH = "com.velo.action.FINISH_RIDE"

        fun intent(context: Context, action: String): Intent =
            Intent(context, RideTrackingService::class.java).setAction(action)

        /**
         * Foreground service types for [mode] (Android 14+ checks each type's runtime permission).
         * [mode] is null after a sticky restart, before recovery: the types are then derived from
         * the permissions held. Returns null when no type can be used (the start is refused).
         */
        fun foregroundServiceTypes(
            mode: TrackingMode?,
            sdkInt: Int,
            locationGranted: Boolean,
            bluetoothConnectGranted: Boolean,
        ): Int? {
            if (sdkInt < Build.VERSION_CODES.Q) return 0
            val location = ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            val device = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            val types = when (mode) {
                TrackingMode.GPS_ONLY -> if (locationGranted) location else 0
                TrackingMode.SENSORS_ONLY -> if (bluetoothConnectGranted) device else 0
                // Hybrid can run on GPS alone: the sensor type is added only when it is allowed.
                TrackingMode.HYBRID -> if (locationGranted) location or (if (bluetoothConnectGranted) device else 0) else 0
                null -> (if (locationGranted) location else 0) or (if (bluetoothConnectGranted) device else 0)
            }
            return types.takeIf { it != 0 }
        }
    }
}
