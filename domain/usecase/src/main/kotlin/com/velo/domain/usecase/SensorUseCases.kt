package com.velo.domain.usecase

import com.velo.core.model.BicycleSettings
import com.velo.core.model.BluetoothAvailability
import com.velo.core.model.CscFeatures
import com.velo.core.model.DiscoveredSensor
import com.velo.core.model.SensorConnectionStatus
import com.velo.core.model.SensorDevice
import com.velo.domain.calculation.csc.CrankRevolutionProcessor
import com.velo.domain.calculation.csc.CscDecodeResult
import com.velo.domain.calculation.csc.CscDecoder
import com.velo.domain.calculation.csc.CscProtocol
import com.velo.domain.calculation.csc.WheelRevolutionProcessor
import com.velo.domain.repository.BicycleSettingsRepository
import com.velo.domain.repository.SensorDeviceRepository
import com.velo.domain.repository.sensor.BluetoothAvailabilityProvider
import com.velo.domain.repository.sensor.SensorConnectionManager
import com.velo.domain.repository.sensor.SensorScanner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.runningFold
import java.time.Clock
import java.util.UUID
import javax.inject.Inject
import kotlin.math.roundToInt

class ObserveBluetoothAvailabilityUseCase @Inject constructor(private val provider: BluetoothAvailabilityProvider) {
    operator fun invoke(): Flow<BluetoothAvailability> = provider.availability
}

/** Re-checks Bluetooth permissions; call after a permission dialog or when a screen resumes. */
class RefreshBluetoothAvailabilityUseCase @Inject constructor(private val provider: BluetoothAvailabilityProvider) {
    operator fun invoke() = provider.refresh()
}

/** Scans while collected; emits the devices found so far, strongest signal first, one entry per address. */
class ScanForSensorsUseCase @Inject constructor(private val scanner: SensorScanner) {
    operator fun invoke(): Flow<List<DiscoveredSensor>> = scanner.scan()
        .runningFold(emptyMap<String, DiscoveredSensor>()) { found, sensor ->
            // Keep a name once seen: not every advertisement packet carries it.
            found + (sensor.address to sensor.copy(name = sensor.name ?: found[sensor.address]?.name))
        }
        .map { found -> found.values.sortedByDescending { it.rssi } }
}

/** A saved sensor and, while some client keeps it connected, its live connection status. */
data class SavedSensor(val device: SensorDevice, val connection: SensorConnectionStatus?)

class ObserveSavedSensorsUseCase @Inject constructor(
    private val repository: SensorDeviceRepository,
    private val connections: SensorConnectionManager,
) {
    operator fun invoke(): Flow<List<SavedSensor>> =
        combine(repository.observeDevices(), connections.connections) { devices, states ->
            devices.filter { it.sensorType.isCyclingSpeedCadence }
                .map { SavedSensor(it, states[it.deviceAddress]) }
        }.distinctUntilChanged()
}

sealed interface SaveSensorResult {
    data class Saved(val device: SensorDevice) : SaveSensorResult

    /** The sensor reported neither wheel nor crank data in its CSC Feature characteristic. */
    data object NoCscCapability : SaveSensorResult
    data class Failed(val reason: String) : SaveSensorResult
}

/**
 * Saves a sensor whose capabilities were read from the device itself (never guessed). Saving an
 * address that is already known updates that entry instead of creating a duplicate.
 */
class SaveSensorUseCase @Inject constructor(
    private val repository: SensorDeviceRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(address: String, name: String, features: CscFeatures): SaveSensorResult {
        val type = features.sensorType ?: return SaveSensorResult.NoCscCapability
        val existing = repository.observeDevices().first().firstOrNull { it.deviceAddress == address }
        val device = SensorDevice(
            id = existing?.id ?: UUID.randomUUID(),
            displayName = name.trim().ifEmpty { defaultSensorName(address) },
            deviceAddress = address,
            sensorType = type,
            serviceUuid = CscProtocol.SERVICE_UUID,
            isPaired = true,
            lastConnectedAt = clock.instant(),
        )
        return try {
            repository.upsert(device)
            SaveSensorResult.Saved(device)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            SaveSensorResult.Failed(e.message ?: e::class.simpleName.orEmpty())
        }
    }
}

