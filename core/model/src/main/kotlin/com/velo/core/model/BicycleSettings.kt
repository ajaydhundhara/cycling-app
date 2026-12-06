package com.velo.core.model

import java.time.Instant

/** Single-bicycle configuration (spec §3). */
data class BicycleSettings(
    val wheelCircumferenceMm: Int,
    val bicycleName: String,
    val updatedAt: Instant,
) {
    companion object {
        /** 700×25c road tyre. */
        const val DEFAULT_WHEEL_CIRCUMFERENCE_MM = 2105
        const val MIN_WHEEL_CIRCUMFERENCE_MM = 1000
        const val MAX_WHEEL_CIRCUMFERENCE_MM = 3000
        const val DEFAULT_NAME = "My bike"

        fun default(now: Instant = Instant.EPOCH) =
            BicycleSettings(DEFAULT_WHEEL_CIRCUMFERENCE_MM, DEFAULT_NAME, now)
    }
}
