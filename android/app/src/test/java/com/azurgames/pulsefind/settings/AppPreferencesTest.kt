package com.azurgames.pulsefind.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class AppPreferencesTest {

    @Test
    fun `null stored value defaults to ALL`() {
        assertEquals(DeviceFilterMode.ALL, parseDeviceFilterMode(null))
    }

    @Test
    fun `valid stored value round-trips`() {
        assertEquals(DeviceFilterMode.ALL, parseDeviceFilterMode(DeviceFilterMode.ALL.name))
        assertEquals(DeviceFilterMode.PAIRED_ONLY, parseDeviceFilterMode(DeviceFilterMode.PAIRED_ONLY.name))
    }

    @Test
    fun `unknown or corrupted stored value falls back to ALL instead of crashing`() {
        // Guards a real upgrade/downgrade scenario: a future app version
        // renames or removes an enum constant, and an older DataStore file
        // on disk still has the old string in it.
        assertEquals(DeviceFilterMode.ALL, parseDeviceFilterMode("SOME_REMOVED_CONSTANT"))
        assertEquals(DeviceFilterMode.ALL, parseDeviceFilterMode(""))
    }
}