/** Name used when a sensor does not advertise one: "Sensor AB:CD" from the address tail. */
fun defaultSensorName(address: String): String = "Sensor ${address.takeLast(5)}"

class ForgetSensorUseCase @Inject constructor(private val repository: SensorDeviceRepository) {
    /** Removes the sensor. Samples already recorded keep their values (their sensor link is cleared). */
    suspend operator fun invoke(id: UUID) = repository.delete(id)
}

/** Live values from one sensor for the sensor screen (not recorded anywhere). */
data class SensorPreview(
    val status: SensorConnectionStatus?,
    val speedMps: Double?,
    val cadenceRpm: Int?,
    val notificationCount: Int,
)

/**
 * Keeps [address] connected while collected and decodes its notifications with the same
 * processors as the tracking engine, so the rider can check a sensor before a ride.
 */
class PreviewSensorUseCase @Inject constructor(
    private val connections: SensorConnectionManager,
    private val bicycleSettings: BicycleSettingsRepository,
) {
    operator fun invoke(address: String): Flow<SensorPreview> = flow {
        val client = "preview:$address"
        val circumference = bicycleSettings.settings.first().wheelCircumferenceMm / 1000.0
        val wheel = WheelRevolutionProcessor()
        val crank = CrankRevolutionProcessor()
        var epoch = Long.MIN_VALUE
        var speed: Double? = null
        var cadence: Int? = null
        var count = 0
        connections.request(client, setOf(address))
        try {
            val values = connections.notifications
                .filter { it.address == address }
                .map { n ->
                    if (n.connectionEpoch != epoch) {
                        wheel.reset()
                        crank.reset()
                        epoch = n.connectionEpoch
                    }
                    val decoded = CscDecoder.decodeMeasurement(n.value)
                    if (decoded is CscDecodeResult.Success) {
                        count++
                        decoded.measurement.wheel?.let {
                            wheel.onData(it, n.receivedAtNanos, circumference)
                            speed = wheel.speedAt(n.receivedAtNanos)
                        }
                        decoded.measurement.crank?.let {
                            crank.onData(it, n.receivedAtNanos)
                            cadence = crank.cadenceAt(n.receivedAtNanos)?.roundToInt()
                        }
                    }
                    Unit
                }
                .onStart { emit(Unit) }
            emitAll(
                combine(connections.connections.map { it[address] }.distinctUntilChanged(), values) { status, _ ->
                    SensorPreview(status, speed, cadence, count)
                },
            )
        } finally {
            connections.release(client)
        }
    }
}

sealed interface UpdateWheelCircumferenceResult {
    data object Saved : UpdateWheelCircumferenceResult
    data object OutOfRange : UpdateWheelCircumferenceResult
}

/** Validates and saves the wheel circumference used for sensor speed and distance (applies to the next ride). */
class UpdateWheelCircumferenceUseCase @Inject constructor(
    private val repository: BicycleSettingsRepository,
    private val clock: Clock,
) {
    suspend operator fun invoke(circumferenceMm: Int): UpdateWheelCircumferenceResult {
        if (circumferenceMm !in BicycleSettings.MIN_WHEEL_CIRCUMFERENCE_MM..BicycleSettings.MAX_WHEEL_CIRCUMFERENCE_MM) {
            return UpdateWheelCircumferenceResult.OutOfRange
        }
        val current = repository.settings.first()
        repository.update(current.copy(wheelCircumferenceMm = circumferenceMm, updatedAt = clock.instant()))
        return UpdateWheelCircumferenceResult.Saved
    }
}
