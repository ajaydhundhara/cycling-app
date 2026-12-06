package com.velo.core.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid
import com.velo.core.model.BluetoothAdapterState
import com.velo.core.model.DiscoveredSensor
import com.velo.domain.calculation.csc.CscProtocol
import com.velo.domain.repository.sensor.BluetoothAvailabilityProvider
import com.velo.domain.repository.sensor.ScanFailure
import com.velo.domain.repository.sensor.SensorScanException
import com.velo.domain.repository.sensor.SensorScanner
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * BLE scan filtered on the CSC service UUID, so only speed/cadence sensors are reported. Low-latency
 * mode is used because scans only run while the sensor screen is open and the user is waiting.
 */
@Singleton
class AndroidSensorScanner @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val bluetooth: BluetoothAvailabilityProvider,
) : SensorScanner {

    @SuppressLint("MissingPermission") // checked via BluetoothAvailability; SecurityException handled below
    override fun scan(): Flow<DiscoveredSensor> = callbackFlow {
        val availability = bluetooth.availability.value
        if (availability.adapter != BluetoothAdapterState.ON) throw SensorScanException(ScanFailure.BLUETOOTH_UNAVAILABLE)
        if (!availability.canScan) throw SensorScanException(ScanFailure.PERMISSION_MISSING)
        val scanner = context.getSystemService(BluetoothManager::class.java)?.adapter?.bluetoothLeScanner
            ?: throw SensorScanException(ScanFailure.BLUETOOTH_UNAVAILABLE)

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                trySend(result.toDiscovered())
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach { trySend(it.toDiscovered()) }
            }

            override fun onScanFailed(errorCode: Int) {
                close(SensorScanException(scanFailure(errorCode), "scan failed with code $errorCode"))
            }
        }
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid.fromString(CscProtocol.SERVICE_UUID)).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        try {
            scanner.startScan(listOf(filter), settings, callback)
        } catch (e: SecurityException) {
            throw SensorScanException(ScanFailure.PERMISSION_MISSING, e.message)
        }
        awaitClose {
            try {
                scanner.stopScan(callback)
            } catch (_: Exception) {
                // Bluetooth turned off or permission revoked: the scan is already gone.
            }
        }
    }

    // scanRecord.deviceName needs no BLUETOOTH_CONNECT (unlike BluetoothDevice.getName()).
    private fun ScanResult.toDiscovered() = DiscoveredSensor(device.address, scanRecord?.deviceName, rssi)
}

internal fun scanFailure(errorCode: Int): ScanFailure = when (errorCode) {
    ScanCallback.SCAN_FAILED_ALREADY_STARTED -> ScanFailure.ALREADY_STARTED
    // SCAN_FAILED_SCANNING_TOO_FREQUENTLY (API 33 constant value 6): Android throttles 5 starts per 30 s.
    6 -> ScanFailure.TOO_FREQUENT
    else -> ScanFailure.INTERNAL_ERROR
}
