package com.velo.domain.calculation.csc

/** Thresholds for turning CSC revolution counters into speed, cadence and distance. */
data class CscProcessorConfig(
    /** Wheel speeds above this are treated as a glitch or counter reset (≈ 100 km/h). */
    val maxWheelSpeedMps: Double = 27.8,
    /** Cadence above this is treated as a glitch or counter reset. */
    val maxCadenceRpm: Double = 250.0,
    /** Speed reads 0 when no new wheel event arrived for this long (≈ 2.5 km/h with a 2.1 m wheel). */
    val wheelStopTimeoutNanos: Long = 3 * NANOS_PER_SECOND,
    /** Cadence reads 0 when no new crank event arrived for this long (below ≈ 20 rpm). */
    val crankStopTimeoutNanos: Long = 3 * NANOS_PER_SECOND,
    /**
     * Event times are uint16 in 1/1024 s and wrap every 64 s. If more than this passes between two
     * notifications (or since the last new event) the time difference is ambiguous: the counters
     * are re-baselined (speed) instead of trusting a possibly wrapped interval.
     */
    val maxEventGapNanos: Long = 60 * NANOS_PER_SECOND,
) {
    companion object {
        const val NANOS_PER_SECOND = 1_000_000_000L
    }
}
