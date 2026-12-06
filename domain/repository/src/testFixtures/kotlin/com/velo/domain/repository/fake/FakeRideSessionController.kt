package com.velo.domain.repository.fake

import com.velo.core.model.FinishResult
import com.velo.core.model.LiveRideState
import com.velo.core.model.RecoveryResult
import com.velo.core.model.StartResult
import com.velo.core.model.TrackingMode
import com.velo.core.model.TrackingStatus
import com.velo.core.model.TransitionResult
import com.velo.domain.repository.tracking.RideSessionController
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant
import java.util.UUID

/** Scriptable controller: tests set [nextStartResult] / [nextFinishResult] or push [state] directly. */
class FakeRideSessionController : RideSessionController {
    val state = MutableStateFlow(LiveRideState.Idle)
    override val liveState = state

    var nextStartResult: StartResult? = null
    var nextFinishResult: FinishResult? = null
    var nextRecoveryResult: RecoveryResult = RecoveryResult.NothingToRecover
    val calls = mutableListOf<String>()

    override suspend fun start(mode: TrackingMode): StartResult {
        calls += "start:$mode"
        if (state.value.status != TrackingStatus.IDLE) return StartResult.InvalidState(state.value.status)
        nextStartResult?.let { nextStartResult = null; return it }
        val id = UUID.randomUUID()
        state.value = LiveRideState(status = TrackingStatus.ACTIVE, rideId = id, trackingMode = mode, startedAt = Instant.EPOCH)
        return StartResult.Started(id)
    }

    override suspend fun pause(): TransitionResult {
        calls += "pause"
        if (state.value.status != TrackingStatus.ACTIVE) return TransitionResult.InvalidState(state.value.status)
        state.value = state.value.copy(status = TrackingStatus.PAUSED)
        return TransitionResult.Success
    }

    override suspend fun resume(): TransitionResult {
        calls += "resume"
        if (state.value.status != TrackingStatus.PAUSED) return TransitionResult.InvalidState(state.value.status)
        state.value = state.value.copy(status = TrackingStatus.ACTIVE)
        return TransitionResult.Success
    }

    override suspend fun finish(): FinishResult {
        calls += "finish"
        val current = state.value
        if (current.status == TrackingStatus.IDLE) return FinishResult.InvalidState(current.status)
        nextFinishResult?.let { nextFinishResult = null; return it }
        state.value = LiveRideState.Idle
        return FinishResult.Finished(current.rideId!!)
    }

    override suspend fun recover(): RecoveryResult {
        calls += "recover"
        return nextRecoveryResult
    }
}
