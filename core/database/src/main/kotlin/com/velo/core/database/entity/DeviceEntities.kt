package com.velo.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.velo.core.model.SensorType
import java.time.Instant
import java.util.UUID

@Entity(
    tableName = "sensor_device",
    indices = [Index("device_address", unique = true)],
)
data class SensorDeviceEntity(
    @PrimaryKey val id: UUID,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "device_address") val deviceAddress: String,
    @ColumnInfo(name = "sensor_type") val sensorType: SensorType,
    @ColumnInfo(name = "service_uuid") val serviceUuid: String,
    @ColumnInfo(name = "is_paired") val isPaired: Boolean,
    @ColumnInfo(name = "last_connected_at") val lastConnectedAt: Instant?,
)

@Entity(
    tableName = "ride_sensor_sample",
    foreignKeys = [
        ForeignKey(
            entity = RideSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["ride_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        // Forgetting a sensor must not delete ride history recorded with it.
        ForeignKey(
            entity = SensorDeviceEntity::class,
            parentColumns = ["id"],
            childColumns = ["sensor_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("ride_id", "recorded_at"), Index("sensor_id")],
)
data class RideSensorSampleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "ride_id") val rideId: UUID,
    @ColumnInfo(name = "sensor_id") val sensorId: UUID?,
    @ColumnInfo(name = "recorded_at") val recordedAt: Instant,
    @ColumnInfo(name = "speed_mps") val speedMps: Double?,
    @ColumnInfo(name = "cadence_rpm") val cadenceRpm: Int?,
    @ColumnInfo(name = "heart_rate_bpm") val heartRateBpm: Int?,
)

/** Single bicycle (id is always 1). */
@Entity(tableName = "bicycle_settings")
data class BicycleSettingsEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    @ColumnInfo(name = "wheel_circumference_mm") val wheelCircumferenceMm: Int,
    @ColumnInfo(name = "bicycle_name") val bicycleName: String,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant,
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}
