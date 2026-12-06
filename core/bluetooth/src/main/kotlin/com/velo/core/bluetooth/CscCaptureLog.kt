package com.velo.core.bluetooth

import android.util.Log
import com.velo.domain.calculation.csc.HexBytes
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Optional raw-notification capture for building real-sensor test fixtures (docs/BLUETOOTH.md §8).
 *
 * Off by default. Enable on a debug device with `adb shell setprop log.tag.VeloCsc DEBUG`, ride,
 * then `adb logcat -s VeloCsc`. Each line is `<address> <received_ms> <hex>`, which maps directly to
 * the fixture format. Nothing is written to storage and nothing leaves the device.
 */
@Singleton
class CscCaptureLog @Inject constructor() {
    fun log(address: String, receivedNanos: Long, value: ByteArray) {
        if (!Log.isLoggable(TAG, Log.DEBUG)) return
        Log.d(TAG, "$address ${receivedNanos / 1_000_000} ${HexBytes.format(value)}")
    }

    companion object {
        const val TAG = "VeloCsc"
    }
}
