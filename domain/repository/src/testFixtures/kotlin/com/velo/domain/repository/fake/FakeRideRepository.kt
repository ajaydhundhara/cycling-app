package com.velo.domain.repository.fake

import com.velo.core.model.RideSession
import com.velo.core.model.RideStatus
import com.velo.core.model.RideTrackPoint
import com.velo.core.model.TrackingRecoveryState
import com.velo.domain.repository.RideRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.util.UUID

/** In-memory [RideRepository] with the same transactional semantics (all-or-nothing writes). */
class FakeRideRepository : RideRepository {
    val rides = MutableStateFlow<Map<UUID, RideSession>>(emptyMap())
    val points = MutableStateFlow<Map<UUID, List<RideTrackPoint>>>(emptyMap())
    var recovery: TrackingRecoveryState? = null

    /** Number of checkpoint writes, to assert batching behaviour. */
    var checkpointCount = 0
        private set

    /** When set, the next write throws this exception (and writes nothing). */
    var failNextWrite: Exception? = null

    private var nextPointId = 1L

    override fun observeRides(statuses: Set<RideStatus>): Flow<List<RideSession>> =
        rides.map { m -> m.values.filter { it.status in statuses }.sortedByDescending { it.startedAt } }

    override fun observeRidesStartedBetween(from: Instant, to: Instant, statuses: Set<RideStatus>) =
        observeRides(statuses).map { l -> l.filter { it.startedAt >= from && it.startedAt < to } }

    override fun observeRide(id: UUID) = rides.map { it[id] }
    override suspend fun getRide(id: UUID) = rides.value[id]
    override suspend fun getTrackPoints(rideId: UUID) = points.value[rideId].orEmpty()
    override fun observeTrackPoints(rideId: UUID) = points.map { it[rideId].orEmpty() }

    override suspend fun startRide(session: RideSession, recovery: TrackingRecoveryState) {
        throwIfFailing()
        rides.update { it + (session.id to session) }
        this.recovery = recovery
    }

    override suspend fun checkpoint(session: RideSession, newPoints: List<RideTrackPoint>, recovery: TrackingRecoveryState) {
        throwIfFailing()
        checkpointCount++
        rides.update { it + (session.id to session) }
        appendPoints(session.id, newPoints)
        this.recovery = recovery
    }

    override suspend fun finishRide(session: RideSession, newPoints: List<RideTrackPoint>) {
        throwIfFailing()
        rides.update { it + (session.id to session) }
        appendPoints(session.id, newPoints)
        recovery = null
    }

    override suspend fun getRecoveryState() = recovery

    override suspend fun markInterrupted(rideId: UUID, endedAt: Instant) {
        rides.update { m -> m[rideId]?.let { m + (rideId to it.copy(status = RideStatus.INTERRUPTED, endedAt = endedAt)) } ?: m }
        if (recovery?.rideId == rideId) recovery = null
    }

    override suspend fun deleteRide(id: UUID) {
        rides.update { it - id }
        points.update { it - id }
    }

    private fun appendPoints(rideId: UUID, newPoints: List<RideTrackPoint>) {
        if (newPoints.isEmpty()) return
        val withIds = newPoints.map { it.copy(id = nextPointId++) }
        points.update { it + (rideId to it[rideId].orEmpty() + withIds) }
    }

    private fun throwIfFailing() {
        failNextWrite?.let { failNextWrite = null; throw it }
    }
}
