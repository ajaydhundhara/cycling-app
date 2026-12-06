package com.velo.domain.repository.sensor

import com.velo.core.model.BluetoothAvailability
import com.velo.core.model.DiscoveredSensor
import com.velo.core.model.SensorConnectionStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Bluetooth adapter and permission state. Implemented over the Android Bluetooth APIs in core:bluetooth. */
interface BluetoothAvailabilityProvider {
    /** Current state; adapter on/off changes arrive automatically while collected. */
    val availability: StateFlow<BluetoothAvailability>

    /** Re-checks permissions (no system broadcast exists for permission changes). */
    fun refresh()
}

/** Scans for sensors advertising the Cycling Speed and Cadence service. */
interface SensorScanner {
    /**
     * Scans while collected. Emits every advertisement seen (the same device repeatedly, with
     * updated RSSI). Fails with [SensorScanException] if scanning cannot start.
     */
    fun scan(): Flow<DiscoveredSensor>
}

enum class ScanFailure { BLUETOOTH_UNAVAILABLE, PERMISSION_MISSING, ALREADY_STARTED, TOO_FREQUENT, INTERNAL_ERROR }

class SensorScanException(val failure: ScanFailure, message: String? = null) : Exception(message ?: failure.name)

/** One raw notification of the CSC Measurement characteristic. Decoding happens in the domain layer. */
class SensorNotification(
    val address: String,
    /** Increments on every successful (re)connection, so consumers can drop stale counter baselines. */
    val connectionEpoch: Long,
    val value: ByteArray,
    /** Monotonic receipt time (same base as `MonotonicClock`). */
    val receivedAtNanos: Long,
) {
    override fun equals(other: Any?): Boolean = other is SensorNotification &&
        address == other.address && connectionEpoch == other.connectionEpoch &&
        receivedAtNanos == other.receivedAtNanos && value.contentEquals(other.value)

    override fun hashCode(): Int = 31 * (31 * address.hashCode() + receivedAtNanos.hashCode()) + value.contentHashCode()

    override fun toString(): String = "SensorNotification($address, epoch=$connectionEpoch, ${value.size} bytes, t=$receivedAtNanos)"
}

/**
 * Keeps BLE sensors connected for whoever needs them. Several clients (the tracking engine, the
 * sensor screen's live preview) can each [request] a set of addresses; the manager connects the
 * union and drops a device only when no client wants it any more. Unexpected disconnects are
 * retried with backoff until released. Bluetooth off / missing permission pauses attempts
 * ([com.velo.core.model.SensorConnectionState.WAITING_FOR_BLUETOOTH]) until it changes.
 */
interface SensorConnectionManager {
    /** Status of every device some client currently wants, keyed by address. */
    val connections: StateFlow<Map<String, SensorConnectionStatus>>

    /** Hot stream of CSC Measurement notifications from all connected devices. */
    val notifications: Flow<SensorNotification>

    /** Replaces the set of addresses [clientId] wants connected. */
    fun request(clientId: String, addresses: Set<String>)

    /** Drops all of [clientId]'s requests. */
    fun release(clientId: String)
}
