package com.velo.service.ridetracking

import com.velo.core.common.MetricFormatter
import com.velo.core.model.GpsSignal
import com.velo.core.model.LiveRideState
import com.velo.core.model.SensorSignal
import com.velo.core.model.TrackingStatus
import com.velo.core.model.UnitSystem
import java.util.Locale

/** A problem to show in the notification until the next successful command. */
enum class RideProblem { LOCATION_UNAVAILABLE, SAVE_FAILED }

enum class RideNotificationTitle { RECORDING, PAUSED, RECOVERED, RESTORING }
enum class RideNotificationAction { PAUSE, RESUME, FINISH }

/** What the notification shows. Pure so the wording rules are unit tested without Android. */
data class RideNotificationContent(
    val title: RideNotificationTitle,
    /** Distance and elapsed time, e.g. "12.34 km · 42:10"; null while restoring. */
    val metrics: String?,
    val gpsWarning: GpsSignal?,
    val problem: RideProblem?,
    val actions: List<RideNotificationAction>,
    /** Sensor connection problem while recording a sensor or hybrid ride. */
    val sensorWarning: SensorSignal? = null,
)

fun rideNotificationContent(
    state: LiveRideState,
    unitSystem: UnitSystem,
    problem: RideProblem?,
    locale: Locale = Locale.getDefault(),
): RideNotificationContent {
    if (state.status == TrackingStatus.IDLE) {
        return RideNotificationContent(RideNotificationTitle.RESTORING, null, null, null, emptyList())
    }
    val distance = MetricFormatter.distance(state.distanceMeters, unitSystem, locale)
    val metrics = "${distance.value} ${distance.unit} · ${MetricFormatter.duration(state.elapsedDurationMillis)}"
    val active = state.status == TrackingStatus.ACTIVE
    return RideNotificationContent(
        title = when {
            active -> RideNotificationTitle.RECORDING
            state.recoveredFromInterruption -> RideNotificationTitle.RECOVERED
            else -> RideNotificationTitle.PAUSED
        },
        metrics = metrics,
        gpsWarning = state.gpsSignal.takeIf { active && it in setOf(GpsSignal.ACQUIRING, GpsSignal.WEAK, GpsSignal.LOST) },
        problem = problem,
        actions = listOf(if (active) RideNotificationAction.PAUSE else RideNotificationAction.RESUME, RideNotificationAction.FINISH),
        sensorWarning = state.sensorSignal.takeIf { active && it in SENSOR_WARNINGS },
    )
}

private val SENSOR_WARNINGS = setOf(
    SensorSignal.BLUETOOTH_UNAVAILABLE,
    SensorSignal.CONNECTING,
    SensorSignal.RECONNECTING,
    SensorSignal.NO_DATA,
)
