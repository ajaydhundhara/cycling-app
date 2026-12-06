package com.velo.core.bluetooth

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.velo.core.model.BluetoothAdapterState
import com.velo.core.model.BluetoothAvailability
import com.velo.domain.repository.sensor.BluetoothAvailabilityProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bluetooth adapter + permission state. Adapter on/off arrives via ACTION_STATE_CHANGED (registered
 * for the app's lifetime: the tracking engine reads it synchronously). Permission changes have no
 * broadcast, so screens call [refresh] after a permission dialog and on resume.
 */
@Singleton
class AndroidBluetoothAvailability @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : BluetoothAvailabilityProvider {

    private val state = MutableStateFlow(read())
    override val availability: StateFlow<BluetoothAvailability> = state.asStateFlow()

    init {
        ContextCompat.registerReceiver(
            context,
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) = refresh()
            },
            IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    override fun refresh() {
        state.value = read()
    }

    private fun read(): BluetoothAvailability {
        val hasLe = context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        val adapterState = when {
            adapter == null || !hasLe -> BluetoothAdapterState.UNSUPPORTED
            isEnabled(adapter) -> BluetoothAdapterState.ON
            else -> BluetoothAdapterState.OFF
        }
        return bluetoothAvailability(
            sdkInt = Build.VERSION.SDK_INT,
            adapter = adapterState,
            granted = { permission -> ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED },
        )
    }

    private fun isEnabled(adapter: BluetoothAdapter): Boolean = try {
        adapter.isEnabled
    } catch (_: SecurityException) {
        false
    }
}

/**
 * Pure permission rules: Android 12+ needs BLUETOOTH_CONNECT to connect and BLUETOOTH_SCAN to scan;
 * Android 11 and lower use install-time permissions, but scanning needs fine location.
 */
fun bluetoothAvailability(
    sdkInt: Int,
    adapter: BluetoothAdapterState,
    granted: (String) -> Boolean,
): BluetoothAvailability = if (sdkInt >= Build.VERSION_CODES.S) {
    BluetoothAvailability(adapter, granted(Manifest.permission.BLUETOOTH_CONNECT), granted(Manifest.permission.BLUETOOTH_SCAN))
} else {
    BluetoothAvailability(adapter, canConnect = true, canScan = granted(Manifest.permission.ACCESS_FINE_LOCATION))
}
