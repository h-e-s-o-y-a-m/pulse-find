package com.hes0yam.pulsefind.settings

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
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
 * Pure parsing with a safe fallback, pulled out of the DataStore Flow so it
 * can be unit tested directly — a stored value from a future app version
 * with a renamed/removed enum constant should fall back to ALL rather than
 * crash the preferences flow for every screen that reads it.
 */
fun parseDeviceFilterMode(raw: String?): DeviceFilterMode =
    raw?.let { runCatching { DeviceFilterMode.valueOf(it) }.getOrNull() } ?: DeviceFilterMode.ALL

/** App language. [languageTag] is empty for [SYSTEM], which follows the phone. */
enum class AppLanguage(val languageTag: String) { SYSTEM(""), ENGLISH("en"), RUSSIAN("ru") }

/** Matches by language only: the system may hand back a regional tag such as "ru-RU". */
fun parseAppLanguage(languageTags: String): AppLanguage {
    val language = languageTags.substringBefore(',').substringBefore('-').lowercase()
    return AppLanguage.entries.firstOrNull { it != AppLanguage.SYSTEM && it.languageTag == language } ?: AppLanguage.SYSTEM
}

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
        parseDeviceFilterMode(prefs[KEY_DEVICE_FILTER_MODE])
    }

    suspend fun setDeviceFilterMode(mode: DeviceFilterMode) {
        context.dataStore.edit { it[KEY_DEVICE_FILTER_MODE] = mode.name }
    }

    /**
     * Not in DataStore on purpose: Android 13+ keeps the per-app language itself
     * (it is also editable in system settings) and AppCompat stores it on older
     * versions. A second copy here would drift out of sync. Setting it recreates
     * the activity.
     */
    var appLanguage: AppLanguage
        get() = parseAppLanguage(AppCompatDelegate.getApplicationLocales().toLanguageTags())
        set(value) = AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(value.languageTag))

    private companion object {
        val KEY_ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val KEY_DEVICE_FILTER_MODE = stringPreferencesKey("device_filter_mode")
    }
}
