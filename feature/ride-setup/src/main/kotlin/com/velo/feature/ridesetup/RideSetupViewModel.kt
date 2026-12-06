package com.velo.feature.ridesetup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.velo.core.model.BluetoothAdapterState
import com.velo.core.model.BluetoothAvailability
import com.velo.core.model.LocationAvailability
import com.velo.core.model.LocationPermission
import com.velo.core.model.StartResult
import com.velo.core.model.TrackingMode
import com.velo.core.model.TrackingStatus
import com.velo.core.permissions.BluetoothPermissionResult
import com.velo.core.permissions.LocationPermissionResult
import com.velo.domain.usecase.ObserveBluetoothAvailabilityUseCase
import com.velo.domain.usecase.ObserveSavedSensorsUseCase
import com.velo.domain.usecase.RefreshBluetoothAvailabilityUseCase
import com.velo.domain.usecase.SavedSensor
import com.velo.domain.usecase.ObserveBicycleSettingsUseCase
import com.velo.domain.usecase.ObserveLiveRideUseCase
import com.velo.domain.usecase.StartRideUseCase
import com.velo.domain.usecase.ObserveLocationAvailabilityUseCase
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import com.velo.domain.usecase.RefreshLocationAvailabilityUseCase
import com.velo.domain.usecase.UpdateDisplayPreferencesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What stands between the rider and GPS tracking, in the order it must be fixed. */
enum class GpsReadiness {
    /** Availability has not been read yet. */
    CHECKING,
    PERMISSION_REQUIRED,

    /** Denied with "don't ask again": only the app's system settings can grant it. */
    PERMISSION_BLOCKED,

    /** Approximate location only: too coarse for distance and speed. */
    PRECISE_LOCATION_REQUIRED,
    LOCATION_OFF,
    READY,
}

/** Sensor side of the selected mode, in the order it must be fixed. */
enum class SensorReadiness {
    /** GPS only: sensors are not used. */
    NOT_NEEDED,
    BLUETOOTH_UNSUPPORTED,

    /** No saved speed/cadence sensor. */
    NO_SENSOR,

    /** Sensors only needs a sensor that reports wheel revolutions; only cadence sensors are saved. */
    NO_SPEED_SENSOR,
    PERMISSION_REQUIRED,

    /** Denied with "don't ask again": only the app's system settings can grant it. */
    PERMISSION_BLOCKED,
    BLUETOOTH_OFF,
    READY,
}

/** Why Start is disabled, in the order the rider should address it. */
enum class StartBlocker {
    /** A ride is already being recorded: open it instead. */
    RIDE_IN_PROGRESS,
    GPS_NOT_READY,

    /** The mode needs a saved sensor (sensor-only: a speed sensor). */
    NO_SENSOR,

    /** Sensor-only mode needs Bluetooth on and allowed. Hybrid can start without it (GPS fallback). */
    BLUETOOTH_NOT_READY,
}

enum class StartError { LOCATION_UNAVAILABLE, NO_SENSOR, BLUETOOTH_UNAVAILABLE, FAILED }

data class RideSetupUiState(
    val selectedMode: TrackingMode = TrackingMode.GPS_ONLY,
    val gpsReadiness: GpsReadiness = GpsReadiness.CHECKING,
    val sensorReadiness: SensorReadiness = SensorReadiness.NOT_NEEDED,
    /** Saved speed/cadence sensors that the sensor modes will connect to. */
    val sensorNames: List<String> = emptyList(),
    /** Null until the bicycle settings have loaded. */
    val wheelCircumferenceMm: Int? = null,
    val startBlocker: StartBlocker? = StartBlocker.GPS_NOT_READY,
    val isStarting: Boolean = false,
    val startError: StartError? = null,
    /** One-shot: the ride started, open the live dashboard, then call [RideSetupViewModel.onLiveRideOpened]. */
    val openLiveRide: Boolean = false,
) {
    val canStartRide: Boolean get() = startBlocker == null && !isStarting
}

internal fun startBlocker(
    mode: TrackingMode,
    readiness: GpsReadiness,
    rideInProgress: Boolean,
    sensors: SensorReadiness = SensorReadiness.NOT_NEEDED,
): StartBlocker? = when {
    rideInProgress -> StartBlocker.RIDE_IN_PROGRESS
    mode.usesGps && readiness != GpsReadiness.READY -> StartBlocker.GPS_NOT_READY
    mode.usesSensors && sensors in setOf(SensorReadiness.NO_SENSOR, SensorReadiness.NO_SPEED_SENSOR) -> StartBlocker.NO_SENSOR
    mode == TrackingMode.SENSORS_ONLY && sensors != SensorReadiness.READY -> StartBlocker.BLUETOOTH_NOT_READY
    else -> null
}

internal fun sensorReadiness(
    mode: TrackingMode,
    bluetooth: BluetoothAvailability,
    sensors: List<SavedSensor>,
    permissionBlocked: Boolean,
): SensorReadiness {
    if (!mode.usesSensors) return SensorReadiness.NOT_NEEDED
    val paired = sensors.map { it.device }.filter { it.isPaired && it.sensorType.isCyclingSpeedCadence }
    return when {
        bluetooth.adapter == BluetoothAdapterState.UNSUPPORTED -> SensorReadiness.BLUETOOTH_UNSUPPORTED
        paired.isEmpty() -> SensorReadiness.NO_SENSOR
        mode == TrackingMode.SENSORS_ONLY && paired.none { it.sensorType.reportsWheelRevolutions } -> SensorReadiness.NO_SPEED_SENSOR
        !bluetooth.canConnect && permissionBlocked -> SensorReadiness.PERMISSION_BLOCKED
        !bluetooth.canConnect -> SensorReadiness.PERMISSION_REQUIRED
        bluetooth.adapter == BluetoothAdapterState.OFF -> SensorReadiness.BLUETOOTH_OFF
        else -> SensorReadiness.READY
    }
}

