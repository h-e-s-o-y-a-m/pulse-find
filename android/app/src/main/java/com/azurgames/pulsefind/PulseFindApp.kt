package com.azurgames.pulsefind

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.azurgames.pulsefind.history.HistoryScreen
import com.azurgames.pulsefind.onboarding.OnboardingPrefs
import com.azurgames.pulsefind.onboarding.OnboardingScreen
import com.azurgames.pulsefind.permissions.PermissionsScreen
import com.azurgames.pulsefind.permissions.RequiredPermissions
import com.azurgames.pulsefind.scan.BleDevice
import com.azurgames.pulsefind.scan.ScanScreen
import com.azurgames.pulsefind.search.ActiveSearchScreen
import kotlinx.coroutines.launch

private sealed class Screen {
    data object Onboarding : Screen()
    data object Permissions : Screen()
    data object Scan : Screen()
    data class ActiveSearch(val device: BleDevice) : Screen()
    data object History : Screen()
}

@Composable
fun PulseFindApp(
    onboardingDone: Boolean,
    permissionsGranted: Boolean,
    onRequestPermissions: () -> Unit,
) {
    val context = LocalContext.current
    val onboardingPrefs = remember { OnboardingPrefs(context) }
    val scope = rememberCoroutineScope()

    var screen: Screen by remember(onboardingDone, permissionsGranted) {
        mutableStateOf(
            when {
                !onboardingDone -> Screen.Onboarding
                !permissionsGranted -> Screen.Permissions
                else -> Screen.Scan
            },
        )
    }

    Surface(modifier = Modifier.background(MaterialTheme.colorScheme.background)) {
        when (val current = screen) {
            is Screen.Onboarding -> OnboardingScreen(
                onFinished = {
                    scope.launch { onboardingPrefs.markOnboardingDone() }
                    screen = if (permissionsGranted) Screen.Scan else Screen.Permissions
                },
            )

            is Screen.Permissions -> PermissionsScreen(
                onRequestPermissions = onRequestPermissions,
            )

            is Screen.Scan -> ScanScreen(
                onOpenHistory = { screen = Screen.History },
                onSelectDevice = { device -> screen = Screen.ActiveSearch(device) },
            )

            is Screen.ActiveSearch -> ActiveSearchScreen(
                device = current.device,
                onBack = { screen = Screen.Scan },
            )

            is Screen.History -> HistoryScreen(onBack = { screen = Screen.Scan })
        }
    }
}
