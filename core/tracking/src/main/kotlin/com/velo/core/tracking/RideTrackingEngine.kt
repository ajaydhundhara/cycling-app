package com.velo.core.tracking

import com.velo.core.model.FinishResult
import com.velo.core.model.RecoveryResult
import com.velo.core.model.StartResult
import com.velo.core.model.TransitionResult
import com.velo.core.common.ApplicationScope
import com.velo.core.model.GpsSignal
import com.velo.core.model.LiveRideState
import com.velo.core.model.LocationSample
import com.velo.core.model.MeasurementSource
import com.velo.core.model.RideSession
import com.velo.core.model.RideStatus
import com.velo.core.model.RideTrackPoint
import com.velo.core.model.TrackingMode
import com.velo.core.model.TrackingRecoveryState
import com.velo.core.model.TrackingStatus
import com.velo.domain.calculation.FixResult
import com.velo.domain.calculation.GpsTotals
import com.velo.domain.calculation.GpsTrackProcessor
import com.velo.domain.calculation.SpeedCalculator
import com.velo.domain.repository.MonotonicClock
import com.velo.domain.repository.RideRepository
import com.velo.domain.repository.location.LocationProvider
import com.velo.domain.repository.location.LocationUnavailableException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
 * transaction. At most one batch window is lost if the process dies.
 */
@Singleton
class RideTrackingEngine @Inject constructor(
    private val locationProvider: LocationProvider,
    private val rideRepository: RideRepository,
    private val monotonicClock: MonotonicClock,
    private val clock: Clock,
    @ApplicationScope private val scope: CoroutineScope,
    private val config: TrackingEngineConfig,
) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow(LiveRideState.Idle)
    val state: StateFlow<LiveRideState> = _state.asStateFlow()

    private val _persistenceFailures = MutableStateFlow(0)
    /** Count of failed (and retried) batch writes; surfaced for diagnostics. */
    val persistenceFailures: StateFlow<Int> = _persistenceFailures.asStateFlow()

    private var session: RideSession? = null
    private var processor = GpsTrackProcessor(config.gps)
    private val buffer = mutableListOf<RideTrackPoint>()
    private var persistedPointCount = 0
    private var lastFlushNanos = 0L

    /** Monotonic instant from which elapsed time is counted in this process. */
    private var elapsedOriginNanos = 0L
    /** Elapsed time carried over from before a recovery (including the unrecorded gap). */
    private var elapsedCarriedMillis = 0L

    private var locationJob: Job? = null
    private var tickerJob: Job? = null

    private val status: TrackingStatus get() = _state.value.status

    suspend fun start(mode: TrackingMode): StartResult = mutex.withLock {
        if (status != TrackingStatus.IDLE) return StartResult.InvalidState(status)
        if (mode != TrackingMode.GPS_ONLY) return StartResult.UnsupportedMode

        try {
            locationProvider.start()
        } catch (e: LocationUnavailableException) {
            return StartResult.LocationUnavailable(e.message ?: "Location unavailable")
        }

        val now = monotonicClock.elapsedRealtimeNanos()
        val newSession = RideSession.start(UUID.randomUUID(), clock.instant(), mode)
        try {
            rideRepository.startRide(newSession, recoveryState(newSession, RideStatus.ACTIVE, 0, 0))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            locationProvider.stop()
            throw e
        }

        session = newSession
        processor = GpsTrackProcessor(config.gps)
        buffer.clear()
        persistedPointCount = 0
        lastFlushNanos = now
        elapsedOriginNanos = now
        elapsedCarriedMillis = 0
        publish(TrackingStatus.ACTIVE, recovered = false)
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
        try {
            locationProvider.start()
        } catch (e: LocationUnavailableException) {
            return TransitionResult.LocationUnavailable(e.message ?: "Location unavailable")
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

        val now = monotonicClock.elapsedRealtimeNanos()
        session = stored
        processor = GpsTrackProcessor(config.gps).apply {
            restore(
                GpsTotals(
                    distanceMeters = stored.totalDistanceMeters,
                    movingNanos = stored.movingDurationMillis * NANOS_PER_MILLI,
                    maxSpeedMps = stored.maxSpeedMps,
                    elevationGainMeters = stored.elevationGainMeters,
                ),
                lastSegment = points.maxOfOrNull { it.segment } ?: -1,
            )
        }
        buffer.clear()
        persistedPointCount = points.size
        lastFlushNanos = now
        elapsedOriginNanos = now
        // The time the process was dead counts as elapsed (the ride was in progress) but never as moving.
        elapsedCarriedMillis = recovery.elapsedDurationMillis + gapMillis
        publish(TrackingStatus.PAUSED, recovered = true)
        flush(force = true)
        startTicker()
        RecoveryResult.Recovered(stored.id)
    }

    private fun startCollecting() {
        locationJob?.cancel()
        // UNDISPATCHED: subscribe to the hot stream before returning, so no fix delivered right
        // after start()/resume() can be missed.
        locationJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            locationProvider.locationUpdates().collect { sample -> onLocation(sample) }
        }
    }

    private suspend fun stopCollecting() {
        locationJob?.cancel()
        locationJob = null
        locationProvider.stop()
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive) {
                delay(config.tickMillis)
                mutex.withLock {
                    if (status == TrackingStatus.IDLE) return@withLock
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
        val due = buffer.size >= config.flushPointCount ||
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
        _state.value = LiveRideState(
            status = newStatus,
            rideId = current.id,
            trackingMode = current.trackingMode,
            startedAt = current.startedAt,
            distanceMeters = totals.distanceMeters,
            currentSpeedMps = if (newStatus == TrackingStatus.ACTIVE) processor.currentSpeedMps else 0.0,
            averageSpeedMps = SpeedCalculator.averageSpeed(totals.distanceMeters, movingMillis),
            maxSpeedMps = totals.maxSpeedMps,
            movingDurationMillis = movingMillis,
            elapsedDurationMillis = elapsedMillis(),
            elevationGainMeters = totals.elevationGainMeters,
            isMoving = newStatus == TrackingStatus.ACTIVE && processor.isMoving,
            gpsSignal = if (newStatus == TrackingStatus.ACTIVE) {
                processor.signal(monotonicClock.elapsedRealtimeNanos())
            } else {
                GpsSignal.OFF
            },
            recoveredFromInterruption = recovered,
        )
    }

    private companion object {
        const val NANOS_PER_MILLI = 1_000_000L
    }
}
