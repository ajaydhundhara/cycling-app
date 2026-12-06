package com.velo.domain.repository

import com.velo.core.model.RideSession
import com.velo.core.model.RideStatus
import com.velo.core.model.RideTrackPoint
import com.velo.core.model.TrackingRecoveryState
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.util.UUID

/**
 * Persistence for rides and their GPS track points (Room is the source of truth).
 *
 * The write methods used by the tracking engine are transactional: a ride row, its new
 * points and the recovery pointer are always written together, so a process death can
 * never leave them inconsistent.
 */
interface RideRepository {

    /** Rides with any of [statuses], newest first. */
    fun observeRides(statuses: Set<RideStatus> = setOf(RideStatus.COMPLETED)): Flow<List<RideSession>>

    /** Rides that started in `[from, to)`, newest first. */
    fun observeRidesStartedBetween(
        from: Instant,
        to: Instant,
        statuses: Set<RideStatus> = setOf(RideStatus.COMPLETED),
    ): Flow<List<RideSession>>

    fun observeRide(id: UUID): Flow<RideSession?>

    suspend fun getRide(id: UUID): RideSession?

    /** Track points in recording order. */
    suspend fun getTrackPoints(rideId: UUID): List<RideTrackPoint>

    fun observeTrackPoints(rideId: UUID): Flow<List<RideTrackPoint>>

    /** Creates a new ride and marks it as the active ride (one transaction). */
    suspend fun startRide(session: RideSession, recovery: TrackingRecoveryState)

    /** Appends [newPoints] and updates the ride aggregates and recovery pointer (one transaction). */
    suspend fun checkpoint(session: RideSession, newPoints: List<RideTrackPoint>, recovery: TrackingRecoveryState)

    /** Writes the final points and aggregates and clears the recovery pointer (one transaction). */
    suspend fun finishRide(session: RideSession, newPoints: List<RideTrackPoint>)

    /** The ride that was being recorded when the process last stopped, if any. */
    suspend fun getRecoveryState(): TrackingRecoveryState?

    /** Ends an unrecoverable ride as [RideStatus.INTERRUPTED], keeping its data. */
    suspend fun markInterrupted(rideId: UUID, endedAt: Instant)

    /** Deletes a ride and (by cascade) its points and samples. */
    suspend fun deleteRide(id: UUID)
}
