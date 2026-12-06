package com.velo.domain.calculation

/**
 * Tunable thresholds for the GPS pipeline (docs/TRACKING_ENGINE.md §3).
 * Defaults target cycling: speeds up to ~108 km/h, 1 Hz fused-location updates.
 */
data class GpsFilterConfig(
    /** Reject fixes whose horizontal accuracy is worse than this. */
    val maxAccuracyMeters: Float = 25f,
    /** Stricter bound for the first fix of a segment, which anchors distance. */
    val firstFixMaxAccuracyMeters: Float = 20f,
    /** Fixes older than this (vs. the monotonic clock) are stale. */
    val maxFixAgeNanos: Long = 10 * NANOS_PER_SECOND,
    /** Fixes closer together than this are treated as duplicates. */
    val minIntervalNanos: Long = 200 * NANOS_PER_MILLI,
    /** Implied speeds above this are physically implausible on a bicycle. */
    val maxSpeedMps: Double = 30.0,
    /** After this many consecutive jump rejections, the new position is accepted as a new anchor. */
    val jumpsBeforeReanchor: Int = 3,
    /** A gap between accepted fixes longer than this starts a new segment (no distance across it). */
    val signalGapNanos: Long = 15 * NANOS_PER_SECOND,
    /** Doppler speed is trusted when its reported accuracy is at most this (or unreported). */
    val maxSpeedAccuracyMps: Float = 2f,
    /** Movement hysteresis: start moving at or above this speed. */
    val movingStartSpeedMps: Double = 1.0,
    /** Movement hysteresis: stop after staying below this speed for [stopDelayNanos]. */
    val movingStopSpeedMps: Double = 0.5,
    val stopDelayNanos: Long = 3 * NANOS_PER_SECOND,
    /** Altitude changes smaller than this are treated as noise for elevation gain. */
    val elevationThresholdMeters: Double = 3.0,
    /** Max speed is the largest median over this many consecutive speeds (suppresses spikes). */
    val maxSpeedWindow: Int = 3,
) {
    companion object {
        const val NANOS_PER_MILLI = 1_000_000L
        const val NANOS_PER_SECOND = 1_000_000_000L
    }
}
