package com.velo.feature.ridedetails

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.velo.core.model.UnitSystem
import com.velo.domain.usecase.DeleteRideResult
import com.velo.domain.usecase.DeleteRideUseCase
import com.velo.domain.usecase.ObserveRideDetailsUseCase
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import com.velo.domain.usecase.RideDetails
import com.velo.domain.usecase.RideDetailsResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

enum class RideDetailsMessage { STILL_RECORDING, DELETE_FAILED }

sealed interface RideDetailsUiState {
    data object Loading : RideDetailsUiState

    /** The ride does not exist: deleted, or a stale link. */
    data object NotFound : RideDetailsUiState

    data class Ready(
        val details: RideDetails,
        val unitSystem: UnitSystem,
        val deleting: Boolean = false,
        val message: RideDetailsMessage? = null,
    ) : RideDetailsUiState
}

@HiltViewModel
class RideDetailsViewModel @Inject constructor(
    savedState: SavedStateHandle,
    observeDetails: ObserveRideDetailsUseCase,
    observePreferences: ObserveUserPreferencesUseCase,
    private val deleteRide: DeleteRideUseCase,
) : ViewModel() {

    /** Null when the navigation argument is not a ride id. */
    val rideId: UUID? = savedState.get<String>(ARG_RIDE_ID)?.let { runCatching { UUID.fromString(it) }.getOrNull() }

    private data class Action(val deleting: Boolean = false, val message: RideDetailsMessage? = null)

    private val action = MutableStateFlow(Action())

    private val _deleted = MutableStateFlow(false)

    /** True once the ride has been deleted; the screen then closes. */
    val deleted: StateFlow<Boolean> = _deleted

    val uiState: StateFlow<RideDetailsUiState> = combine(
        rideId?.let { observeDetails(it) } ?: flowOf(RideDetailsResult.NotFound),
        observePreferences().map { it.unitSystem },
        action,
    ) { result, units, act ->
        when (result) {
            RideDetailsResult.NotFound -> RideDetailsUiState.NotFound
            is RideDetailsResult.Found -> RideDetailsUiState.Ready(result.details, units, act.deleting, act.message)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RideDetailsUiState.Loading)

    fun delete() {
        val id = rideId ?: return
        if (action.value.deleting) return
        action.value = Action(deleting = true)
        viewModelScope.launch {
            val message = try {
                when (deleteRide(id)) {
                    DeleteRideResult.DELETED, DeleteRideResult.NOT_FOUND -> {
                        _deleted.value = true
                        null
                    }
                    DeleteRideResult.STILL_RECORDING -> RideDetailsMessage.STILL_RECORDING
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RideDetailsMessage.DELETE_FAILED
            }
            action.value = Action(deleting = false, message = message)
        }
    }

    fun onMessageShown() = action.update { it.copy(message = null) }

    companion object {
        /** Name of the navigation argument (the property of `RideDetailsDestination`). */
        const val ARG_RIDE_ID = "rideId"
    }
}
