package com.velo.core.bluetooth

import com.velo.core.common.ApplicationScope
import com.velo.core.model.SensorConnectionState
import com.velo.core.model.SensorConnectionStatus
import com.velo.domain.repository.sensor.BluetoothAvailabilityProvider
import com.velo.domain.repository.sensor.SensorConnectionManager
import com.velo.domain.repository.sensor.SensorNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reference-counted sensor connections (see [SensorConnectionManager]).
 *
 * The set of wanted addresses is the union over all clients. While Bluetooth is off or the connect
 * permission is missing, every wanted device is WAITING_FOR_BLUETOOTH and no link runs; when it
 * becomes available again the links start immediately (no backoff wait).
 */
@Singleton
class AndroidSensorConnectionManager @Inject constructor(
    private val linkFactory: SensorLinkFactory,
    private val bluetooth: BluetoothAvailabilityProvider,
    @ApplicationScope private val scope: CoroutineScope,
) : SensorConnectionManager {

    private val lock = Any()
    private val clients = mutableMapOf<String, Set<String>>()
    private val links = mutableMapOf<String, Pair<SensorLink, Job>>()

    private val _connections = MutableStateFlow<Map<String, SensorConnectionStatus>>(emptyMap())
    override val connections: StateFlow<Map<String, SensorConnectionStatus>> = _connections.asStateFlow()

    // Notifications are frequent and small; a slow collector loses the oldest, never blocks the Binder thread.
    private val _notifications = MutableSharedFlow<SensorNotification>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val notifications: Flow<SensorNotification> = _notifications.asSharedFlow()

    init {
        scope.launch {
            bluetooth.availability.distinctUntilChangedBy { it.readyToConnect }.collect { reconcile() }
        }
    }

    override fun request(clientId: String, addresses: Set<String>) {
        synchronized(lock) {
            if (addresses.isEmpty()) clients.remove(clientId) else clients[clientId] = addresses
        }
        reconcile()
    }

    override fun release(clientId: String) {
        synchronized(lock) { clients.remove(clientId) }
        reconcile()
    }

    private fun reconcile() = synchronized(lock) {
        val wanted = clients.values.flatten().toSet()
        val ready = bluetooth.availability.value.readyToConnect
        val keep = if (ready) wanted else emptySet()

        (links.keys - keep).forEach { address ->
            links.remove(address)?.let { (link, job) ->
                job.cancel()
                link.stop()
            }
        }
        (keep - links.keys).forEach { address ->
            val link = linkFactory.create(address) { _notifications.tryEmit(it) }
            val job = scope.launch {
                link.status.collect { status -> publish(address, status) }
            }
            links[address] = link to job
            link.start()
        }

        _connections.value = wanted.associateWith { address ->
            if (!ready) {
                SensorConnectionStatus(address, SensorConnectionState.WAITING_FOR_BLUETOOTH)
            } else {
                links[address]?.first?.status?.value ?: SensorConnectionStatus(address, SensorConnectionState.CONNECTING)
            }
        }
    }

    private fun publish(address: String, status: SensorConnectionStatus) = synchronized(lock) {
        if (links.containsKey(address)) _connections.value = _connections.value + (address to status)
    }
}
