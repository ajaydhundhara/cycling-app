package com.velo.core.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import com.velo.core.model.CscFeatures
import com.velo.core.model.SensorConnectionState
import com.velo.core.model.SensorConnectionStatus
import com.velo.domain.calculation.csc.CscDecoder
import com.velo.domain.calculation.csc.CscProtocol
import com.velo.domain.repository.MonotonicClock
import com.velo.domain.repository.sensor.SensorNotification
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

/**
 * GATT client for one CSC sensor (docs/BLUETOOTH.md §4).
 *
 * Connect (autoConnect = false, LE transport) → discover services → find the CSC service and the
 * measurement characteristic → read CSC Feature (optional) → enable notifications (local
 * registration + CCCD write) → CONNECTED. Every GATT step goes through [GattOperationQueue].
 * Any failure or drop closes the GATT object and retries after [ReconnectPolicy] backoff until
 * [stop]. A device without the CSC service is reported UNSUPPORTED and not retried.
 *
 * Callers must only start a link while BLUETOOTH_CONNECT is granted (Android 12+); a revoked
 * permission surfaces as a SecurityException, which is treated as a failed attempt.
 */
@SuppressLint("MissingPermission")
internal class GattSensorLink(
    private val context: Context,
    private val adapter: BluetoothAdapter,
    private val address: String,
    private val scope: CoroutineScope,
    private val policy: ReconnectPolicy,
    private val monotonicClock: MonotonicClock,
    private val epochs: AtomicLong,
    private val captureLog: CscCaptureLog,
    private val onNotification: (SensorNotification) -> Unit,
) : SensorLink {

    private val _status = MutableStateFlow(SensorConnectionStatus(address, SensorConnectionState.DISCONNECTED))
    override val status: StateFlow<SensorConnectionStatus> = _status.asStateFlow()

    private var job: Job? = null

    @Volatile
    private var gatt: BluetoothGatt? = null

    private enum class Outcome { LOST_AFTER_CONNECTED, FAILED, UNSUPPORTED }

    override fun start() {
        if (job?.isActive == true) return
        job = scope.launch { runLoop() }
    }

    override fun stop() {
        job?.cancel()
        job = null
        closeGatt()
        _status.value = SensorConnectionStatus(address, SensorConnectionState.DISCONNECTED)
    }

    private suspend fun runLoop() {
        var attempt = 0
        while (true) { // ends by cancellation (stop) or UNSUPPORTED
            _status.value = SensorConnectionStatus(
                address,
                if (attempt == 0) SensorConnectionState.CONNECTING else SensorConnectionState.RECONNECTING,
                attempt = attempt,
            )
            val outcome = try {
                connectOnce()
            } finally {
                closeGatt()
            }
            when (outcome) {
                Outcome.UNSUPPORTED -> {
                    _status.value = SensorConnectionStatus(address, SensorConnectionState.UNSUPPORTED)
                    return
                }
                Outcome.LOST_AFTER_CONNECTED -> attempt = 1
                Outcome.FAILED -> attempt++
            }
            _status.value = SensorConnectionStatus(address, SensorConnectionState.RECONNECTING, attempt = attempt)
            delay(policy.delayMillis(attempt))
        }
    }

    private suspend fun connectOnce(): Outcome {
        val queue = GattOperationQueue(policy.operationTimeoutMillis)
        val connected = CompletableDeferred<Unit>()
        val disconnected = CompletableDeferred<Int>()
        val epoch = AtomicLong(0) // read on the Binder thread; 0 until notifications are enabled
        val callback = Callback(queue, connected, disconnected) { epoch.get() }

        val device: BluetoothDevice = try {
            adapter.getRemoteDevice(address)
        } catch (e: IllegalArgumentException) {
            return Outcome.UNSUPPORTED
        }
        val newGatt = try {
            // Deprecated only in API 37 in favour of connectGatt(BluetoothGattConnectionSettings, ...),
            // which does not exist below 37; this overload is the one that works on every supported version.
            @Suppress("DEPRECATION")
            device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        } catch (e: SecurityException) {
            null
        } ?: return Outcome.FAILED
        gatt = newGatt

        val linkUp = withTimeoutOrNull(policy.connectTimeoutMillis) {
            select {
                connected.onAwait { true }
                disconnected.onAwait { false }
            }
        } == true
        if (!linkUp) return Outcome.FAILED

        if (queue.execute("discover services") { newGatt.discoverServices() } is GattResult.Failure) return Outcome.FAILED
        val service = newGatt.getService(UUID.fromString(CscProtocol.SERVICE_UUID)) ?: return Outcome.UNSUPPORTED
        val measurement = service.getCharacteristic(UUID.fromString(CscProtocol.MEASUREMENT_UUID)) ?: return Outcome.UNSUPPORTED
        val cccd = measurement.getDescriptor(UUID.fromString(CscProtocol.CCCD_UUID)) ?: return Outcome.UNSUPPORTED

        // CSC Feature is mandatory in the spec, but a missing or failing read is tolerated: the
        // measurement flags still say what each notification contains.
        val features: CscFeatures? = service.getCharacteristic(UUID.fromString(CscProtocol.FEATURE_UUID))?.let { feature ->
            (queue.execute("read feature") { newGatt.readCharacteristic(feature) } as? GattResult.Success)
                ?.value?.let(CscDecoder::decodeFeature)
        }

        if (!newGatt.setCharacteristicNotification(measurement, true)) return Outcome.FAILED
        val enable = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        val written = queue.execute("enable notifications") { writeDescriptor(newGatt, cccd, enable) }
        if (written is GattResult.Failure) return Outcome.FAILED

        epoch.set(epochs.incrementAndGet())
        _status.value = SensorConnectionStatus(address, SensorConnectionState.CONNECTED, features)
        disconnected.await()
        return Outcome.LOST_AFTER_CONNECTED
    }

    @Suppress("DEPRECATION")
    private fun writeDescriptor(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, value: ByteArray): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeDescriptor(descriptor, value) == BluetoothStatusCodes.SUCCESS
        } else {
            descriptor.value = value
            gatt.writeDescriptor(descriptor)
        }

    private fun closeGatt() {
        val current = gatt ?: return
        gatt = null
        try {
            current.disconnect()
            current.close()
        } catch (_: SecurityException) {
            // Permission revoked: the system tears the connection down itself.
        }
    }

    private inner class Callback(
        private val queue: GattOperationQueue,
        private val connected: CompletableDeferred<Unit>,
        private val disconnected: CompletableDeferred<Int>,
        private val epoch: () -> Long,
    ) : BluetoothGattCallback() {

        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                connected.complete(Unit)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED || status != BluetoothGatt.GATT_SUCCESS) {
                // Includes the infamous status 133 (GATT_ERROR): close and retry with backoff.
                queue.failPending("disconnected (status $status)")
                disconnected.complete(status)
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) = queue.complete(result(status))

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int,
        ) = queue.complete(result(status, value))

        @Deprecated("Android 12 and lower")
        @Suppress("DEPRECATION")
        override fun onCharacteristicRead(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) queue.complete(result(status, characteristic.value))
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) =
            queue.complete(result(status))

        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, value: ByteArray) =
            deliver(characteristic, value)

        @Deprecated("Android 12 and lower")
        @Suppress("DEPRECATION")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) deliver(characteristic, characteristic.value ?: return)
        }

        private fun deliver(characteristic: BluetoothGattCharacteristic, value: ByteArray) {
            if (characteristic.uuid != MEASUREMENT) return
            val currentEpoch = epoch()
            if (currentEpoch == 0L) return // notifications before setup finished: no baseline owner yet
            val received = monotonicClock.elapsedRealtimeNanos()
            // Copy: on old Android versions the array belongs to the characteristic and is reused.
            val copy = value.copyOf()
            captureLog.log(address, received, copy)
            onNotification(SensorNotification(address, currentEpoch, copy, received))
        }

        private fun result(status: Int, value: ByteArray? = null): GattResult =
            if (status == BluetoothGatt.GATT_SUCCESS) GattResult.Success(value) else GattResult.Failure("GATT status $status")
    }

    private companion object {
        val MEASUREMENT: UUID = UUID.fromString(CscProtocol.MEASUREMENT_UUID)
    }
}
