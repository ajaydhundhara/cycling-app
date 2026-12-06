package com.velo.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.velo.core.model.MeasurementSource
import com.velo.core.model.RideStatus
import com.velo.core.model.TrackingMode
import java.time.Instant
import java.util.UUID

@Entity(
    tableName = "ride_session",
    indices = [Index("started_at"), Index("status")],
)
data class RideSessionEntity(
    @PrimaryKey val id: UUID,
    @ColumnInfo(name = "started_at") val startedAt: Instant,
    @ColumnInfo(name = "ended_at") val endedAt: Instant?,
    val status: RideStatus,
    @ColumnInfo(name = "tracking_mode") val trackingMode: TrackingMode,
    @ColumnInfo(name = "total_distance_meters") val totalDistanceMeters: Double,
    @ColumnInfo(name = "moving_duration_millis") val movingDurationMillis: Long,
    @ColumnInfo(name = "elapsed_duration_millis") val elapsedDurationMillis: Long,
    @ColumnInfo(name = "average_speed_mps") val averageSpeedMps: Double,
    @ColumnInfo(name = "max_speed_mps") val maxSpeedMps: Double,
    @ColumnInfo(name = "elevation_gain_meters") val elevationGainMeters: Double,
    @ColumnInfo(name = "gps_point_count") val gpsPointCount: Int,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
)

@Entity(
    tableName = "ride_track_point",
    foreignKeys = [
        ForeignKey(
            entity = RideSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["ride_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("ride_id", "recorded_at")],
)
data class RideTrackPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "ride_id") val rideId: UUID,
    val latitude: Double,
    val longitude: Double,
    @ColumnInfo(name = "altitude_meters") val altitudeMeters: Double?,
    @ColumnInfo(name = "accuracy_meters") val accuracyMeters: Float?,
    @ColumnInfo(name = "speed_mps") val speedMps: Double?,
    @ColumnInfo(name = "recorded_at") val recordedAt: Instant,
    val source: MeasurementSource,
    /** Track segment (0-based); a new segment starts after a pause or GPS gap. */
    val segment: Int,
)

/** Single-row pointer to the ride being recorded (id is always 1). Deleted with its ride. */
@Entity(
    tableName = "tracking_state",
    foreignKeys = [
        ForeignKey(
            entity = RideSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["ride_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("ride_id")],
)
data class TrackingStateEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    @ColumnInfo(name = "ride_id") val rideId: UUID,
    val status: RideStatus,
    @ColumnInfo(name = "tracking_mode") val trackingMode: TrackingMode,
    @ColumnInfo(name = "elapsed_duration_millis") val elapsedDurationMillis: Long,
    @ColumnInfo(name = "moving_duration_millis") val movingDurationMillis: Long,
    @ColumnInfo(name = "last_checkpoint_at") val lastCheckpointAt: Instant,
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}
