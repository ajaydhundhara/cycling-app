package com.velo.core.permissions

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/** Whether the notification permission dialog must be shown first (Android 13+ and not granted). */
fun needsNotificationPermission(sdkInt: Int, granted: Boolean): Boolean =
    sdkInt >= Build.VERSION_CODES.TIRAMISU && !granted

@Stable
class NotificationPermissionRequest internal constructor(private val run: () -> Unit) {
    /** Asks for the permission if needed, then reports the outcome; reports `true` at once when not needed. */
    fun requestIfNeeded() = run()
}

/**
 * The ride notification needs POST_NOTIFICATIONS on Android 13+. Recording does not depend on it:
 * callers continue whatever [onResult] says, the notification is simply hidden when denied.
 */
// POST_NOTIFICATIONS is a compile-time string constant, only requested behind the API 33 check.
@SuppressLint("InlinedApi")
@Composable
fun rememberNotificationPermissionRequest(onResult: (granted: Boolean) -> Unit): NotificationPermissionRequest {
    val context = LocalContext.current
    val currentOnResult by rememberUpdatedState(onResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { currentOnResult(it) }
    return remember(launcher, context) {
        NotificationPermissionRequest {
            val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            if (needsNotificationPermission(Build.VERSION.SDK_INT, granted)) {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                currentOnResult(true)
            }
        }
    }
}
