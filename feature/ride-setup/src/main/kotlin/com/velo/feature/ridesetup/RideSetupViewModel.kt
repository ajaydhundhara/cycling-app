package com.velo.feature.ridesetup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.velo.core.model.LocationAvailability
import com.velo.core.model.LocationPermission
import com.velo.core.model.StartResult
import com.velo.core.model.TrackingMode
import com.velo.core.model.TrackingStatus
import com.velo.core.permissions.LocationPermissionResult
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

/** Why Start is disabled, in the order the rider should address it. */
enum class StartBlocker {
    /** A ride is already being recorded: open it instead. */
    RIDE_IN_PROGRESS,

    /** Bluetooth sensor modes arrive in Milestone 7. */
    MODE_NOT_AVAILABLE,
    GPS_NOT_READY,
}

enum class StartError { LOCATION_UNAVAILABLE, MODE_NOT_AVAILABLE, FAILED }

data class RideSetupUiState(
    val selectedMode: TrackingMode = TrackingMode.GPS_ONLY,
    val gpsReadiness: GpsReadiness = GpsReadiness.CHECKING,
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

internal fun startBlocker(mode: TrackingMode, readiness: GpsReadiness, rideInProgress: Boolean): StartBlocker? = when {
    rideInProgress -> StartBlocker.RIDE_IN_PROGRESS
    mode != TrackingMode.GPS_ONLY -> StartBlocker.MODE_NOT_AVAILABLE
    readiness != GpsReadiness.READY -> StartBlocker.GPS_NOT_READY
    else -> null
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
    private val refreshLocationAvailability: RefreshLocationAvailabilityUseCase,
    private val updatePreferences: UpdateDisplayPreferencesUseCase,
    private val startRideUseCase: StartRideUseCase,
) : ViewModel() {

    private val permissionBlocked = MutableStateFlow(false)
    private val progress = MutableStateFlow(StartProgress())

    val uiState: StateFlow<RideSetupUiState> = combine(
        observeUserPreferences(),
        observeLocationAvailability(),
        observeBicycleSettings(),
        combine(permissionBlocked, observeLiveRide()) { blocked, live -> blocked to (live.status != TrackingStatus.IDLE) },
        progress,
    ) { prefs, availability, bicycle, (blocked, rideInProgress), progress ->
        val readiness = gpsReadiness(availability, blocked)
        RideSetupUiState(
            selectedMode = prefs.preferredTrackingMode,
            gpsReadiness = readiness,
            wheelCircumferenceMm = bicycle.wheelCircumferenceMm,
            // While the just-started ride is being opened, don't flash "ride in progress".
            startBlocker = startBlocker(prefs.preferredTrackingMode, readiness, rideInProgress && !progress.openLiveRide),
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
                    StartResult.UnsupportedMode -> StartError.MODE_NOT_AVAILABLE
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
    fun refreshAvailability() = refreshLocationAvailability()

    fun onPermissionResult(result: LocationPermissionResult) {
        permissionBlocked.value = result == LocationPermissionResult.PERMANENTLY_DENIED
        refreshLocationAvailability()
    }
}
