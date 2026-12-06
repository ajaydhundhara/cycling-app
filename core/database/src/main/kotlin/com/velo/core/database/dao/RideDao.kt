package com.velo.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.velo.core.database.entity.RideSessionEntity
import com.velo.core.database.entity.RideTrackPointEntity
import com.velo.core.database.entity.TrackingStateEntity
import com.velo.core.model.RideStatus
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.util.UUID

@Dao
abstract class RideDao {

    @Query("SELECT * FROM ride_session WHERE status IN (:statuses) ORDER BY started_at DESC")
    abstract fun observeByStatus(statuses: Set<RideStatus>): Flow<List<RideSessionEntity>>

    @Query(
        "SELECT * FROM ride_session WHERE status IN (:statuses) AND started_at >= :from AND started_at < :to " +
            "ORDER BY started_at DESC",
    )
    abstract fun observeStartedBetween(from: Instant, to: Instant, statuses: Set<RideStatus>): Flow<List<RideSessionEntity>>

    @Query("SELECT * FROM ride_session WHERE id = :id")
    abstract fun observeById(id: UUID): Flow<RideSessionEntity?>

    @Query("SELECT * FROM ride_session WHERE id = :id")
    abstract suspend fun getById(id: UUID): RideSessionEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertRide(ride: RideSessionEntity)

    @Update
    abstract suspend fun updateRide(ride: RideSessionEntity): Int

    @Query("DELETE FROM ride_session WHERE id = :id")
    abstract suspend fun deleteById(id: UUID)

    @Insert
    abstract suspend fun insertPoints(points: List<RideTrackPointEntity>)

    @Query("SELECT * FROM ride_track_point WHERE ride_id = :rideId ORDER BY recorded_at, id")
    abstract suspend fun getPoints(rideId: UUID): List<RideTrackPointEntity>

    @Query("SELECT * FROM ride_track_point WHERE ride_id = :rideId ORDER BY recorded_at, id")
    abstract fun observePoints(rideId: UUID): Flow<List<RideTrackPointEntity>>

    @Query("SELECT COUNT(*) FROM ride_track_point WHERE ride_id = :rideId")
    abstract suspend fun countPoints(rideId: UUID): Int

    @Upsert
    abstract suspend fun upsertTrackingState(state: TrackingStateEntity)

    @Query("SELECT * FROM tracking_state WHERE id = ${TrackingStateEntity.SINGLETON_ID}")
    abstract suspend fun getTrackingState(): TrackingStateEntity?

    @Query("DELETE FROM tracking_state")
    abstract suspend fun clearTrackingState()

    @Query("UPDATE ride_session SET status = :status, ended_at = :endedAt WHERE id = :id")
    abstract suspend fun updateStatus(id: UUID, status: RideStatus, endedAt: Instant?)

    @Transaction
    open suspend fun startRide(ride: RideSessionEntity, state: TrackingStateEntity) {
        insertRide(ride)
        upsertTrackingState(state)
    }

    @Transaction
    open suspend fun checkpoint(ride: RideSessionEntity, points: List<RideTrackPointEntity>, state: TrackingStateEntity) {
        requireUpdated(updateRide(ride), ride.id)
        if (points.isNotEmpty()) insertPoints(points)
        upsertTrackingState(state)
    }

    @Transaction
    open suspend fun finishRide(ride: RideSessionEntity, points: List<RideTrackPointEntity>) {
        requireUpdated(updateRide(ride), ride.id)
        if (points.isNotEmpty()) insertPoints(points)
        clearTrackingState()
    }

    @Transaction
    open suspend fun markInterrupted(id: UUID, endedAt: Instant) {
        updateStatus(id, RideStatus.INTERRUPTED, endedAt)
        val state = getTrackingState()
        if (state?.rideId == id) clearTrackingState()
    }

    /** Throwing rolls back the transaction, so points are never attached to a missing ride. */
    private fun requireUpdated(rows: Int, id: UUID) {
        check(rows == 1) { "Ride $id does not exist" }
    }
}
