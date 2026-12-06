package com.velo.domain.repository.tracking

import com.velo.core.model.FinishResult
import com.velo.core.model.LiveRideState
import com.velo.core.model.RecoveryResult
import com.velo.core.model.StartResult
import com.velo.core.model.TrackingMode
import com.velo.core.model.TransitionResult
import kotlinx.coroutines.flow.StateFlow

/**
 * Controls the ride being recorded. The Android implementation runs the tracking engine inside a
 * location foreground service, so recording continues with the screen off or in another app.
 */
interface RideSessionController {
    /** Live state of the current ride; [LiveRideState.Idle] when nothing is recorded. */
    val liveState: StateFlow<LiveRideState>

    /** Starts recording. Must be called while the app is visible (foreground-service start rules). */
    suspend fun start(mode: TrackingMode): StartResult
    suspend fun pause(): TransitionResult
    suspend fun resume(): TransitionResult
    suspend fun finish(): FinishResult

    /** Restores a ride interrupted by process death (as PAUSED) and brings back its notification. */
    suspend fun recover(): RecoveryResult
}
