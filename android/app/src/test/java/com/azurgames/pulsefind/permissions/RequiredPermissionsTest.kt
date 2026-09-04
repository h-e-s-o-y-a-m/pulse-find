package com.azurgames.pulsefind.permissions

import android.Manifest
import android.os.Build
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RequiredPermissionsTest {

    @Test
    fun `location permissions are required on every supported SDK`() {
        for (sdk in listOf(26, 29, 30, 31, 33, 35)) {
            val list = RequiredPermissions.listFor(sdk).toList()
            assertTrue("SDK $sdk should request fine location", list.contains(Manifest.permission.ACCESS_FINE_LOCATION))
            assertTrue("SDK $sdk should request coarse location", list.contains(Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    @Test
    fun `bluetooth scan and connect are only requested from API 31 onward`() {
        val belowS = RequiredPermissions.listFor(Build.VERSION_CODES.S - 1).toList()
        assertFalse(belowS.contains(Manifest.permission.BLUETOOTH_SCAN))
        assertFalse(belowS.contains(Manifest.permission.BLUETOOTH_CONNECT))

        val atS = RequiredPermissions.listFor(Build.VERSION_CODES.S).toList()
        assertTrue(atS.contains(Manifest.permission.BLUETOOTH_SCAN))
        assertTrue(atS.contains(Manifest.permission.BLUETOOTH_CONNECT))
    }

    @Test
    fun `post notifications is only requested from API 33 onward`() {
        val belowTiramisu = RequiredPermissions.listFor(Build.VERSION_CODES.TIRAMISU - 1).toList()
        assertFalse(belowTiramisu.contains(Manifest.permission.POST_NOTIFICATIONS))

        val atTiramisu = RequiredPermissions.listFor(Build.VERSION_CODES.TIRAMISU).toList()
        assertTrue(atTiramisu.contains(Manifest.permission.POST_NOTIFICATIONS))
    }

    @Test
    fun `minimum supported SDK 26 requests only the two location permissions`() {
        val list = RequiredPermissions.listFor(26).toList()
        assertTrue(list.containsAll(listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)))
        assertTrue("no other permission should be requested pre-S/pre-Tiramisu", list.size == 2)
    }
}
