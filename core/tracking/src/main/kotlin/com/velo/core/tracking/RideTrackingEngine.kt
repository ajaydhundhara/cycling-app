package com.velo.core.tracking

import com.velo.core.model.BicycleSettings
import com.velo.core.model.FinishResult
import com.velo.core.model.RecoveryResult
import com.velo.core.model.StartResult
import com.velo.core.model.TransitionResult
import com.velo.core.common.ApplicationScope
import com.velo.core.model.GpsSignal
import com.velo.core.model.LiveRideState
import com.velo.core.model.LocationSample
import com.velo.core.model.MeasurementSource
import com.velo.core.model.RideSensorSample
import com.velo.core.model.RideSession
import com.velo.core.model.RideStatus
import com.velo.core.model.RideTrackPoint
import com.velo.core.model.SensorConnectionState
import com.velo.core.model.SensorDevice
import com.velo.core.model.SensorSignal
import com.velo.core.model.TrackingMode
import com.velo.core.model.TrackingRecoveryState
import com.velo.core.model.TrackingStatus
import com.velo.domain.calculation.FixResult
import com.velo.domain.calculation.RideMetricsProcessor
import com.velo.domain.calculation.RideTotals
import com.velo.domain.calculation.SpeedCalculator
import com.velo.domain.calculation.csc.CscDecodeResult
import com.velo.domain.calculation.csc.CscDecoder
import com.velo.domain.repository.BicycleSettingsRepository
import com.velo.domain.repository.MonotonicClock
import com.velo.domain.repository.RideRepository
import com.velo.domain.repository.SensorDeviceRepository
import com.velo.domain.repository.location.LocationProvider
import com.velo.domain.repository.location.LocationUnavailableException
import com.velo.domain.repository.sensor.BluetoothAvailabilityProvider
import com.velo.domain.repository.sensor.SensorConnectionManager
import com.velo.domain.repository.sensor.SensorNotification
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Owns the lifecycle of the ride being recorded (docs/TRACKING_ENGINE.md).
 *
 * State machine:
 * ```
 * IDLE --start--> ACTIVE --pause--> PAUSED --resume--> ACTIVE
 * ACTIVE|PAUSED --finish--> IDLE (ride COMPLETED)
 * IDLE --recover--> PAUSED (interrupted ride restored)
 * ```
 * Every transition is serialised by a mutex; invalid transitions return an InvalidState result
 * and change nothing.
 *
 * Time: all durations use [MonotonicClock]. Wall-clock [Clock] is used only for stored
 * timestamps and to estimate the unrecorded gap when recovering after process death.
 *
 * Persistence: accepted fixes are buffered and written in batches (count or time threshold,
 * and on every transition) together with the ride aggregates and the recovery pointer in one
 * transaction. At most one batch window is lost if the process dies. Sensor samples are written
 * right after each checkpoint.
 *
 * Modes (docs/TRACKING_ENGINE.md §7): GPS_ONLY uses location only; SENSORS_ONLY uses the saved
 * CSC sensors only; HYBRID uses both, with GPS as the fallback for speed and distance. Metrics are
 * combined by [RideMetricsProcessor], which guarantees that no interval is counted twice.
 */
