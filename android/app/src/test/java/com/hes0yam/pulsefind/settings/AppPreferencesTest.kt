package com.hes0yam.pulsefind.settings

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

    @Test
    fun `no per-app language means following the system`() {
        assertEquals(AppLanguage.SYSTEM, parseAppLanguage(""))
    }

    @Test
    fun `every language round-trips through its tag`() {
        AppLanguage.entries.forEach { assertEquals(it, parseAppLanguage(it.languageTag)) }
    }

    @Test
    fun `regional tags and lists match by first language, unsupported ones fall back to system`() {
        assertEquals(AppLanguage.RUSSIAN, parseAppLanguage("ru-RU"))
        assertEquals(AppLanguage.ENGLISH, parseAppLanguage("en-GB,ru-RU"))
        assertEquals(AppLanguage.SYSTEM, parseAppLanguage("de-DE"))
    }
}
