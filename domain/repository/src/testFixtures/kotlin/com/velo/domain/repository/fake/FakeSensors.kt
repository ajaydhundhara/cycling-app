package com.velo.domain.repository.fake

import com.velo.core.model.BluetoothAdapterState
import com.velo.core.model.BluetoothAvailability
import com.velo.core.model.DiscoveredSensor
import com.velo.core.model.RideSensorSample
import com.velo.core.model.SensorConnectionState
import com.velo.core.model.SensorConnectionStatus
import com.velo.core.model.SensorDevice
import com.velo.domain.repository.SensorDeviceRepository
import com.velo.domain.repository.sensor.BluetoothAvailabilityProvider
import com.velo.domain.repository.sensor.SensorConnectionManager
import com.velo.domain.repository.sensor.SensorNotification
import com.velo.domain.repository.sensor.SensorScanException
import com.velo.domain.repository.sensor.SensorScanner
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import java.util.UUID

val READY_BLUETOOTH = BluetoothAvailability(BluetoothAdapterState.ON, canConnect = true, canScan = true)

class FakeBluetoothAvailabilityProvider(initial: BluetoothAvailability = READY_BLUETOOTH) : BluetoothAvailabilityProvider {
    val state = MutableStateFlow(initial)
    override val availability: StateFlow<BluetoothAvailability> = state.asStateFlow()
    var refreshCount = 0
        private set

    override fun refresh() {
        refreshCount++
    }
}

/** Scripted scanner: tests [emit] devices or [fail] while a scan is collected. */
class FakeSensorScanner : SensorScanner {
    private var channel = Channel<Result<DiscoveredSensor>>(Channel.UNLIMITED)
    var scanCount = 0
        private set
    var activeScans = 0
        private set

    override fun scan(): Flow<DiscoveredSensor> = flow {
        scanCount++
        activeScans++
        try {
            channel.receiveAsFlow().collect { emit(it.getOrThrow()) }
        } finally {
            activeScans--
        }
    }

    fun emit(sensor: DiscoveredSensor) = channel.trySend(Result.success(sensor))

    fun fail(exception: SensorScanException) {
        channel.trySend(Result.failure(exception))
        channel = Channel(Channel.UNLIMITED)
    }
}

/** Scripted connection manager: requests are recorded, states and notifications are pushed by tests. */
class FakeSensorConnectionManager : SensorConnectionManager {
    private val states = MutableStateFlow<Map<String, SensorConnectionStatus>>(emptyMap())
    private val requests = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    private val bus = MutableSharedFlow<SensorNotification>(extraBufferCapacity = 256)

    /** Addresses each client currently wants. */
    val requested: StateFlow<Map<String, Set<String>>> = requests.asStateFlow()
    val wanted: Set<String> get() = requests.value.values.flatten().toSet()

    /** When true, newly wanted devices become CONNECTED immediately. */
    var autoConnect = true

    override val connections: StateFlow<Map<String, SensorConnectionStatus>> = states.asStateFlow()

    override val notifications: Flow<SensorNotification> = bus

    override fun request(clientId: String, addresses: Set<String>) {
        requests.value = requests.value + (clientId to addresses)
        sync()
    }

    override fun release(clientId: String) {
        requests.value = requests.value - clientId
        sync()
    }

    fun setState(status: SensorConnectionStatus) {
        states.value = states.value + (status.address to status)
    }

    fun emit(notification: SensorNotification): Boolean = bus.tryEmit(notification)

    private fun sync() {
        val wantedNow = wanted
        states.value = wantedNow.associateWith { address ->
            states.value[address] ?: SensorConnectionStatus(
                address,
                if (autoConnect) SensorConnectionState.CONNECTED else SensorConnectionState.CONNECTING,
            )
        }
    }
}

/** In-memory [SensorDeviceRepository] with the same contract as the Room one. */
class FakeSensorDeviceRepository(initial: List<SensorDevice> = emptyList()) : SensorDeviceRepository {
    private val devices = MutableStateFlow(initial.associateBy { it.id })
    val samples = mutableListOf<RideSensorSample>()
    var failSampleWrites = false

    override fun observeDevices(): Flow<List<SensorDevice>> = devices.map { it.values.sortedBy { d -> d.displayName } }

    override suspend fun upsert(device: SensorDevice) {
        val clash = devices.value.values.any { it.deviceAddress == device.deviceAddress && it.id != device.id }
        require(!clash) { "A sensor with address ${device.deviceAddress} already exists" }
        devices.value = devices.value + (device.id to device)
    }

    override suspend fun delete(id: UUID) {
        devices.value = devices.value - id
    }

    override suspend fun addSamples(samples: List<RideSensorSample>) {
        check(!failSampleWrites) { "sample write failed" }
        this.samples += samples
    }

    override suspend fun getSamples(rideId: UUID): List<RideSensorSample> = samples.filter { it.rideId == rideId }
}
