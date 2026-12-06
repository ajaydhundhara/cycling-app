package com.velo.domain.analytics

import com.velo.core.model.RideSession
import com.velo.core.model.RideStatus

/** Which saved rides count towards analytics, goals and records. */
object CountedRides {
    /**
     * Finished rides. [RideStatus.INTERRUPTED] rides are included: they hold real, already
     * validated distance and time up to the last checkpoint (DECISIONS D-031). A ride that is
     * still being recorded (ACTIVE / PAUSED) is excluded until it is finished.
     */
    val STATUSES: Set<RideStatus> = setOf(RideStatus.COMPLETED, RideStatus.INTERRUPTED)

    fun isCounted(ride: RideSession): Boolean = ride.status in STATUSES
}

/**
 * Sums of ride aggregates (SI units).
 *
 * Average speed is **weighted**: total distance ÷ total moving time, never the mean of per-ride
 * averages. Distance from a ride without any moving time (only possible for a ride interrupted
 * before its first moving interval was saved) counts towards [distanceMeters] but not towards
 * the average, since there is no time to divide it by.
 */
data class RideTotals(
    val rideCount: Int = 0,
    val distanceMeters: Double = 0.0,
    val movingDurationMillis: Long = 0,
    val elapsedDurationMillis: Long = 0,
    val elevationGainMeters: Double = 0.0,
    val maxSpeedMps: Double = 0.0,
    /** Distance of rides that have moving time; the numerator of [averageSpeedMps]. */
    val timedDistanceMeters: Double = 0.0,
) {
    /** Weighted average speed; null when there is no moving time. */
    val averageSpeedMps: Double?
        get() = if (movingDurationMillis > 0) timedDistanceMeters / (movingDurationMillis / 1_000.0) else null

    /** Mean distance per ride; null without rides. */
    val averageDistancePerRideMeters: Double?
        get() = if (rideCount > 0) distanceMeters / rideCount else null

    val isEmpty: Boolean get() = rideCount == 0

    operator fun plus(other: RideTotals) = RideTotals(
        rideCount = rideCount + other.rideCount,
        distanceMeters = distanceMeters + other.distanceMeters,
        movingDurationMillis = movingDurationMillis + other.movingDurationMillis,
        elapsedDurationMillis = elapsedDurationMillis + other.elapsedDurationMillis,
        elevationGainMeters = elevationGainMeters + other.elevationGainMeters,
        maxSpeedMps = maxOf(maxSpeedMps, other.maxSpeedMps),
        timedDistanceMeters = timedDistanceMeters + other.timedDistanceMeters,
    )

    companion object {
        val EMPTY = RideTotals()

        /** One ride's contribution. Negative or non-finite stored values are treated as 0. */
        fun of(ride: RideSession): RideTotals {
            val distance = ride.totalDistanceMeters.safe()
            val moving = ride.movingDurationMillis.coerceAtLeast(0)
            return RideTotals(
                rideCount = 1,
                distanceMeters = distance,
                movingDurationMillis = moving,
                elapsedDurationMillis = ride.elapsedDurationMillis.coerceAtLeast(0),
                elevationGainMeters = ride.elevationGainMeters.safe(),
                maxSpeedMps = ride.maxSpeedMps.safe(),
                timedDistanceMeters = if (moving > 0) distance else 0.0,
            )
        }

        fun of(rides: Iterable<RideSession>): RideTotals = rides.fold(EMPTY) { acc, r -> acc + of(r) }

        private fun Double.safe() = if (isFinite() && this > 0) this else 0.0
    }
}
