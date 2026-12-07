package com.velo.feature.liveride

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.velo.core.model.FinishResult
import com.velo.core.model.LiveRideState
import com.velo.core.model.RideSession
import com.velo.core.model.RideStatus
import com.velo.core.model.TrackingStatus
import com.velo.core.model.TransitionResult
import com.velo.core.model.UnitSystem
import com.velo.domain.usecase.FinishRideUseCase
import com.velo.domain.usecase.ObserveLiveRideUseCase
import com.velo.domain.usecase.ObserveRideUseCase
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import com.velo.domain.usecase.PauseRideUseCase
import com.velo.domain.usecase.ResumeRideUseCase
import com.velo.domain.usecase.UpdateDisplayPreferencesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

/** A problem reported by the last command, shown until the next one. */
enum class LiveRideMessage { LOCATION_UNAVAILABLE, SAVE_FAILED }

sealed interface LiveRideUiState {
    data object Loading : LiveRideUiState

    /** Nothing recording and nothing just finished (e.g. opened from a stale notification). */
    data object NoRide : LiveRideUiState

    data class Riding(
        val ride: LiveRideState,
        val unitSystem: UnitSystem,
        val keepScreenOn: Boolean,
        val commandInProgress: Boolean = false,
        val message: LiveRideMessage? = null,
        /** Pure black / white dashboard for sunlight (Settings, or the toggle on the dashboard). */
        val highContrast: Boolean = false,
    ) : LiveRideUiState

    /** The ride just finished; its saved totals, read back from the database. */
    data class Finished(val ride: RideSession, val unitSystem: UnitSystem) : LiveRideUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LiveRideViewModel @Inject constructor(
    observeLiveRide: ObserveLiveRideUseCase,
    observeUserPreferences: ObserveUserPreferencesUseCase,
    observeRide: ObserveRideUseCase,
    private val pauseRide: PauseRideUseCase,
    private val resumeRide: ResumeRideUseCase,
    private val finishRide: FinishRideUseCase,
    private val updatePreferences: UpdateDisplayPreferencesUseCase,
) : ViewModel() {

    private val commandInProgress = MutableStateFlow(false)
    private val message = MutableStateFlow<LiveRideMessage?>(null)

    /** The ride shown on this screen; kept after it finishes (also from the notification) for the summary. */
    private val shownRideId = MutableStateFlow<UUID?>(null)

    private val live = observeLiveRide()

    private val finishedRide = combine(live, shownRideId) { state, id -> id.takeIf { state.status == TrackingStatus.IDLE } }
        .distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(null) else observeRide(id) }

    init {
        viewModelScope.launch { live.collect { state -> state.rideId?.let { shownRideId.value = it } } }
    }

    val uiState: StateFlow<LiveRideUiState> = combine(
        live,
        observeUserPreferences(),
        finishedRide,
        commandInProgress,
        message,
    ) { state, prefs, finished, busy, message ->
        when {
            state.status != TrackingStatus.IDLE ->
                LiveRideUiState.Riding(state, prefs.unitSystem, prefs.keepScreenAwakeDuringRide, busy, message, prefs.highContrastRide)
            finished != null && finished.status == RideStatus.COMPLETED -> LiveRideUiState.Finished(finished, prefs.unitSystem)
            else -> LiveRideUiState.NoRide
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LiveRideUiState.Loading)

    fun pause() = command { pauseRide().toMessage() }

    fun resume() = command { resumeRide().toMessage() }

    fun finish() = command { if (finishRide() is FinishResult.PersistenceFailed) LiveRideMessage.SAVE_FAILED else null }

    /** Switches the dashboard between the normal and the high-contrast palette (saved as a preference). */
    fun setHighContrast(enabled: Boolean) {
        viewModelScope.launch { updatePreferences.setHighContrastRide(enabled) }
    }

    /** The rider closed the summary. */
    fun dismissSummary() {
        shownRideId.value = null
    }

    private fun command(block: suspend () -> LiveRideMessage?) {
        if (commandInProgress.value) return
        commandInProgress.value = true
        viewModelScope.launch {
            try {
                message.value = block()
            } finally {
                commandInProgress.value = false
            }
        }
    }

    private fun TransitionResult.toMessage() =
        if (this is TransitionResult.LocationUnavailable) LiveRideMessage.LOCATION_UNAVAILABLE else null
}
