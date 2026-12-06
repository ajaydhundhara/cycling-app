package com.velo.domain.calculation

import com.velo.core.model.GpsSignal
import com.velo.core.model.LocationSample
import com.velo.core.model.MeasurementSource
import com.velo.core.model.TrackingMode
import com.velo.domain.calculation.csc.CrankRevolutionProcessor
import com.velo.domain.calculation.csc.CrankUpdate
import com.velo.domain.calculation.csc.CscMeasurement
import com.velo.domain.calculation.csc.CscProcessorConfig
import com.velo.domain.calculation.csc.WheelRevolutionProcessor
import com.velo.domain.calculation.csc.WheelUpdate
import kotlin.math.roundToInt

/** Ride aggregates (also used to restore a recovered ride). */
data class RideTotals(
    val distanceMeters: Double = 0.0,
    val movingNanos: Long = 0,
    val maxSpeedMps: Double = 0.0,
    val elevationGainMeters: Double = 0.0,
)

data class SensorMetricsConfig(
    val csc: CscProcessorConfig = CscProcessorConfig(),
    /**
     * A wheel sensor is "live" while valid wheel readings keep arriving at most this far apart.
     * In hybrid mode GPS takes over speed and distance once the sensor is not live.
     */
    val liveTimeoutNanos: Long = 5 * CscProcessorConfig.NANOS_PER_SECOND,
    /** Wheel speed thresholds for moving time (same hysteresis rules as GPS). */
    val movement: GpsFilterConfig = GpsFilterConfig(),
)

/** What one sensor notification contributed, for storing as a sensor sample. */
data class SensorReading(val speedMps: Double?, val cadenceRpm: Int?)

/**
 * Combines GPS and CSC sensor data into ride metrics for a [TrackingMode] (docs/TRACKING_ENGINE.md §7).
 *
 * - GPS_ONLY: delegates everything to [GpsTrackProcessor]; behaviour is identical to before sensors.
 * - SENSORS_ONLY: distance, speed, max speed and moving time come from wheel revolutions only.
 * - HYBRID: GPS always provides the route and elevation. While a wheel sensor is live, speed,
 *   distance and moving time come from it; otherwise from GPS.
 *
 * Double counting is impossible by construction: each interval of time is credited by exactly one
 * source. GPS increments that fall after the last sensor reading are held as *pending* while the
 * sensor is still considered live; the next sensor reading (whose revolution delta covers the same
 * time) discards them, and if the sensor goes stale instead they are credited. A sensor reading
 * after it was not live only sets a new baseline, because GPS has already covered that interval.
 *
 * Pure Kotlin, monotonic nanoseconds supplied by the caller, not thread-safe.
 */
