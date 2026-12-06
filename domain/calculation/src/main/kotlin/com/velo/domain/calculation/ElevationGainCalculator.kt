package com.velo.domain.calculation

/**
 * Cumulative climb with a dead band: altitude must rise at least [thresholdMeters] above the
 * reference before it counts, and the reference follows descents of the same size. This
 * removes GPS altitude jitter that would otherwise inflate gain on flat roads.
 */
class ElevationGainCalculator(private val thresholdMeters: Double = 3.0) {
    var gainMeters: Double = 0.0
        private set
    private var reference: Double? = null

    fun add(altitudeMeters: Double?) {
        if (altitudeMeters == null || !altitudeMeters.isFinite()) return
        val ref = reference ?: run { reference = altitudeMeters; return }
        val delta = altitudeMeters - ref
        when {
            delta >= thresholdMeters -> { gainMeters += delta; reference = altitudeMeters }
            -delta >= thresholdMeters -> reference = altitudeMeters
        }
    }

    /** Forget the reference (e.g. after a gap) while keeping accumulated gain. */
    fun resetReference() { reference = null }

    fun restore(gainMeters: Double) {
        this.gainMeters = gainMeters
        reference = null
    }
}
