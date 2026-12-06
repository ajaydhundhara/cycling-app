package com.velo.core.permissions

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat

/** What the app asks for before using Bluetooth sensors. */
enum class BluetoothPermissionPurpose {
    /** Connect to saved sensors (rides). */
    CONNECT,

    /** Find new sensors (scan) and connect to them. */
    SCAN_AND_CONNECT,
}

enum class BluetoothPermissionResult { GRANTED, DENIED, PERMANENTLY_DENIED }

/**
 * Runtime permissions for [purpose] on [sdkInt]. Android 12+: BLUETOOTH_SCAN / BLUETOOTH_CONNECT.
 * Android 11 and lower: connecting uses install-time permissions (nothing to request), scanning needs
 * fine location (the scan results themselves are never used for location).
 */
// The Android 12 permission names are compile-time constants, only requested behind the API check.
@SuppressLint("InlinedApi")
fun bluetoothPermissions(purpose: BluetoothPermissionPurpose, sdkInt: Int): Array<String> = when {
    sdkInt >= Build.VERSION_CODES.S -> when (purpose) {
        BluetoothPermissionPurpose.CONNECT -> arrayOf(Manifest.permission.BLUETOOTH_CONNECT)
        BluetoothPermissionPurpose.SCAN_AND_CONNECT ->
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    }
    purpose == BluetoothPermissionPurpose.SCAN_AND_CONNECT -> LOCATION_PERMISSIONS
    else -> emptyArray()
}

/** All requested permissions granted → GRANTED; otherwise the rationale flag distinguishes a permanent denial. */
fun classifyBluetoothPermissionResult(allGranted: Boolean, shouldShowRationale: Boolean): BluetoothPermissionResult = when {
    allGranted -> BluetoothPermissionResult.GRANTED
    shouldShowRationale -> BluetoothPermissionResult.DENIED
    else -> BluetoothPermissionResult.PERMANENTLY_DENIED
}

@Stable
class BluetoothPermissionRequest internal constructor(private val launch: () -> Unit) {
    /** Shows the system dialog, or reports GRANTED at once when nothing needs requesting. */
    fun request() = launch()
}

@Composable
fun rememberBluetoothPermissionRequest(
    purpose: BluetoothPermissionPurpose,
    onResult: (BluetoothPermissionResult) -> Unit,
): BluetoothPermissionRequest {
    val context = LocalContext.current
    val currentOnResult by rememberUpdatedState(onResult)
    val permissions = remember(purpose) { bluetoothPermissions(purpose, Build.VERSION.SDK_INT) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        val activity = context.findActivityOrNull()
        val rationale = activity != null && permissions.any { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
        currentOnResult(classifyBluetoothPermissionResult(permissions.all { grants[it] == true }, rationale))
    }
    return remember(launcher, permissions) {
        BluetoothPermissionRequest {
            if (permissions.isEmpty()) currentOnResult(BluetoothPermissionResult.GRANTED) else launcher.launch(permissions)
        }
    }
}

/**
 * Asks the system to turn Bluetooth on (needs BLUETOOTH_CONNECT on Android 12+). Falls back to the
 * Bluetooth settings screen if the request cannot be shown.
 */
@SuppressLint("MissingPermission") // only called once the connect permission is granted
fun Context.requestBluetoothEnable() {
    try {
        startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        openBluetoothSettings()
    }
}

fun Context.openBluetoothSettings() {
    startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private tailrec fun Context.findActivityOrNull(): Activity? = when (this) {
    is Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
}