class RideMetricsProcessor(
    val mode: TrackingMode,
    gpsConfig: GpsFilterConfig = GpsFilterConfig(),
    private val sensorConfig: SensorMetricsConfig = SensorMetricsConfig(),
) {
    val gps = GpsTrackProcessor(gpsConfig)

    private class Device(config: CscProcessorConfig) {
        val wheel = WheelRevolutionProcessor(config)
        val crank = CrankRevolutionProcessor(config)
        var connectionEpoch = Long.MIN_VALUE
        var lastWheelNanos: Long? = null
        var lastCrankNanos: Long? = null
    }

    private data class PendingGps(val distanceMeters: Double, val movingNanos: Long, val speedMps: Double)

    private val devices = mutableMapOf<String, Device>()
    private var wheelDeviceKey: String? = null

    // Sensor/hybrid aggregates (unused in GPS_ONLY, where the GPS processor owns the totals).
    private var distanceMeters = 0.0
    private var movingNanos = 0L
    private val maxSpeed = MaxSpeedTracker(gpsConfig.maxSpeedWindow)
    private val sensorMovement = MovementDetector(sensorConfig.movement)
    private var lastAuthority: MeasurementSource? = null
    private var lastGpsFixNanos: Long? = null
    private val pending = mutableListOf<PendingGps>()

    val totals: RideTotals
        get() = if (mode == TrackingMode.GPS_ONLY) {
            gps.totals.let { RideTotals(it.distanceMeters, it.movingNanos, it.maxSpeedMps, it.elevationGainMeters) }
        } else {
            RideTotals(
                distanceMeters = distanceMeters,
                movingNanos = movingNanos,
                maxSpeedMps = maxSpeed.maxSpeedMps,
                elevationGainMeters = if (mode.usesGps) gps.totals.elevationGainMeters else 0.0,
            )
        }

    fun onFix(sample: LocationSample, nowNanos: Long): FixResult {
        val result = gps.onFix(sample, nowNanos)
        if (mode != TrackingMode.HYBRID || result !is FixResult.Accepted) return result

        settlePending(nowNanos)
        val intervalStart = lastGpsFixNanos
        lastGpsFixNanos = sample.elapsedRealtimeNanos
        if (result.startsNewSegment || intervalStart == null) return result

        val lastSensor = lastWheelReadingNanos()
        when {
            !sensorLive(nowNanos) -> creditGps(result.distanceAddedMeters, result.movingNanosAdded, result.speedMps)
            // Interval entirely after the last sensor reading: keep until we know whether the sensor covers it.
            lastSensor != null && intervalStart >= lastSensor ->
                pending += PendingGps(result.distanceAddedMeters, result.movingNanosAdded, result.speedMps)
            // Otherwise the sensor's next revolution delta covers this interval.
        }
        return result
    }

    /**
     * Processes one CSC measurement from the device [key]. A new [connectionEpoch] (reconnect)
     * resets that device's counters, so revolutions made while disconnected are never credited.
     */
    fun onSensorData(
        key: String,
        connectionEpoch: Long,
        measurement: CscMeasurement,
        receivedNanos: Long,
        circumferenceMeters: Double,
    ): SensorReading {
        settlePending(receivedNanos)
        val device = devices.getOrPut(key) { Device(sensorConfig.csc) }
        if (device.connectionEpoch != connectionEpoch) {
            device.wheel.reset()
            device.crank.reset()
            device.connectionEpoch = connectionEpoch
        }

        var speed: Double? = null
        measurement.wheel?.let { wheelData ->
            val previousWheel = device.lastWheelNanos
            val wasLive = previousWheel != null && receivedNanos - previousWheel <= sensorConfig.liveTimeoutNanos
            // In hybrid mode GPS covered the time the sensor was silent: start a fresh baseline.
            if (mode == TrackingMode.HYBRID && !wasLive) device.wheel.reset()
            val current = wheelDeviceKey
            if (current == null || current == key || !deviceWheelLive(current, receivedNanos)) {
                if (current != key) device.wheel.reset()
                wheelDeviceKey = key
            }
            val update = device.wheel.onData(wheelData, receivedNanos, circumferenceMeters)
            device.lastWheelNanos = receivedNanos
            if (wheelDeviceKey == key) creditSensor(update, wasLive, previousWheel, receivedNanos)
            speed = device.wheel.speedAt(receivedNanos)
        }

        var cadence: Int? = null
        measurement.crank?.let { crankData ->
            val update = device.crank.onData(crankData, receivedNanos)
            device.lastCrankNanos = receivedNanos
            cadence = when (update) {
                is CrankUpdate.Revolutions -> update.cadenceRpm?.roundToInt()
                else -> device.crank.cadenceAt(receivedNanos)?.roundToInt()
            }
        }
        return SensorReading(speed, cadence)
    }

    /** Pause/resume or recovery: GPS starts a new segment and every sensor counter re-baselines. */
    fun breakSegment() {
        gps.breakSegment()
        devices.values.forEach {
            it.wheel.reset()
            it.crank.reset()
            it.lastWheelNanos = null
            it.lastCrankNanos = null
        }
        wheelDeviceKey = null
        sensorMovement.reset()
        maxSpeed.resetWindow()
        lastAuthority = null
        lastGpsFixNanos = null
        pending.clear()
    }

    fun restore(totals: RideTotals, lastSegment: Int) {
        gps.restore(
            GpsTotals(totals.distanceMeters, totals.movingNanos, totals.maxSpeedMps, totals.elevationGainMeters),
            lastSegment,
        )
        distanceMeters = totals.distanceMeters
        movingNanos = totals.movingNanos
        maxSpeed.restore(totals.maxSpeedMps)
        breakSegment()
    }

    /** Credits pending GPS increments once the sensor is no longer live. Call on every tick. */
    fun settlePending(nowNanos: Long) {
        if (pending.isEmpty() || sensorLive(nowNanos)) return
        pending.forEach { creditGps(it.distanceMeters, it.movingNanos, it.speedMps) }
        pending.clear()
    }

    fun sensorLive(nowNanos: Long): Boolean = wheelDeviceKey?.let { deviceWheelLive(it, nowNanos) } == true

    fun speedSource(nowNanos: Long): MeasurementSource? = when (mode) {
        TrackingMode.GPS_ONLY -> MeasurementSource.GPS
        TrackingMode.SENSORS_ONLY -> if (sensorLive(nowNanos)) MeasurementSource.BLUETOOTH_SENSOR else null
        TrackingMode.HYBRID -> if (sensorLive(nowNanos)) MeasurementSource.BLUETOOTH_SENSOR else MeasurementSource.GPS
    }

    fun currentSpeedMps(nowNanos: Long): Double = when (speedSource(nowNanos)) {
        MeasurementSource.BLUETOOTH_SENSOR -> wheelSpeed(nowNanos)
        MeasurementSource.GPS -> gps.currentSpeedMps
        null -> 0.0
    }

    fun isMoving(nowNanos: Long): Boolean = when (speedSource(nowNanos)) {
        MeasurementSource.BLUETOOTH_SENSOR -> sensorMovement.isMoving
        MeasurementSource.GPS -> gps.isMoving
        null -> false
    }

    /** Most recent cadence from any live crank sensor; null when there is none. */
    fun cadenceRpm(nowNanos: Long): Int? = devices.values
        .filter { d -> d.lastCrankNanos?.let { nowNanos - it <= sensorConfig.liveTimeoutNanos } == true }
        .maxByOrNull { it.lastCrankNanos!! }
        ?.crank?.cadenceAt(nowNanos)?.roundToInt()

    /** True once any sensor delivered a reading within the live timeout (wheel or crank). */
    fun anySensorLive(nowNanos: Long): Boolean = devices.values.any { d ->
        listOfNotNull(d.lastWheelNanos, d.lastCrankNanos).any { nowNanos - it <= sensorConfig.liveTimeoutNanos }
    }

    fun gpsSignal(nowNanos: Long): GpsSignal = if (mode.usesGps) gps.signal(nowNanos) else GpsSignal.OFF

    private fun wheelSpeed(nowNanos: Long): Double =
        wheelDeviceKey?.let { devices[it]?.wheel?.speedAt(nowNanos) } ?: 0.0

    private fun lastWheelReadingNanos(): Long? = wheelDeviceKey?.let { devices[it]?.lastWheelNanos }

    private fun deviceWheelLive(key: String, nowNanos: Long): Boolean =
        devices[key]?.lastWheelNanos?.let { nowNanos - it <= sensorConfig.liveTimeoutNanos } == true

    private fun creditSensor(update: WheelUpdate, wasLive: Boolean, previousNanos: Long?, receivedNanos: Long) {
        // The sensor covers the time since its previous reading: any GPS increment held for it is superseded.
        pending.clear()
        switchAuthority(MeasurementSource.BLUETOOTH_SENSOR)
        val speed = (update as? WheelUpdate.Revolutions)?.speedMps ?: wheelSpeedForMovement(update, receivedNanos)
        val moving = sensorMovement.update(speed, receivedNanos)
        if (update is WheelUpdate.Revolutions) {
            distanceMeters += update.distanceMeters
            update.speedMps?.let { maxSpeed.add(it) }
        }
        if (moving && wasLive && previousNanos != null) movingNanos += receivedNanos - previousNanos
    }

    private fun wheelSpeedForMovement(update: WheelUpdate, receivedNanos: Long): Double =
        if (update is WheelUpdate.NoNewEvent) wheelSpeed(receivedNanos) else 0.0

    private fun creditGps(distance: Double, moving: Long, speed: Double) {
        switchAuthority(MeasurementSource.GPS)
        distanceMeters += distance
        movingNanos += moving
        maxSpeed.add(speed)
    }

    /** Max speed is a median over consecutive speeds; never mix the two sources in one window. */
    private fun switchAuthority(source: MeasurementSource) {
        if (lastAuthority != source) maxSpeed.resetWindow()
        lastAuthority = source
    }
}
