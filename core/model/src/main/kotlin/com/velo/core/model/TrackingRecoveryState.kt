package com.velo.core.model

import java.time.Instant
import java.util.UUID

/**
 * Persisted pointer to the ride that is currently being recorded, used to restore it
 * after the process is killed. Aggregates live on the [RideSession] row; this holds the
 * timing information that cannot be derived from it.
 *
 * Monotonic time does not survive a process restart or reboot, so [lastCheckpointAt]
 * (wall clock) is used only to estimate the length of an unrecorded gap.
 */
data class TrackingRecoveryState(
    val rideId: UUID,
    val status: RideStatus,
    val trackingMode: TrackingMode,
    val elapsedDurationMillis: Long,
    val movingDurationMillis: Long,
    val lastCheckpointAt: Instant,
)
