package com.velo.domain.calculation

import com.velo.core.model.GpsSignal
import com.velo.core.model.LocationSample

enum class RejectionReason {
    INVALID_COORDINATE,
    /** Accuracy missing or worse than the configured limit. */
    INACCURATE,
    /** Older than the max fix age. */
    STALE,
    /** Earlier than the last accepted fix. */
    OUT_OF_ORDER,
    /** Same time as (or too close to) the last accepted fix. */
    DUPLICATE,
    /** Implies an impossible speed: a GPS jump. */
    JUMP,
}

sealed interface FixResult {
    data class Rejected(val reason: RejectionReason) : FixResult

    /**
     * @property distanceAddedMeters distance credited to the ride for this fix (0 when stationary,
     *   at a segment start, or after a gap).
     * @property movingNanosAdded moving time credited for the interval ending at this fix.
     * @property startsNewSegment true for the first fix after start/resume, a signal gap or a re-anchor.
     */
    data class Accepted(
        val sample: LocationSample,
        val segment: Int,
        val speedMps: Double,
        val isMoving: Boolean,
        val distanceAddedMeters: Double,
        val movingNanosAdded: Long,
        val startsNewSegment: Boolean,
    ) : FixResult
}

/** Aggregates produced by [GpsTrackProcessor] (also used to restore it after recovery). */
data class GpsTotals(
    val distanceMeters: Double = 0.0,
    val movingNanos: Long = 0,
    val maxSpeedMps: Double = 0.0,
    val elevationGainMeters: Double = 0.0,
)

/**
 * Stateful GPS measurement pipeline (docs/TRACKING_ENGINE.md §3). Pure Kotlin: all time is
 * monotonic nanoseconds supplied by the caller. Not thread-safe; the engine serialises calls.
 *
 * Per fix: validate coordinates → freshness → ordering/duplicates → accuracy → jump detection →
 * distance (Haversine) → speed → movement state → moving time / distance → max speed, elevation.
 */
class GpsTrackProcessor(private val config: GpsFilterConfig = GpsFilterConfig()) {

    private val movement = MovementDetector(config)
    private val maxSpeed = MaxSpeedTracker(config.maxSpeedWindow)
    private val elevation = ElevationGainCalculator(config.elevationThresholdMeters)

    private var last: LocationSample? = null
    private var needsNewSegment = true
    private var consecutiveJumps = 0
    private var lastRejection: RejectionReason? = null

    var segment: Int = -1
        private set
    var distanceMeters: Double = 0.0
        private set
    var movingNanos: Long = 0
        private set
    var currentSpeedMps: Double = 0.0
        private set
    val isMoving: Boolean get() = movement.isMoving
    val totals: GpsTotals
        get() = GpsTotals(distanceMeters, movingNanos, maxSpeed.maxSpeedMps, elevation.gainMeters)

    /** Monotonic time of the last accepted fix, or null if none in the current segment. */
    val lastAcceptedNanos: Long? get() = last?.elapsedRealtimeNanos

