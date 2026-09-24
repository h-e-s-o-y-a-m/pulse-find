package com.hes0yam.pulsefind

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.hes0yam.pulsefind.permissions.RequiredPermissions
import com.hes0yam.pulsefind.settings.AppPreferences
import com.hes0yam.pulsefind.ui.theme.PulseFindTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val onboardingDone = MutableStateFlow(false)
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
                PulseFindApp(
                    onboardingDone = done,
                    permissionsGranted = granted,
                    onRequestPermissions = { requestPermissionsLauncher.launch(RequiredPermissions.list()) },
                )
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
