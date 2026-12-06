package com.velo.core.tracking

import com.velo.domain.calculation.GpsFilterConfig

data class TrackingEngineConfig(
    val gps: GpsFilterConfig = GpsFilterConfig(),
    /** Persist buffered points once this many have accumulated... */
    val flushPointCount: Int = 20,
    /** ...or this long after the previous write (monotonic), whichever comes first. */
    val flushIntervalMillis: Long = 10_000,
    /** Live state refresh period for time-based values (elapsed time, signal state). */
    val tickMillis: Long = 1_000,
)