    fun onFix(sample: LocationSample, nowNanos: Long): FixResult {
        if (!Coordinates.isValid(sample.latitude, sample.longitude)) return reject(RejectionReason.INVALID_COORDINATE)
        if (nowNanos - sample.elapsedRealtimeNanos > config.maxFixAgeNanos) return reject(RejectionReason.STALE)

        val previous = last
        if (previous != null) {
            val dt = sample.elapsedRealtimeNanos - previous.elapsedRealtimeNanos
            if (dt < 0) return reject(RejectionReason.OUT_OF_ORDER)
            if (dt < config.minIntervalNanos) return reject(RejectionReason.DUPLICATE)
        }

        val accuracy = sample.horizontalAccuracyMeters
        val limit = if (previous == null) config.firstFixMaxAccuracyMeters else config.maxAccuracyMeters
        if (accuracy == null || !accuracy.isFinite() || accuracy > limit) return reject(RejectionReason.INACCURATE)

        if (previous == null || needsNewSegment) return acceptAsSegmentStart(sample)

        val dt = sample.elapsedRealtimeNanos - previous.elapsedRealtimeNanos
        if (dt > config.signalGapNanos) {
            // Signal was lost: never draw or count a straight line across the gap.
            return acceptAsSegmentStart(sample)
        }

        val distance = Haversine.distanceMeters(previous.latitude, previous.longitude, sample.latitude, sample.longitude)
        val impliedSpeed = SpeedCalculator.fromDistance(distance, dt)
        val noiseFloor = (previous.horizontalAccuracyMeters ?: 0f) + accuracy
        if (impliedSpeed > config.maxSpeedMps && distance > noiseFloor) {
            consecutiveJumps++
            if (consecutiveJumps >= config.jumpsBeforeReanchor) {
                // The "jump" persists: the old anchor was the bad fix. Restart from here without the jump distance.
                return acceptAsSegmentStart(sample)
            }
            return reject(RejectionReason.JUMP)
        }
        consecutiveJumps = 0

        val speed = SpeedCalculator.speedFor(sample, impliedSpeed, config)
        val moving = movement.update(speed, sample.elapsedRealtimeNanos)
        val distanceAdded = if (moving) distance else 0.0
        val movingAdded = if (moving) dt else 0L
        distanceMeters += distanceAdded
        movingNanos += movingAdded
        currentSpeedMps = if (moving) speed else 0.0
        maxSpeed.add(speed)
        elevation.add(sample.altitudeMeters)
        last = sample
        clearRejection()
        return FixResult.Accepted(sample, segment, currentSpeedMps, moving, distanceAdded, movingAdded, startsNewSegment = false)
    }

    /** The next accepted fix starts a new segment (call on resume). Distance is never bridged. */
    fun breakSegment() {
        needsNewSegment = true
        last = null
        currentSpeedMps = 0.0
        movement.reset()
    }

    /** Restores totals for a recovered ride; the next fix starts a new segment. */
    fun restore(totals: GpsTotals, lastSegment: Int) {
        distanceMeters = totals.distanceMeters
        movingNanos = totals.movingNanos
        maxSpeed.restore(totals.maxSpeedMps)
        elevation.restore(totals.elevationGainMeters)
        segment = lastSegment
        breakSegment()
    }

    /**
     * Signal quality at [nowNanos]: LOST if nothing accepted for longer than the gap threshold,
     * WEAK if fixes are currently being rejected for accuracy, GOOD otherwise.
     */
    fun signal(nowNanos: Long): GpsSignal {
        // Rejection state is cleared on every acceptance, so it always refers to fixes after the last good one.
        val weak = lastRejection == RejectionReason.INACCURATE
        val lastAccepted = last?.elapsedRealtimeNanos ?: return if (weak) GpsSignal.WEAK else GpsSignal.ACQUIRING
        return when {
            nowNanos - lastAccepted > config.signalGapNanos -> GpsSignal.LOST
            weak -> GpsSignal.WEAK
            else -> GpsSignal.GOOD
        }
    }

    private fun acceptAsSegmentStart(sample: LocationSample): FixResult.Accepted {
        segment += 1
        needsNewSegment = false
        consecutiveJumps = 0
        movement.reset()
        maxSpeed.resetWindow()
        elevation.resetReference()
        elevation.add(sample.altitudeMeters)
        val speed = SpeedCalculator.speedFor(sample, derivedSpeedMps = null, config = config)
        val moving = movement.update(speed, sample.elapsedRealtimeNanos)
        currentSpeedMps = if (moving) speed else 0.0
        last = sample
        clearRejection()
        return FixResult.Accepted(sample, segment, currentSpeedMps, moving, 0.0, 0L, startsNewSegment = true)
    }

    private fun reject(reason: RejectionReason): FixResult.Rejected {
        lastRejection = reason
        return FixResult.Rejected(reason)
    }

    private fun clearRejection() {
        lastRejection = null
    }
}
