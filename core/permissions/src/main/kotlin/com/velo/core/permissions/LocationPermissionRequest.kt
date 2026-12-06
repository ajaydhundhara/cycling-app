package com.velo.core.permissions

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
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

/** Outcome of a foreground location permission request. Background location is never requested. */
enum class LocationPermissionResult {
    PRECISE,

    /** Only approximate location: not enough for tracking, the user must allow precise location. */
    APPROXIMATE,

    /** Denied, but the system will show the dialog again. */
    DENIED,

    /** Denied and the system will not show the dialog again; only app settings can grant it. */
    PERMANENTLY_DENIED,
}

/** Requests fine + coarse location, as Android 12+ requires both together. */
val LOCATION_PERMISSIONS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

/**
 * Classifies a request result. After a denial, Android reports "should show rationale" = false only
 * when it will no longer show the dialog, so that combination means permanently denied.
 */
fun classifyLocationPermissionResult(
    fineGranted: Boolean,
    coarseGranted: Boolean,
    shouldShowRationale: Boolean,
): LocationPermissionResult = when {
    fineGranted -> LocationPermissionResult.PRECISE
    coarseGranted -> LocationPermissionResult.APPROXIMATE
    shouldShowRationale -> LocationPermissionResult.DENIED
    else -> LocationPermissionResult.PERMANENTLY_DENIED
}

@Stable
class LocationPermissionRequest internal constructor(private val launch: () -> Unit) {
    fun request() = launch()
}

/**
 * Remembers a launcher for the location permission dialog. [onResult] receives the classified outcome.
 */
@Composable
fun rememberLocationPermissionRequest(onResult: (LocationPermissionResult) -> Unit): LocationPermissionRequest {
    val context = LocalContext.current
    val currentOnResult by rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        val activity = context.findActivity()
        val rationale = activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACCESS_FINE_LOCATION)
        currentOnResult(
            classifyLocationPermissionResult(
                fineGranted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true,
                coarseGranted = grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true,
                shouldShowRationale = rationale,
            ),
        )
    }
    return remember(launcher) { LocationPermissionRequest { launcher.launch(LOCATION_PERMISSIONS) } }
}

/** Opens this app's system settings page (for permanently denied permissions). */
fun Context.openAppSettings() {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

/** Opens the system location switch. */
fun Context.openLocationSettings() {
    startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
