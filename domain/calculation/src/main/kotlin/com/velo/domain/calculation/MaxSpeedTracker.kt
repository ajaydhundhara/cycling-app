package com.velo.domain.calculation

/**
 * Maximum speed as the largest median of [window] consecutive speeds. A single spurious
 * spike can never become the ride's maximum.
 */
class MaxSpeedTracker(private val window: Int = 3) {
    init { require(window >= 1 && window % 2 == 1) { "window must be a positive odd number" } }

    var maxSpeedMps: Double = 0.0
        private set
    private val recent = ArrayDeque<Double>(window)

    fun add(speedMps: Double) {
        recent.addLast(speedMps)
        if (recent.size > window) recent.removeFirst()
        if (recent.size == window) {
            val median = recent.sorted()[window / 2]
            if (median > maxSpeedMps) maxSpeedMps = median
        }
    }

    /** Clears the window (new segment) while keeping the maximum. */
    fun resetWindow() = recent.clear()

    fun restore(maxSpeedMps: Double) {
        this.maxSpeedMps = maxSpeedMps
        recent.clear()
    }
}