private data class StartProgress(val starting: Boolean = false, val error: StartError? = null, val openLiveRide: Boolean = false)

internal fun gpsReadiness(availability: LocationAvailability, permissionBlocked: Boolean): GpsReadiness = when {
    availability.permission == LocationPermission.DENIED && permissionBlocked -> GpsReadiness.PERMISSION_BLOCKED
    availability.permission == LocationPermission.DENIED -> GpsReadiness.PERMISSION_REQUIRED
    availability.permission == LocationPermission.APPROXIMATE -> GpsReadiness.PRECISE_LOCATION_REQUIRED
    !availability.locationServicesEnabled -> GpsReadiness.LOCATION_OFF
    else -> GpsReadiness.READY
}

@HiltViewModel
class RideSetupViewModel @Inject constructor(
    observeUserPreferences: ObserveUserPreferencesUseCase,
    observeLocationAvailability: ObserveLocationAvailabilityUseCase,
    observeBicycleSettings: ObserveBicycleSettingsUseCase,
    observeLiveRide: ObserveLiveRideUseCase,
    observeBluetooth: ObserveBluetoothAvailabilityUseCase,
    observeSavedSensors: ObserveSavedSensorsUseCase,
    private val refreshBluetooth: RefreshBluetoothAvailabilityUseCase,
    private val refreshLocationAvailability: RefreshLocationAvailabilityUseCase,
    private val updatePreferences: UpdateDisplayPreferencesUseCase,
    private val startRideUseCase: StartRideUseCase,
) : ViewModel() {

    private val permissionBlocked = MutableStateFlow(false)
    private val bluetoothPermissionBlocked = MutableStateFlow(false)
    private val progress = MutableStateFlow(StartProgress())

    private val sensorInputs = combine(observeBluetooth(), observeSavedSensors(), bluetoothPermissionBlocked) { bt, sensors, blocked ->
        Triple(bt, sensors, blocked)
    }

    val uiState: StateFlow<RideSetupUiState> = combine(
        combine(observeUserPreferences(), sensorInputs) { prefs, sensors -> prefs to sensors },
        observeLocationAvailability(),
        observeBicycleSettings(),
        combine(permissionBlocked, observeLiveRide()) { blocked, live -> blocked to (live.status != TrackingStatus.IDLE) },
        progress,
    ) { (prefs, sensorInput), availability, bicycle, (blocked, rideInProgress), progress ->
        val readiness = gpsReadiness(availability, blocked)
        val (bluetooth, sensors, btBlocked) = sensorInput
        val mode = prefs.preferredTrackingMode
        val sensorState = sensorReadiness(mode, bluetooth, sensors, btBlocked)
        RideSetupUiState(
            selectedMode = mode,
            gpsReadiness = readiness,
            sensorReadiness = sensorState,
            sensorNames = sensors.map { it.device.displayName },
            wheelCircumferenceMm = bicycle.wheelCircumferenceMm,
            // While the just-started ride is being opened, don't flash "ride in progress".
            startBlocker = startBlocker(mode, readiness, rideInProgress && !progress.openLiveRide, sensorState),
            isStarting = progress.starting,
            startError = progress.error,
            openLiveRide = progress.openLiveRide,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RideSetupUiState())

    /** Starts recording; call after the notification permission question has been answered. */
    fun startRide() {
        val state = uiState.value
        if (!state.canStartRide || progress.value.starting) return
        progress.value = StartProgress(starting = true)
        viewModelScope.launch {
            val error = try {
                when (startRideUseCase(state.selectedMode)) {
                    is StartResult.Started -> null
                    is StartResult.LocationUnavailable -> StartError.LOCATION_UNAVAILABLE.also { refreshLocationAvailability() }
                    StartResult.NoSensor -> StartError.NO_SENSOR
                    is StartResult.BluetoothUnavailable -> StartError.BLUETOOTH_UNAVAILABLE.also { refreshBluetooth() }
                    is StartResult.InvalidState -> null // a ride is already running: open it
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                StartError.FAILED // e.g. the new ride could not be written; nothing was recorded
            }
            progress.value = StartProgress(error = error, openLiveRide = error == null)
        }
    }

    fun onLiveRideOpened() {
        progress.value = StartProgress()
    }

    fun selectMode(mode: TrackingMode) {
        viewModelScope.launch { updatePreferences.setPreferredTrackingMode(mode) }
    }

    /** Called when the screen resumes: the user may have changed permissions or the location switch. */
    fun refreshAvailability() {
        refreshLocationAvailability()
        refreshBluetooth()
    }

    fun onBluetoothPermissionResult(result: BluetoothPermissionResult) {
        bluetoothPermissionBlocked.value = result == BluetoothPermissionResult.PERMANENTLY_DENIED
        refreshBluetooth()
    }

    fun onPermissionResult(result: LocationPermissionResult) {
        permissionBlocked.value = result == LocationPermissionResult.PERMANENTLY_DENIED
        refreshLocationAvailability()
    }
}
