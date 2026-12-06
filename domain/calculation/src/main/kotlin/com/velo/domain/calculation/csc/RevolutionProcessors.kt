package com.velo.domain.calculation.csc

/** Why a reading only (re)established the counter baseline instead of producing a value. */
enum class BaselineReason {
    /** First reading since start, reset or reconnect. */
    FIRST_READING,

    /** Too long since the previous reading: the 64 s event-time wrap makes the interval ambiguous. */
    GAP,

    /** Revolutions increased but the event time did not: invalid data. */
    INVALID_EVENT_TIME,

    /**
     * The implied speed/cadence is impossible. Counters that go backwards (sensor reset or battery
     * change) land here too, because the unsigned difference becomes huge.
     */
    IMPLAUSIBLE,
}

sealed interface WheelUpdate {
    data class Baseline(val reason: BaselineReason) : WheelUpdate

    /** Same event as before (sensors repeat the last event while the wheel is not turning). */
    data object NoNewEvent : WheelUpdate

    /**
     * New wheel revolutions.
     * @property speedMps speed over the interval between the two events, or null when the
     *   interval is ambiguous (first revolution after a stop longer than the event-time wrap).
     */
    data class Revolutions(val revolutions: Long, val distanceMeters: Double, val speedMps: Double?) : WheelUpdate
}

sealed interface CrankUpdate {
    data class Baseline(val reason: BaselineReason) : CrankUpdate
    data object NoNewEvent : CrankUpdate
    data class Revolutions(val revolutions: Int, val cadenceRpm: Double?) : CrankUpdate
}

/**
 * Unsigned differences with wrap-around: the CSC counters and event times are free-running
 * uint32/uint16 values, so `current - previous` is taken modulo the counter range.
 */
object CscMath {
    fun delta16(previous: Int, current: Int): Long = Math.floorMod(current.toLong() - previous, CscProtocol.UINT16_RANGE)

    fun delta32(previous: Long, current: Long): Long = Math.floorMod(current - previous, CscProtocol.UINT32_RANGE)

    fun eventSeconds(delta: Long): Double = delta / CscProtocol.EVENT_TIME_UNITS_PER_SECOND
}

/**
 * Wheel revolution data → distance and speed. Pure; time is monotonic nanoseconds of notification
 * receipt supplied by the caller. Not thread-safe.
 *
 * Distance = Δrevolutions × circumference. Speed = distance / Δevent-time. Both deltas are
 * rollover safe ([CscMath]). Readings that cannot be trusted re-baseline the counters and add
 * nothing ([BaselineReason]).
 */
class WheelRevolutionProcessor(private val config: CscProcessorConfig = CscProcessorConfig()) {
    private var previous: WheelRevolutionData? = null
    private var previousReceivedNanos = 0L
    private var lastNewEventNanos: Long? = null

    /** Speed computed at the last new event (0 until the first one). */
    var lastSpeedMps: Double = 0.0
        private set

    fun onData(data: WheelRevolutionData, receivedNanos: Long, circumferenceMeters: Double): WheelUpdate {
        require(circumferenceMeters > 0) { "circumference must be positive" }
        val before = previous
        val beforeReceived = previousReceivedNanos
        previous = data
        previousReceivedNanos = receivedNanos

        if (before == null) return baseline(BaselineReason.FIRST_READING, receivedNanos)
        if (receivedNanos - beforeReceived > config.maxEventGapNanos) return baseline(BaselineReason.GAP, receivedNanos)

        val revolutions = CscMath.delta32(before.cumulativeRevolutions, data.cumulativeRevolutions)
        val timeUnits = CscMath.delta16(before.lastEventTime, data.lastEventTime)
        if (revolutions == 0L) return WheelUpdate.NoNewEvent
        if (timeUnits == 0L) return baseline(BaselineReason.INVALID_EVENT_TIME, receivedNanos)

        val distance = revolutions * circumferenceMeters
        val speed = distance / CscMath.eventSeconds(timeUnits)
        if (speed > config.maxWheelSpeedMps) return baseline(BaselineReason.IMPLAUSIBLE, receivedNanos)

        // After a long standstill the previous event may be more than one wrap (64 s) old: the
        // revolution count is still exact, but the interval (and so the speed) is not.
        val sinceLastEvent = receivedNanos - (lastNewEventNanos ?: receivedNanos)
        val unambiguous = sinceLastEvent <= config.maxEventGapNanos
        lastNewEventNanos = receivedNanos
        lastSpeedMps = if (unambiguous) speed else 0.0
        return WheelUpdate.Revolutions(revolutions, distance, if (unambiguous) speed else null)
    }

