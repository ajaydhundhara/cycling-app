package com.velo.core.location

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.velo.core.model.LocationAvailability
import com.velo.core.model.LocationPermission
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads location permission and the system location switch.
 *
 * Location-switch changes arrive via [LocationManager.PROVIDERS_CHANGED_ACTION] while [availability] is
 * collected. Permission changes have no broadcast, so callers re-check with [refresh] (e.g. after a
 * permission dialog or when a screen resumes).
 */
@Singleton
class AndroidLocationAvailability @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val state = MutableStateFlow(read())

    val availability: Flow<LocationAvailability> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = refresh()
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(LocationManager.PROVIDERS_CHANGED_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        refresh()
        launch { state.collect { send(it) } }
        awaitClose { context.unregisterReceiver(receiver) }
    }.distinctUntilChanged()

    val current: LocationAvailability get() = read().also { state.value = it }

    fun refresh() {
        state.value = read()
    }

    private fun read(): LocationAvailability {
        val permission = when {
            granted(Manifest.permission.ACCESS_FINE_LOCATION) -> LocationPermission.PRECISE
            granted(Manifest.permission.ACCESS_COARSE_LOCATION) -> LocationPermission.APPROXIMATE
            else -> LocationPermission.DENIED
        }
        val manager = context.getSystemService(LocationManager::class.java)
        val enabled = manager != null && LocationManagerCompat.isLocationEnabled(manager)
        return LocationAvailability(permission, enabled)
    }

    private fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