@Singleton
class RideTrackingEngine @Inject constructor(
    private val locationProvider: LocationProvider,
    private val rideRepository: RideRepository,
    private val monotonicClock: MonotonicClock,
    private val clock: Clock,
    @ApplicationScope private val scope: CoroutineScope,
    private val config: TrackingEngineConfig,
    private val sensorConnections: SensorConnectionManager,
    private val sensorDevices: SensorDeviceRepository,
    private val bicycleSettings: BicycleSettingsRepository,
    private val bluetooth: BluetoothAvailabilityProvider,
) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow(LiveRideState.Idle)
    val state: StateFlow<LiveRideState> = _state.asStateFlow()

    private val _persistenceFailures = MutableStateFlow(0)
    /** Count of failed (and retried) batch writes; surfaced for diagnostics. */
    val persistenceFailures: StateFlow<Int> = _persistenceFailures.asStateFlow()

    private val _sensorDecodeFailures = MutableStateFlow(0)
    /** Count of sensor notifications that could not be decoded; surfaced for diagnostics. */
    val sensorDecodeFailures: StateFlow<Int> = _sensorDecodeFailures.asStateFlow()

    private var session: RideSession? = null
    private var processor = RideMetricsProcessor(TrackingMode.GPS_ONLY, config.gps, config.sensors)
    private val buffer = mutableListOf<RideTrackPoint>()
    private val sampleBuffer = mutableListOf<RideSensorSample>()
    private val lastSampleNanos = mutableMapOf<String, Long>()

    /** The ride's sensors by address (empty in GPS_ONLY). */
    private var rideSensors: Map<String, SensorDevice> = emptyMap()
    private var circumferenceMeters = DEFAULT_CIRCUMFERENCE_METERS
    private var persistedPointCount = 0
    private var lastFlushNanos = 0L

    /** Monotonic instant from which elapsed time is counted in this process. */
    private var elapsedOriginNanos = 0L
    /** Elapsed time carried over from before a recovery (including the unrecorded gap). */
    private var elapsedCarriedMillis = 0L

    private var locationJob: Job? = null
    private var sensorJob: Job? = null
    private var tickerJob: Job? = null

    private val status: TrackingStatus get() = _state.value.status

    suspend fun start(mode: TrackingMode): StartResult = mutex.withLock {
        if (status != TrackingStatus.IDLE) return StartResult.InvalidState(status)

        val sensors = if (mode.usesSensors) sensorsFor(mode) else emptyList()
        if (mode.usesSensors && sensors.isEmpty()) return StartResult.NoSensor
        if (mode == TrackingMode.SENSORS_ONLY) {
            val availability = bluetooth.availability.value
            if (!availability.readyToConnect) return StartResult.BluetoothUnavailable(availability)
        }
        if (mode.usesGps) {
            try {
                locationProvider.start()
            } catch (e: LocationUnavailableException) {
                return StartResult.LocationUnavailable(e.message ?: "Location unavailable")
            }
        }

        val now = monotonicClock.elapsedRealtimeNanos()
        val newSession = RideSession.start(UUID.randomUUID(), clock.instant(), mode)
        try {
            if (mode.usesSensors) circumferenceMeters = currentCircumferenceMeters()
            rideRepository.startRide(newSession, recoveryState(newSession, RideStatus.ACTIVE, 0, 0))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (mode.usesGps) locationProvider.stop()
            throw e
        }

        session = newSession
        processor = RideMetricsProcessor(mode, config.gps, config.sensors)
        rideSensors = sensors.associateBy { it.deviceAddress }
        buffer.clear()
        sampleBuffer.clear()
        lastSampleNanos.clear()
        persistedPointCount = 0
        lastFlushNanos = now
        elapsedOriginNanos = now
        elapsedCarriedMillis = 0
        publish(TrackingStatus.ACTIVE, recovered = false)
        connectSensors()
        startCollecting()
        startTicker()
        StartResult.Started(newSession.id)
    }

    suspend fun pause(): TransitionResult = mutex.withLock {
        if (status != TrackingStatus.ACTIVE) return TransitionResult.InvalidState(status)
        stopCollecting()
        processor.breakSegment()
        publish(TrackingStatus.PAUSED)
        flush(force = true)
        TransitionResult.Success
    }

    suspend fun resume(): TransitionResult = mutex.withLock {
        if (status != TrackingStatus.PAUSED) return TransitionResult.InvalidState(status)
        if (processor.mode.usesGps) {
            try {
                locationProvider.start()
            } catch (e: LocationUnavailableException) {
                return TransitionResult.LocationUnavailable(e.message ?: "Location unavailable")
            }
        }
        processor.breakSegment()
        publish(TrackingStatus.ACTIVE)
        flush(force = true)
        startCollecting()
        if (tickerJob?.isActive != true) startTicker()
        TransitionResult.Success
    }

    suspend fun finish(): FinishResult = mutex.withLock {
        val current = session
        if (current == null || status == TrackingStatus.IDLE) return FinishResult.InvalidState(status)
        stopCollecting()
        tickerJob?.cancel()
        tickerJob = null

        val final = buildSession(current, RideStatus.COMPLETED).copy(endedAt = clock.instant())
        val points = buffer.toList()
        try {
            writeSamples()
            rideRepository.finishRide(final, points)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Nothing is lost: the buffer and the stored ride are untouched. Location is already
            // stopped, so the ride is left PAUSED (consistent with no GPS) and finish can be retried.
            _persistenceFailures.value += 1
            processor.breakSegment()
            publish(TrackingStatus.PAUSED)
            flush(force = true)
            startTicker()
            return FinishResult.PersistenceFailed(e.message ?: e::class.simpleName.orEmpty())
        }
        buffer.clear()
        session = null
        releaseSensors()
        _state.value = LiveRideState.Idle
        FinishResult.Finished(final.id)
    }

    /**
     * Restores a ride whose process died while recording. The ride resumes in PAUSED so
     * the rider decides whether to continue or finish; nothing is ever silently discarded.
     */
    suspend fun recover(): RecoveryResult = mutex.withLock {
        if (status != TrackingStatus.IDLE) return RecoveryResult.InvalidState(status)
        val recovery = rideRepository.getRecoveryState() ?: return RecoveryResult.NothingToRecover
        val stored = rideRepository.getRide(recovery.rideId)
        if (stored == null) {
            rideRepository.markInterrupted(recovery.rideId, clock.instant())
            return RecoveryResult.Discarded
        }
        val points = rideRepository.getTrackPoints(stored.id)
        val gapMillis = Duration.between(recovery.lastCheckpointAt, clock.instant()).toMillis().coerceAtLeast(0)

        val mode = stored.trackingMode
        // A sensor forgotten since the ride started is simply not reconnected; hybrid then uses GPS.
        val sensors = if (mode.usesSensors) sensorsFor(mode) else emptyList()
        if (mode.usesSensors) circumferenceMeters = currentCircumferenceMeters()

        val now = monotonicClock.elapsedRealtimeNanos()
        session = stored
        processor = RideMetricsProcessor(mode, config.gps, config.sensors).apply {
            restore(
                RideTotals(
                    distanceMeters = stored.totalDistanceMeters,
                    movingNanos = stored.movingDurationMillis * NANOS_PER_MILLI,
                    maxSpeedMps = stored.maxSpeedMps,
                    elevationGainMeters = stored.elevationGainMeters,
                ),
                lastSegment = points.maxOfOrNull { it.segment } ?: -1,
            )
        }
        rideSensors = sensors.associateBy { it.deviceAddress }
        buffer.clear()
        sampleBuffer.clear()
        lastSampleNanos.clear()
        persistedPointCount = points.size
        lastFlushNanos = now
        elapsedOriginNanos = now
        // The time the process was dead counts as elapsed (the ride was in progress) but never as moving.
        elapsedCarriedMillis = recovery.elapsedDurationMillis + gapMillis
        publish(TrackingStatus.PAUSED, recovered = true)
        flush(force = true)
        connectSensors()
        startTicker()
        RecoveryResult.Recovered(stored.id)
    }

    private fun startCollecting() {
        locationJob?.cancel()
        sensorJob?.cancel()
        // UNDISPATCHED: subscribe to the hot streams before returning, so no fix or notification
        // delivered right after start()/resume() can be missed.
        if (processor.mode.usesGps) {
            locationJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                locationProvider.locationUpdates().collect { sample -> onLocation(sample) }
            }
        }
        if (processor.mode.usesSensors) {
            sensorJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                sensorConnections.notifications.collect { notification -> onSensorNotification(notification) }
            }
        }
    }

    /** Stops data collection. Sensor links stay up while paused, so resuming is instant. */
    private suspend fun stopCollecting() {
        locationJob?.cancel()
        locationJob = null
        sensorJob?.cancel()
        sensorJob = null
        if (processor.mode.usesGps) locationProvider.stop()
    }

    private fun connectSensors() {
        if (rideSensors.isNotEmpty()) sensorConnections.request(SENSOR_CLIENT_ID, rideSensors.keys)
    }

    private fun releaseSensors() {
        sensorConnections.release(SENSOR_CLIENT_ID)
        rideSensors = emptyMap()
    }

    /** Saved CSC sensors usable for [mode]; sensor-only needs at least one that reports wheel data. */
    private suspend fun sensorsFor(mode: TrackingMode): List<SensorDevice> {
        val csc = sensorDevices.observeDevices().first().filter { it.isPaired && it.sensorType.isCyclingSpeedCadence }
        if (mode == TrackingMode.SENSORS_ONLY && csc.none { it.sensorType.reportsWheelRevolutions }) return emptyList()
        return csc
    }

    private suspend fun currentCircumferenceMeters(): Double =
        bicycleSettings.settings.first().wheelCircumferenceMm / 1000.0

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                delay(config.tickMillis)
                mutex.withLock {
                    if (status == TrackingStatus.IDLE) return@withLock
                    if (status == TrackingStatus.ACTIVE) processor.settlePending(monotonicClock.elapsedRealtimeNanos())
                    publish(status)
                    if (status == TrackingStatus.ACTIVE) flush(force = false)
                }
            }
        }
    }

    private suspend fun onLocation(sample: LocationSample) = mutex.withLock {
        val current = session ?: return@withLock
        if (status != TrackingStatus.ACTIVE) return@withLock
        val result = processor.onFix(sample, monotonicClock.elapsedRealtimeNanos())
        if (result is FixResult.Accepted) {
            buffer += RideTrackPoint(
                rideId = current.id,
                latitude = sample.latitude,
                longitude = sample.longitude,
                altitudeMeters = sample.altitudeMeters,
                accuracyMeters = sample.horizontalAccuracyMeters,
                speedMps = result.speedMps,
                recordedAt = Instant.ofEpochMilli(sample.timeMillis),
                source = MeasurementSource.GPS,
                segment = result.segment,
            )
        }
        publish(TrackingStatus.ACTIVE)
        flush(force = false)
    }

    private suspend fun onSensorNotification(notification: SensorNotification) = mutex.withLock {
        val current = session ?: return@withLock
        if (status != TrackingStatus.ACTIVE) return@withLock
        val device = rideSensors[notification.address] ?: return@withLock
        val decoded = CscDecoder.decodeMeasurement(notification.value)
        if (decoded !is CscDecodeResult.Success) {
            _sensorDecodeFailures.value += 1
            return@withLock
        }
        val received = notification.receivedAtNanos
        val reading = processor.onSensorData(
            key = notification.address,
            connectionEpoch = notification.connectionEpoch,
            measurement = decoded.measurement,
            receivedNanos = received,
            circumferenceMeters = circumferenceMeters,
        )
        val lastSample = lastSampleNanos[notification.address]
        val sampleDue = lastSample == null || received - lastSample >= config.sensorSampleIntervalMillis * NANOS_PER_MILLI
        if (sampleDue && (reading.speedMps != null || reading.cadenceRpm != null)) {
            sampleBuffer += RideSensorSample(
                rideId = current.id,
                sensorId = device.id,
                recordedAt = clock.instant(),
                speedMps = reading.speedMps,
                cadenceRpm = reading.cadenceRpm,
                heartRateBpm = null,
            )
            lastSampleNanos[notification.address] = received
        }
        publish(TrackingStatus.ACTIVE)
        flush(force = false)
    }

    /**
     * Writes buffered points + aggregates when thresholds are met (or always when [force]).
     * A failed write never stops tracking: points stay buffered and are retried on the next flush.
     */
    private suspend fun flush(force: Boolean) {
        try {
            flushOrThrow(force)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _persistenceFailures.value += 1
        }
    }

    private suspend fun flushOrThrow(force: Boolean) {
        val current = session ?: return
        val now = monotonicClock.elapsedRealtimeNanos()
        val due = buffer.size >= config.flushPointCount || sampleBuffer.size >= config.flushPointCount ||
            now - lastFlushNanos >= config.flushIntervalMillis * NANOS_PER_MILLI
        if (!force && !due) return
        val rideStatus = if (status == TrackingStatus.PAUSED) RideStatus.PAUSED else RideStatus.ACTIVE
        val updated = buildSession(current, rideStatus)
        val points = buffer.toList()
        rideRepository.checkpoint(
            updated,
            points,
            recoveryState(updated, rideStatus, updated.elapsedDurationMillis, updated.movingDurationMillis),
        )
        // Only drop points once they are safely stored; a failed write is retried next flush.
        buffer.subList(0, points.size).clear()
        persistedPointCount += points.size
        session = updated
        lastFlushNanos = now
        writeSamples()
    }

    /** Writes buffered sensor samples; on failure they stay buffered and are retried. */
    private suspend fun writeSamples() {
        if (sampleBuffer.isEmpty()) return
        val samples = sampleBuffer.toList()
        // A sensor forgotten during the ride no longer exists: keep its samples, unlinked (as Room's SET NULL would).
        val known = sensorDevices.observeDevices().first().map { it.id }.toSet()
        sensorDevices.addSamples(samples.map { if (it.sensorId in known) it else it.copy(sensorId = null) })
        sampleBuffer.subList(0, samples.size).clear()
    }

    private fun buildSession(base: RideSession, rideStatus: RideStatus): RideSession {
        val totals = processor.totals
        val movingMillis = totals.movingNanos / NANOS_PER_MILLI
        return base.copy(
            status = rideStatus,
            totalDistanceMeters = totals.distanceMeters,
            movingDurationMillis = movingMillis,
            elapsedDurationMillis = elapsedMillis(),
            averageSpeedMps = SpeedCalculator.averageSpeed(totals.distanceMeters, movingMillis),
            maxSpeedMps = totals.maxSpeedMps,
            elevationGainMeters = totals.elevationGainMeters,
            gpsPointCount = persistedPointCount + buffer.size,
        )
    }

    private fun elapsedMillis(): Long =
        elapsedCarriedMillis + (monotonicClock.elapsedRealtimeNanos() - elapsedOriginNanos) / NANOS_PER_MILLI

    private fun recoveryState(s: RideSession, rideStatus: RideStatus, elapsed: Long, moving: Long) =
        TrackingRecoveryState(s.id, rideStatus, s.trackingMode, elapsed, moving, clock.instant())

    private fun publish(newStatus: TrackingStatus, recovered: Boolean = _state.value.recoveredFromInterruption) {
        val current = session ?: return
        val totals = processor.totals
        val movingMillis = totals.movingNanos / NANOS_PER_MILLI
        val now = monotonicClock.elapsedRealtimeNanos()
        val active = newStatus == TrackingStatus.ACTIVE
        _state.value = LiveRideState(
            status = newStatus,
            rideId = current.id,
            trackingMode = current.trackingMode,
            startedAt = current.startedAt,
            distanceMeters = totals.distanceMeters,
            currentSpeedMps = if (active) processor.currentSpeedMps(now) else 0.0,
            averageSpeedMps = SpeedCalculator.averageSpeed(totals.distanceMeters, movingMillis),
            maxSpeedMps = totals.maxSpeedMps,
            movingDurationMillis = movingMillis,
            elapsedDurationMillis = elapsedMillis(),
            elevationGainMeters = totals.elevationGainMeters,
            isMoving = active && processor.isMoving(now),
            gpsSignal = if (active) processor.gpsSignal(now) else GpsSignal.OFF,
            recoveredFromInterruption = recovered,
            cadenceRpm = if (active) processor.cadenceRpm(now) else null,
            speedSource = if (active) processor.speedSource(now) else null,
            sensorSignal = if (active) sensorSignal(now) else SensorSignal.OFF,
        )
    }

    private fun sensorSignal(nowNanos: Long): SensorSignal {
        if (!processor.mode.usesSensors) return SensorSignal.OFF
        if (processor.anySensorLive(nowNanos)) return SensorSignal.RECEIVING
        if (!bluetooth.availability.value.readyToConnect) return SensorSignal.BLUETOOTH_UNAVAILABLE
        val states = rideSensors.keys.mapNotNull { sensorConnections.connections.value[it]?.state }.toSet()
        return when {
            SensorConnectionState.CONNECTED in states || SensorConnectionState.UNSUPPORTED in states -> SensorSignal.NO_DATA
            SensorConnectionState.RECONNECTING in states -> SensorSignal.RECONNECTING
            SensorConnectionState.WAITING_FOR_BLUETOOTH in states -> SensorSignal.BLUETOOTH_UNAVAILABLE
            else -> SensorSignal.CONNECTING
        }
    }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
        const val SENSOR_CLIENT_ID = "ride-tracking"
        const val DEFAULT_CIRCUMFERENCE_METERS = BicycleSettings.DEFAULT_WHEEL_CIRCUMFERENCE_MM / 1000.0
    }
}
