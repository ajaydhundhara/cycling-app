package com.velo.core.bluetooth.di

import android.bluetooth.BluetoothManager
import android.content.Context
import com.velo.core.bluetooth.AndroidBluetoothAvailability
import com.velo.core.bluetooth.AndroidSensorConnectionManager
import com.velo.core.bluetooth.AndroidSensorScanner
import com.velo.core.bluetooth.CscCaptureLog
import com.velo.core.bluetooth.GattSensorLink
import com.velo.core.bluetooth.ReconnectPolicy
import com.velo.core.bluetooth.SensorLink
import com.velo.core.bluetooth.SensorLinkFactory
import com.velo.core.common.ApplicationScope
import com.velo.core.model.SensorConnectionState
import com.velo.core.model.SensorConnectionStatus
import com.velo.domain.repository.MonotonicClock
import com.velo.domain.repository.sensor.BluetoothAvailabilityProvider
import com.velo.domain.repository.sensor.SensorConnectionManager
import com.velo.domain.repository.sensor.SensorScanner
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class BluetoothModule {
    @Binds
    abstract fun bindAvailability(impl: AndroidBluetoothAvailability): BluetoothAvailabilityProvider

    @Binds
    abstract fun bindScanner(impl: AndroidSensorScanner): SensorScanner

    @Binds
    abstract fun bindConnectionManager(impl: AndroidSensorConnectionManager): SensorConnectionManager

    companion object {
        @Provides
        @Singleton
        fun provideLinkFactory(
            @ApplicationContext context: Context,
            @ApplicationScope scope: CoroutineScope,
            monotonicClock: MonotonicClock,
            captureLog: CscCaptureLog,
        ): SensorLinkFactory {
            val epochs = AtomicLong(0)
            val policy = ReconnectPolicy()
            return SensorLinkFactory { address, onNotification ->
                val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
                if (adapter == null) {
                    UnsupportedLink(address)
                } else {
                    GattSensorLink(context, adapter, address, scope, policy, monotonicClock, epochs, captureLog, onNotification)
                }
            }
        }
    }
}

/** Device without a Bluetooth adapter: nothing can ever connect. */
private class UnsupportedLink(address: String) : SensorLink {
    override val status: StateFlow<SensorConnectionStatus> =
        MutableStateFlow(SensorConnectionStatus(address, SensorConnectionState.UNSUPPORTED))

    override fun start() = Unit
    override fun stop() = Unit
}
