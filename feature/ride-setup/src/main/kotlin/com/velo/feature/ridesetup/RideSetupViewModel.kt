package com.velo.feature.ridesetup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.velo.core.model.TrackingMode
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import com.velo.domain.usecase.UpdateDisplayPreferencesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Milestone 1 skeleton: only the tracking-mode choice is real (persisted as a
 * preference). GPS/Bluetooth availability and ride start are wired in Milestones 3, 4 and 7.
 */
data class RideSetupUiState(
    val selectedMode: TrackingMode = TrackingMode.GPS_ONLY,
    val canStartRide: Boolean = false,
)

@HiltViewModel
class RideSetupViewModel @Inject constructor(
    observeUserPreferences: ObserveUserPreferencesUseCase,
    private val updatePreferences: UpdateDisplayPreferencesUseCase,
) : ViewModel() {

    val uiState: StateFlow<RideSetupUiState> = observeUserPreferences()
        .map { RideSetupUiState(selectedMode = it.preferredTrackingMode, canStartRide = false) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RideSetupUiState())

    fun selectMode(mode: TrackingMode) {
        viewModelScope.launch { updatePreferences.setPreferredTrackingMode(mode) }
    }
}
