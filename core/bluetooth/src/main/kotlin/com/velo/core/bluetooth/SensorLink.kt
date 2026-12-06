package com.velo.core.bluetooth

import com.velo.core.model.SensorConnectionStatus
import com.velo.domain.repository.sensor.SensorNotification
import kotlinx.coroutines.flow.StateFlow

/** One managed connection to a sensor, kept alive (with reconnects) between [start] and [stop]. */
interface SensorLink {
    val status: StateFlow<SensorConnectionStatus>
    fun start()
    fun stop()
}

fun interface SensorLinkFactory {
    fun create(address: String, onNotification: (SensorNotification) -> Unit): SensorLink
}
