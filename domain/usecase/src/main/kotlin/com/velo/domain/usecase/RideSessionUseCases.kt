package com.velo.domain.usecase

import com.velo.core.model.LiveRideState
import com.velo.core.model.RideSession
import com.velo.core.model.TrackingMode
import com.velo.domain.repository.RideRepository
import com.velo.domain.repository.tracking.RideSessionController
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID
import javax.inject.Inject

class ObserveLiveRideUseCase @Inject constructor(private val controller: RideSessionController) {
    operator fun invoke(): StateFlow<LiveRideState> = controller.liveState
}

class StartRideUseCase @Inject constructor(private val controller: RideSessionController) {
    suspend operator fun invoke(mode: TrackingMode) = controller.start(mode)
}

class PauseRideUseCase @Inject constructor(private val controller: RideSessionController) {
    suspend operator fun invoke() = controller.pause()
}

class ResumeRideUseCase @Inject constructor(private val controller: RideSessionController) {
    suspend operator fun invoke() = controller.resume()
}

class FinishRideUseCase @Inject constructor(private val controller: RideSessionController) {
    suspend operator fun invoke() = controller.finish()
}

/** Run once when the app opens: restores a ride whose process died while recording. */
class RecoverActiveRideUseCase @Inject constructor(private val controller: RideSessionController) {
    suspend operator fun invoke() = controller.recover()
}

/** A stored ride, e.g. for the summary shown after finishing. */
class ObserveRideUseCase @Inject constructor(private val repository: RideRepository) {
    operator fun invoke(id: UUID): Flow<RideSession?> = repository.observeRide(id)
}
