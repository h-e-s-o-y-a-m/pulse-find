package com.hes0yam.pulsefind

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.hes0yam.pulsefind.permissions.RequiredPermissions
import com.hes0yam.pulsefind.settings.AppPreferences
import com.hes0yam.pulsefind.ui.theme.PulseFindTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    // null until DataStore has been read. PulseFindApp picks its start screen
    // once, so composing it with a guessed "false" would show onboarding
    // again on every cold start.
    private val onboardingDone = MutableStateFlow<Boolean?>(null)
    private val permissionsGranted = MutableStateFlow(false)

    private val requestPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        refreshPermissionState()
        requestBackgroundLocationIfNeeded()
    }

    private val requestBackgroundLocationLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* best-effort: background "last seen" alerts degrade gracefully without it */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = AppPreferences(this)
        lifecycleScope.launch {
            prefs.isOnboardingDone.collect { onboardingDone.value = it }
        }
        refreshPermissionState()

        setContent {
            val done by onboardingDone.collectAsStateWithLifecycle()
            val granted by permissionsGranted.collectAsStateWithLifecycle()

            PulseFindTheme {
                done?.let { isOnboardingDone ->
                    PulseFindApp(
                        onboardingDone = isOnboardingDone,
                        permissionsGranted = granted,
                        onRequestPermissions = { requestPermissionsLauncher.launch(RequiredPermissions.list()) },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionState()
    }

    private fun refreshPermissionState() {
        permissionsGranted.value = RequiredPermissions.allGranted(this)
    }

    private fun requestBackgroundLocationIfNeeded() {
        // Android only honors ACCESS_BACKGROUND_LOCATION when requested on
        // its own, after foreground location is already granted — bundling
        // it into the main request silently drops it on API 30+.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        if (!RequiredPermissions.allGranted(this)) return
        if (RequiredPermissions.isBackgroundLocationGranted(this)) return
        requestBackgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
    }
}
