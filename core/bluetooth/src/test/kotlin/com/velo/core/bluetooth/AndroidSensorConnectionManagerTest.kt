package com.velo.core.bluetooth

import com.velo.core.model.BluetoothAdapterState
import com.velo.core.model.BluetoothAvailability
import com.velo.core.model.SensorConnectionState
import com.velo.core.model.SensorConnectionStatus
import com.velo.domain.repository.fake.FakeBluetoothAvailabilityProvider
import com.velo.domain.repository.sensor.SensorNotification
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AndroidSensorConnectionManagerTest {

    private class FakeLink(val address: String, val deliver: (SensorNotification) -> Unit) : SensorLink {
        override val status = MutableStateFlow(SensorConnectionStatus(address, SensorConnectionState.DISCONNECTED))
        var running = false
        var starts = 0

        override fun start() {
            running = true
            starts++
            status.value = SensorConnectionStatus(address, SensorConnectionState.CONNECTING)
        }

        override fun stop() {
            running = false
            status.value = SensorConnectionStatus(address, SensorConnectionState.DISCONNECTED)
        }
    }

    private val created = mutableListOf<FakeLink>()
    private val factory = SensorLinkFactory { address, deliver -> FakeLink(address, deliver).also { created += it } }
    private val bluetooth = FakeBluetoothAvailabilityProvider()

    private fun link(address: String) = created.last { it.address == address }

    private fun StateFlow<Map<String, SensorConnectionStatus>>.state(address: String) = value[address]?.state

    @Test
    fun `clients share links and a device stays until its last client releases it`() = runTest {
        val manager = AndroidSensorConnectionManager(factory, bluetooth, backgroundScope)
        manager.request("ride", setOf("A", "B"))
        manager.request("preview", setOf("B", "C"))
        runCurrent()
        assertEquals(setOf("A", "B", "C"), created.map { it.address }.toSet())
        assertEquals("one link per device", 3, created.size)

        link("B").status.value = SensorConnectionStatus("B", SensorConnectionState.CONNECTED)
        runCurrent()
        assertEquals(SensorConnectionState.CONNECTED, manager.connections.state("B"))

        manager.release("preview")
        runCurrent()
        assertTrue(link("B").running)
        assertFalse(link("C").running)
        assertEquals(setOf("A", "B"), manager.connections.value.keys)

        manager.release("ride")
        runCurrent()
        assertTrue(created.none { it.running })
        assertTrue(manager.connections.value.isEmpty())
    }

    @Test
    fun `bluetooth off pauses links and turning it on restarts them`() = runTest {
        val manager = AndroidSensorConnectionManager(factory, bluetooth, backgroundScope)
        manager.request("ride", setOf("A"))
        runCurrent()
        assertTrue(link("A").running)

        bluetooth.state.value = BluetoothAvailability(BluetoothAdapterState.OFF, canConnect = true, canScan = true)
        runCurrent()
        assertFalse(link("A").running)
        assertEquals(SensorConnectionState.WAITING_FOR_BLUETOOTH, manager.connections.state("A"))

        bluetooth.state.value = BluetoothAvailability(BluetoothAdapterState.ON, canConnect = true, canScan = true)
        runCurrent()
        assertTrue(link("A").running)
        assertEquals(SensorConnectionState.CONNECTING, manager.connections.state("A"))
    }

    @Test
    fun `missing connect permission keeps devices waiting`() = runTest {
        bluetooth.state.value = BluetoothAvailability(BluetoothAdapterState.ON, canConnect = false, canScan = false)
        val manager = AndroidSensorConnectionManager(factory, bluetooth, backgroundScope)
        manager.request("ride", setOf("A"))
        runCurrent()
        assertTrue(created.isEmpty())
        assertEquals(SensorConnectionState.WAITING_FOR_BLUETOOTH, manager.connections.state("A"))
    }

    @Test
    fun `notifications from links are forwarded`() = runTest {
        val manager = AndroidSensorConnectionManager(factory, bluetooth, backgroundScope)
        val received = mutableListOf<SensorNotification>()
        backgroundScope.launch { manager.notifications.collect { received += it } }
        manager.request("ride", setOf("A"))
        runCurrent()
        val n = SensorNotification("A", 1, byteArrayOf(0x01, 0, 0, 0, 0, 0, 0), 42)
        link("A").deliver(n)
        runCurrent()
        assertEquals(listOf(n), received)
    }
}
