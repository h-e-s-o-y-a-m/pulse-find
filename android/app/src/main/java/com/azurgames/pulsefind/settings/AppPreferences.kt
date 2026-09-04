package com.azurgames.pulsefind.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "pulsefind_prefs")

/** Which devices the scan list/radar shows — see [AppPreferences.deviceFilterMode]. */
enum class DeviceFilterMode { ALL, PAIRED_ONLY }

/**
 * Single source of truth for PulseFind's local, on-device settings. All
 * preferences share one DataStore file — androidx.datastore only allows one
 * active DataStore per file name per process, so every preference class
 * must go through this one accessor rather than declaring its own.
 */
class AppPreferences(private val context: Context) {

    val isOnboardingDone: Flow<Boolean> =
        context.dataStore.data.map { it[KEY_ONBOARDING_DONE] ?: false }

    suspend fun markOnboardingDone() {
        context.dataStore.edit { it[KEY_ONBOARDING_DONE] = true }
    }

    val deviceFilterMode: Flow<DeviceFilterMode> = context.dataStore.data.map { prefs ->
        prefs[KEY_DEVICE_FILTER_MODE]?.let { runCatching { DeviceFilterMode.valueOf(it) }.getOrNull() }
            ?: DeviceFilterMode.ALL
    }

    suspend fun setDeviceFilterMode(mode: DeviceFilterMode) {
        context.dataStore.edit { it[KEY_DEVICE_FILTER_MODE] = mode.name }
    }

    private companion object {
        val KEY_ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val KEY_DEVICE_FILTER_MODE = stringPreferencesKey("device_filter_mode")
    }
}
