package com.velo.core.permissions

import android.Manifest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class BluetoothPermissionTest {
    @Test
    fun `android 12 and later request the nearby devices permissions`() {
        assertArrayEquals(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), bluetoothPermissions(BluetoothPermissionPurpose.CONNECT, 31))
        assertArrayEquals(
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT),
            bluetoothPermissions(BluetoothPermissionPurpose.SCAN_AND_CONNECT, 36),
        )
    }

    @Test
    fun `android 11 and lower need location only for scanning`() {
        assertEquals(0, bluetoothPermissions(BluetoothPermissionPurpose.CONNECT, 30).size)
        assertArrayEquals(LOCATION_PERMISSIONS, bluetoothPermissions(BluetoothPermissionPurpose.SCAN_AND_CONNECT, 26))
    }

    @Test
    fun `results are classified`() {
        assertEquals(BluetoothPermissionResult.GRANTED, classifyBluetoothPermissionResult(true, false))
        assertEquals(BluetoothPermissionResult.DENIED, classifyBluetoothPermissionResult(false, true))
        assertEquals(BluetoothPermissionResult.PERMANENTLY_DENIED, classifyBluetoothPermissionResult(false, false))
    }
}
