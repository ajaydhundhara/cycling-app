package com.velo.core.database.repository

import com.velo.core.database.dao.RideDao
import com.velo.core.database.entity.toEntity
import com.velo.core.database.entity.toModel
import com.velo.core.model.RideSession
import com.velo.core.model.RideStatus
import com.velo.core.model.RideTrackPoint
import com.velo.core.model.TrackingRecoveryState
import com.velo.domain.repository.RideRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

internal class RoomRideRepository @Inject constructor(
    private val dao: RideDao,
) : RideRepository {

    override fun observeRides(statuses: Set<RideStatus>): Flow<List<RideSession>> =
        dao.observeByStatus(statuses).map { list -> list.map { it.toModel() } }

    override fun observeRidesStartedBetween(from: Instant, to: Instant, statuses: Set<RideStatus>) =
        dao.observeStartedBetween(from, to, statuses).map { list -> list.map { it.toModel() } }

    override fun observeRide(id: UUID) = dao.observeById(id).map { it?.toModel() }

    override suspend fun getRide(id: UUID) = dao.getById(id)?.toModel()

    override suspend fun getTrackPoints(rideId: UUID) = dao.getPoints(rideId).map { it.toModel() }

    override fun observeTrackPoints(rideId: UUID) = dao.observePoints(rideId).map { list -> list.map { it.toModel() } }

    override suspend fun startRide(session: RideSession, recovery: TrackingRecoveryState) {
        require(recovery.rideId == session.id) { "Recovery state must point at the started ride" }
        dao.startRide(session.toEntity(), recovery.toEntity())
    }

    override suspend fun checkpoint(session: RideSession, newPoints: List<RideTrackPoint>, recovery: TrackingRecoveryState) {
        require(newPoints.all { it.rideId == session.id }) { "Points belong to another ride" }
        dao.checkpoint(session.toEntity(), newPoints.map { it.toEntity() }, recovery.toEntity())
    }

    override suspend fun finishRide(session: RideSession, newPoints: List<RideTrackPoint>) {
        require(newPoints.all { it.rideId == session.id }) { "Points belong to another ride" }
        dao.finishRide(session.toEntity(), newPoints.map { it.toEntity() })
    }

    override suspend fun getRecoveryState() = dao.getTrackingState()?.toModel()

    override suspend fun markInterrupted(rideId: UUID, endedAt: Instant) = dao.markInterrupted(rideId, endedAt)

    override suspend fun deleteRide(id: UUID) = dao.deleteById(id)
}
