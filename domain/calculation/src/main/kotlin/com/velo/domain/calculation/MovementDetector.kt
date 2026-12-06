package com.velo.domain.calculation

/**
 * Moving/stationary state with hysteresis, so GPS speed noise around a standstill does not
 * flicker the state. Starts moving at [GpsFilterConfig.movingStartSpeedMps]; stops only
 * after staying below [GpsFilterConfig.movingStopSpeedMps] for [GpsFilterConfig.stopDelayNanos].
 */
class MovementDetector(private val config: GpsFilterConfig = GpsFilterConfig()) {
    var isMoving: Boolean = false
        private set
    private var belowSinceNanos: Long? = null

    fun update(speedMps: Double, timeNanos: Long): Boolean {
        if (!isMoving) {
            if (speedMps >= config.movingStartSpeedMps) {
                isMoving = true
                belowSinceNanos = null
            }
        } else if (speedMps < config.movingStopSpeedMps) {
            val since = belowSinceNanos ?: timeNanos.also { belowSinceNanos = it }
            if (timeNanos - since >= config.stopDelayNanos) {
                isMoving = false
                belowSinceNanos = null
            }
        } else {
            belowSinceNanos = null
        }
        return isMoving
    }

    fun reset() {
        isMoving = false
        belowSinceNanos = null
    }
}
