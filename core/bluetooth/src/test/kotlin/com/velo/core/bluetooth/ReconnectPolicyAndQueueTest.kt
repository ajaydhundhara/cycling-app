package com.velo.core.bluetooth

import android.Manifest
import com.velo.core.model.BluetoothAdapterState
import com.velo.core.model.BluetoothAvailability
import com.velo.domain.repository.sensor.ScanFailure
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReconnectPolicyAndQueueTest {

    @Test
    fun `backoff doubles and is capped`() {
        val p = ReconnectPolicy(initialDelayMillis = 1_000, maxDelayMillis = 30_000)
        assertEquals(listOf(1_000L, 2_000L, 4_000L, 8_000L, 16_000L, 30_000L, 30_000L), (1..7).map(p::delayMillis))
        assertEquals(30_000L, p.delayMillis(1_000))
    }

    @Test
    fun `operations run one at a time in order`() = runTest {
        val queue = GattOperationQueue(timeoutMillis = 5_000)
        val started = mutableListOf<String>()
        val first = async { queue.execute("first") { started += "first"; true } }
        val second = async { queue.execute("second") { started += "second"; true } }
        runCurrent()
        assertEquals("second must wait for first's callback", listOf("first"), started)
        queue.complete(GattResult.Success(byteArrayOf(1)))
        runCurrent()
        assertEquals(GattResult.Success(byteArrayOf(1)), first.await())
        assertEquals(listOf("first", "second"), started)
        queue.complete(GattResult.Success())
        assertEquals(GattResult.Success(), second.await())
    }

    @Test
    fun `refused start, timeout and security errors fail without hanging`() = runTest {
        val queue = GattOperationQueue(timeoutMillis = 5_000)
        assertTrue(queue.execute("refused") { false } is GattResult.Failure)
        assertTrue(queue.execute("denied") { throw SecurityException("no permission") } is GattResult.Failure)
        val slow = async { queue.execute("slow") { true } }
        advanceTimeBy(5_001)
        assertEquals(GattResult.Failure("slow timed out"), slow.await())
        // A late callback for the timed-out operation is ignored.
        queue.complete(GattResult.Success())
    }

    @Test
    fun `link loss fails the pending and every later operation`() = runTest {
        val queue = GattOperationQueue(timeoutMillis = 5_000)
        val pending = async { queue.execute("discover") { true } }
        runCurrent()
        queue.failPending("disconnected")
        assertTrue(pending.await() is GattResult.Failure)
        var startedAfterLoss = false
        assertTrue(queue.execute("read") { startedAfterLoss = true; true } is GattResult.Failure)
        assertFalse(startedAfterLoss)
    }

    @Test
    fun `permission rules per android version`() {
        val all = { _: String -> true }
        val none = { _: String -> false }
        assertEquals(BluetoothAvailability(BluetoothAdapterState.ON, true, true), bluetoothAvailability(31, BluetoothAdapterState.ON, all))
        assertEquals(BluetoothAvailability(BluetoothAdapterState.ON, false, false), bluetoothAvailability(36, BluetoothAdapterState.ON, none))
        val connectOnly = bluetoothAvailability(33, BluetoothAdapterState.ON) { it == Manifest.permission.BLUETOOTH_CONNECT }
        assertTrue(connectOnly.readyToConnect)
        assertFalse(connectOnly.readyToScan)
        // Android 11 and lower: connect is install-time, scan needs fine location.
        val legacy = bluetoothAvailability(30, BluetoothAdapterState.ON, none)
        assertTrue(legacy.readyToConnect)
        assertFalse(legacy.readyToScan)
        assertTrue(bluetoothAvailability(26, BluetoothAdapterState.ON) { it == Manifest.permission.ACCESS_FINE_LOCATION }.readyToScan)
        assertFalse(bluetoothAvailability(36, BluetoothAdapterState.OFF, all).readyToConnect)
    }

    @Test
    fun `scan error codes map to failures`() {
        assertEquals(ScanFailure.ALREADY_STARTED, scanFailure(1))
        assertEquals(ScanFailure.TOO_FREQUENT, scanFailure(6))
        assertEquals(ScanFailure.INTERNAL_ERROR, scanFailure(3))
    }
}
