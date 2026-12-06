package com.velo.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.velo.core.model.LiveRideState
import com.velo.core.model.RecoveryResult
import com.velo.core.model.ThemePreference
import com.velo.core.model.UnitSystem
import com.velo.domain.usecase.ObserveLiveRideUseCase
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import com.velo.domain.usecase.RecoverActiveRideUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface MainActivityUiState {
    data object Loading : MainActivityUiState
    data class Ready(val theme: ThemePreference, val unitSystem: UnitSystem = UnitSystem.METRIC) : MainActivityUiState
}

@HiltViewModel
class MainActivityViewModel @Inject constructor(
    observeUserPreferences: ObserveUserPreferencesUseCase,
    observeLiveRide: ObserveLiveRideUseCase,
    recoverActiveRide: RecoverActiveRideUseCase,
) : ViewModel() {
    val uiState: StateFlow<MainActivityUiState> = observeUserPreferences()
        .map { MainActivityUiState.Ready(theme = it.theme, unitSystem = it.unitSystem) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MainActivityUiState.Loading)

    /** The ride being recorded, for the active-ride bar. */
    val activeRide: StateFlow<LiveRideState> = observeLiveRide()

    private val _openLiveRide = MutableStateFlow(false)

    /** One-shot request to show the live dashboard (from the notification or after recovery). */
    val openLiveRide: StateFlow<Boolean> = _openLiveRide.asStateFlow()

    init {
        // Once per activity ViewModel, i.e. once per process start while the app is visible:
        // a ride whose process died is restored (paused) and shown so the rider can resume or finish.
        viewModelScope.launch {
            if (recoverActiveRide() is RecoveryResult.Recovered) _openLiveRide.value = true
        }
    }

    fun requestOpenLiveRide() {
        _openLiveRide.value = true
    }

    fun onLiveRideOpened() {
        _openLiveRide.value = false
    }
}