    /** Speed at [nowNanos]: 0 once no new wheel event arrived for the stop timeout; null before any data. */
    fun speedAt(nowNanos: Long): Double? {
        val lastEvent = lastNewEventNanos ?: return if (previous == null) null else 0.0
        return if (nowNanos - lastEvent > config.wheelStopTimeoutNanos) 0.0 else lastSpeedMps
    }

    /** Forget the baseline (reconnect, pause, source switch): the next reading adds nothing. */
    fun reset() {
        previous = null
        lastNewEventNanos = null
        lastSpeedMps = 0.0
    }

    private fun baseline(reason: BaselineReason, receivedNanos: Long): WheelUpdate {
        lastNewEventNanos = receivedNanos
        lastSpeedMps = 0.0
        return WheelUpdate.Baseline(reason)
    }
}

/** Crank revolution data → cadence. Same rules as [WheelRevolutionProcessor] with a uint16 counter. */
class CrankRevolutionProcessor(private val config: CscProcessorConfig = CscProcessorConfig()) {
    private var previous: CrankRevolutionData? = null
    private var previousReceivedNanos = 0L
    private var lastNewEventNanos: Long? = null

    var lastCadenceRpm: Double = 0.0
        private set

    fun onData(data: CrankRevolutionData, receivedNanos: Long): CrankUpdate {
        val before = previous
        val beforeReceived = previousReceivedNanos
        previous = data
        previousReceivedNanos = receivedNanos

        if (before == null) return baseline(BaselineReason.FIRST_READING, receivedNanos)
        if (receivedNanos - beforeReceived > config.maxEventGapNanos) return baseline(BaselineReason.GAP, receivedNanos)

        val revolutions = CscMath.delta16(before.cumulativeRevolutions, data.cumulativeRevolutions)
        val timeUnits = CscMath.delta16(before.lastEventTime, data.lastEventTime)
        if (revolutions == 0L) return CrankUpdate.NoNewEvent
        if (timeUnits == 0L) return baseline(BaselineReason.INVALID_EVENT_TIME, receivedNanos)

        val cadence = revolutions * 60.0 / CscMath.eventSeconds(timeUnits)
        if (cadence > config.maxCadenceRpm) return baseline(BaselineReason.IMPLAUSIBLE, receivedNanos)

        val sinceLastEvent = receivedNanos - (lastNewEventNanos ?: receivedNanos)
        val unambiguous = sinceLastEvent <= config.maxEventGapNanos
        lastNewEventNanos = receivedNanos
        lastCadenceRpm = if (unambiguous) cadence else 0.0
        return CrankUpdate.Revolutions(revolutions.toInt(), if (unambiguous) cadence else null)
    }

    /** Cadence at [nowNanos]: 0 once no new crank event arrived for the stop timeout; null before any data. */
    fun cadenceAt(nowNanos: Long): Double? {
        val lastEvent = lastNewEventNanos ?: return if (previous == null) null else 0.0
        return if (nowNanos - lastEvent > config.crankStopTimeoutNanos) 0.0 else lastCadenceRpm
    }

    fun reset() {
        previous = null
        lastNewEventNanos = null
        lastCadenceRpm = 0.0
    }

    private fun baseline(reason: BaselineReason, receivedNanos: Long): CrankUpdate {
        lastNewEventNanos = receivedNanos
        lastCadenceRpm = 0.0
        return CrankUpdate.Baseline(reason)
    }
}
