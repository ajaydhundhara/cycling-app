package com.velo.feature.ridesetup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.velo.core.model.LocationAvailability
import com.velo.core.model.LocationPermission
import com.velo.core.model.TrackingMode
import com.velo.core.permissions.LocationPermissionResult
import com.velo.domain.usecase.ObserveBicycleSettingsUseCase
import com.velo.domain.usecase.ObserveLocationAvailabilityUseCase
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import com.velo.domain.usecase.RefreshLocationAvailabilityUseCase
import com.velo.domain.usecase.UpdateDisplayPreferencesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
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

data class RideSetupUiState(
    val selectedMode: TrackingMode = TrackingMode.GPS_ONLY,
    val gpsReadiness: GpsReadiness = GpsReadiness.CHECKING,
    /** Null until the bicycle settings have loaded. */
    val wheelCircumferenceMm: Int? = null,
    /** Ride recording UI (live ride screen + foreground service) arrives in Milestone 4. */
    val canStartRide: Boolean = false,
)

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
    private val refreshLocationAvailability: RefreshLocationAvailabilityUseCase,
    private val updatePreferences: UpdateDisplayPreferencesUseCase,
) : ViewModel() {

    private val permissionBlocked = MutableStateFlow(false)

    val uiState: StateFlow<RideSetupUiState> = combine(
        observeUserPreferences(),
        observeLocationAvailability(),
        observeBicycleSettings(),
        permissionBlocked,
    ) { prefs, availability, bicycle, blocked ->
        RideSetupUiState(
            selectedMode = prefs.preferredTrackingMode,
            gpsReadiness = gpsReadiness(availability, blocked),
            wheelCircumferenceMm = bicycle.wheelCircumferenceMm,
            canStartRide = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RideSetupUiState())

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
