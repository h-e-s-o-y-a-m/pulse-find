package com.azurgames.pulsefind

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.azurgames.pulsefind.history.HistoryScreen
import com.azurgames.pulsefind.onboarding.OnboardingScreen
import com.azurgames.pulsefind.permissions.PermissionsScreen
import com.azurgames.pulsefind.scan.BleDevice
import com.azurgames.pulsefind.scan.ScanScreen
import com.azurgames.pulsefind.search.ActiveSearchScreen
import com.azurgames.pulsefind.settings.AppPreferences
import com.azurgames.pulsefind.settings.SettingsScreen
import kotlinx.coroutines.launch

private sealed class Screen {
    data object Onboarding : Screen()
    data object Permissions : Screen()
    data object Scan : Screen()
    data class ActiveSearch(val device: BleDevice) : Screen()
    data object History : Screen()
    data object Settings : Screen()
}

@Composable
fun PulseFindApp(
    onboardingDone: Boolean,
    permissionsGranted: Boolean,
    onRequestPermissions: () -> Unit,
) {
    val context = LocalContext.current
    val appPreferences = remember { AppPreferences(context) }
    val scope = rememberCoroutineScope()

    // A real back stack rather than a single mutable screen: the system
    // back gesture/button used to always minimize the app, because there
    // was no notion of "the screen before this one" to return to. Pushing
    // on every forward navigation and popping on back means the gesture
    // now does the obvious thing everywhere except the root (Scan), where
    // there is nothing left to pop — that's where it should fall through
    // to the platform default (minimize).
    var backStack by remember {
        mutableStateOf(
            listOf<Screen>(
                when {
                    !onboardingDone -> Screen.Onboarding
                    !permissionsGranted -> Screen.Permissions
                    else -> Screen.Scan
                },
            ),
        )
    }

    // Permission grant can land while the user is sitting on the
    // Permissions gate screen (returning from the system dialog) — advance
    // past it. Guarded to only fire from that exact gate state so it can't
    // clobber navigation that's already moved on elsewhere.
    LaunchedEffect(permissionsGranted) {
        if (permissionsGranted && backStack.singleOrNull() == Screen.Permissions) {
            backStack = listOf(Screen.Scan)
        }
    }

    fun push(next: Screen) {
        backStack = backStack + next
    }

    fun pop() {
        if (backStack.size > 1) backStack = backStack.dropLast(1)
    }

    BackHandler(enabled = backStack.size > 1) { pop() }

    Surface(modifier = Modifier.background(MaterialTheme.colorScheme.background)) {
        when (val current = backStack.last()) {
            is Screen.Onboarding -> OnboardingScreen(
                onFinished = {
                    scope.launch { appPreferences.markOnboardingDone() }
                    if (backStack.size > 1) {
                        // Replayed from Settings — just return to it, same as back.
                        pop()
                    } else {
                        backStack = listOf(if (permissionsGranted) Screen.Scan else Screen.Permissions)
                    }
                },
            )

            is Screen.Permissions -> PermissionsScreen(
                onRequestPermissions = onRequestPermissions,
            )

            is Screen.Scan -> ScanScreen(
                onOpenHistory = { push(Screen.History) },
                onOpenSettings = { push(Screen.Settings) },
                onSelectDevice = { device -> push(Screen.ActiveSearch(device)) },
            )

            is Screen.ActiveSearch -> ActiveSearchScreen(
                device = current.device,
                onBack = { pop() },
            )

            is Screen.History -> HistoryScreen(onBack = { pop() })

            is Screen.Settings -> SettingsScreen(
                onBack = { pop() },
                onReplayOnboarding = { push(Screen.Onboarding) },
            )
        }
    }
}
