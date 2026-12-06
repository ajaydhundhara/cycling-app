package com.velo.service.ridetracking

import android.content.Context
import androidx.core.content.ContextCompat
import com.velo.core.model.FinishResult
import com.velo.core.model.LiveRideState
import com.velo.core.model.RecoveryResult
import com.velo.core.model.StartResult
import com.velo.core.model.TrackingMode
import com.velo.core.model.TrackingStatus
import com.velo.core.model.TransitionResult
import com.velo.core.tracking.RideTrackingEngine
import com.velo.domain.repository.tracking.RideSessionController
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runs the engine and keeps [RideTrackingService] in the foreground whenever a ride is in progress.
 * The service stops itself when the engine returns to IDLE (finish), so nothing here stops it.
 */
@Singleton
class ServiceRideSessionController @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val engine: RideTrackingEngine,
) : RideSessionController {

    override val liveState: StateFlow<LiveRideState> = engine.state

    override suspend fun start(mode: TrackingMode): StartResult {
        val result = engine.start(mode)
        if (result is StartResult.Started && !ensureService()) engine.pause()
        return result
    }

    override suspend fun pause(): TransitionResult = engine.pause().also { ensureServiceIfRiding() }

    override suspend fun resume(): TransitionResult {
        val result = engine.resume()
        if (result == TransitionResult.Success && !ensureService()) engine.pause()
        return result
    }

    override suspend fun finish(): FinishResult = engine.finish()

    override suspend fun recover(): RecoveryResult = engine.recover().also { ensureServiceIfRiding() }

    private fun ensureServiceIfRiding() {
        if (engine.state.value.status != TrackingStatus.IDLE) ensureService()
    }

    /** False if Android refused the foreground-service start (app not visible). */
    private fun ensureService(): Boolean = try {
        ContextCompat.startForegroundService(context, RideTrackingService.intent(context, RideTrackingService.ACTION_SHOW))
        true
    } catch (e: IllegalStateException) {
        false
    }
}
