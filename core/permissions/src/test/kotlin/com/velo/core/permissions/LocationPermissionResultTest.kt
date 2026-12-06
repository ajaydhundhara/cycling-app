package com.velo.core.permissions

import org.junit.Assert.assertEquals
import org.junit.Test

class LocationPermissionResultTest {
    @Test
    fun `fine granted is precise regardless of other flags`() {
        assertEquals(LocationPermissionResult.PRECISE, classifyLocationPermissionResult(true, true, false))
        assertEquals(LocationPermissionResult.PRECISE, classifyLocationPermissionResult(true, false, true))
    }

    @Test
    fun `coarse only is approximate`() {
        assertEquals(LocationPermissionResult.APPROXIMATE, classifyLocationPermissionResult(false, true, true))
        assertEquals(LocationPermissionResult.APPROXIMATE, classifyLocationPermissionResult(false, true, false))
    }

    @Test
    fun `denial with rationale can be asked again`() {
        assertEquals(LocationPermissionResult.DENIED, classifyLocationPermissionResult(false, false, true))
    }

    @Test
    fun `denial without rationale is permanent`() {
        assertEquals(LocationPermissionResult.PERMANENTLY_DENIED, classifyLocationPermissionResult(false, false, false))
    }

    @Test
    fun `only foreground permissions are requested`() {
        assertEquals(
            setOf("android.permission.ACCESS_FINE_LOCATION", "android.permission.ACCESS_COARSE_LOCATION"),
            LOCATION_PERMISSIONS.toSet(),
        )
    }
}

class NotificationPermissionTest {
    @Test
    fun `asked only on android 13 and later when not granted`() {
        assertEquals(false, needsNotificationPermission(32, granted = false))
        assertEquals(true, needsNotificationPermission(33, granted = false))
        assertEquals(false, needsNotificationPermission(33, granted = true))
        assertEquals(true, needsNotificationPermission(36, granted = false))
    }
}
