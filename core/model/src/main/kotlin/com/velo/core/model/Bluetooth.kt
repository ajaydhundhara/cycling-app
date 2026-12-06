package com.velo.core.model

/** Capabilities a CSC sensor reports in its CSC Feature characteristic (0x2A5C). */
data class CscFeatures(
    val wheelRevolutionData: Boolean,
    val crankRevolutionData: Boolean,
    val multipleSensorLocations: Boolean = false,
) {
    /** The stored sensor type for these capabilities, or null if the sensor reports neither. */
    val sensorType: SensorType?
        get() = when {
            wheelRevolutionData && crankRevolutionData -> SensorType.SPEED_AND_CADENCE
            wheelRevolutionData -> SensorType.SPEED
            crankRevolutionData -> SensorType.CADENCE
            else -> null
        }
}

enum class BluetoothAdapterState {
    /** The device has no Bluetooth Low Energy. */
    UNSUPPORTED,
    OFF,
    ON,
}

/**
 * What the app may do with Bluetooth right now.
 *
 * Android 12+: connecting needs BLUETOOTH_CONNECT, scanning BLUETOOTH_SCAN. Android 11 and lower:
 * both use install-time permissions, but scanning also needs location permission.
 */
data class BluetoothAvailability(
    val adapter: BluetoothAdapterState,
    val canConnect: Boolean,
    val canScan: Boolean,
) {
    val readyToConnect: Boolean get() = adapter == BluetoothAdapterState.ON && canConnect
    val readyToScan: Boolean get() = adapter == BluetoothAdapterState.ON && canScan
}

/** Connection lifecycle of one sensor, as managed by the sensor connection manager. */
enum class SensorConnectionState {
    DISCONNECTED,
    CONNECTING,

    /** Connected, CSC service found and notifications enabled. */
    CONNECTED,

    /** The link dropped (or an attempt failed); retrying with backoff. */
    RECONNECTING,

    /** Waiting because Bluetooth is off or permission is missing; resumes when that changes. */
    WAITING_FOR_BLUETOOTH,

    /** The device connected but has no CSC service or measurement characteristic. Not retried. */
    UNSUPPORTED,
}

data class SensorConnectionStatus(
    val address: String,
    val state: SensorConnectionState,
    /** Read from the CSC Feature characteristic once connected (null if not read yet or absent). */
    val features: CscFeatures? = null,
    /** Number of consecutive failed attempts while [SensorConnectionState.RECONNECTING]. */
    val attempt: Int = 0,
)

/** A device seen while scanning for the CSC service. */
data class DiscoveredSensor(
    val address: String,
    /** Advertised name; null when the device does not advertise one. */
    val name: String?,
    val rssi: Int,
)

/** Sensor status as seen by the tracking engine (summary over the ride's sensors). */
enum class SensorSignal {
    /** The ride does not use sensors, or tracking is not active. */
    OFF,

    /** Bluetooth is off or permission is missing. */
    BLUETOOTH_UNAVAILABLE,
    CONNECTING,

    /** A sensor link dropped and is being re-established. */
    RECONNECTING,

    /** Connected, but no valid measurement for longer than the live timeout. */
    NO_DATA,

    /** Valid measurements are arriving. */
    RECEIVING,
}
