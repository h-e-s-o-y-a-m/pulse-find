package com.hes0yam.pulsefind

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.hes0yam.pulsefind.history.HistoryScreen
import com.hes0yam.pulsefind.onboarding.OnboardingScreen
import com.hes0yam.pulsefind.permissions.PermissionsScreen
import com.hes0yam.pulsefind.scan.BleDevice
import com.hes0yam.pulsefind.scan.ScanScreen
import com.hes0yam.pulsefind.search.ActiveSearchScreen
import com.hes0yam.pulsefind.settings.AppPreferences
import com.hes0yam.pulsefind.settings.SettingsScreen
import kotlinx.coroutines.launch

private sealed class Screen {
    data object Onboarding : Screen()
    data object Permissions : Screen()
    data object Scan : Screen()
    data class ActiveSearch(val device: BleDevice) : Screen()
    data object History : Screen()
    data object Settings : Screen()
}

/**
 * ActiveSearch is not saved: it holds a live [BleDevice] reading that would be
 * stale after recreation, so the user lands on the scan list underneath it.
 */
private fun backStackSaver(start: List<Screen>, permissionsGranted: Boolean) = listSaver<List<Screen>, String>(
    save = { stack ->
        stack.mapNotNull { screen ->
            when (screen) {
                Screen.Onboarding -> "onboarding"
                Screen.Permissions -> "permissions"
                Screen.Scan -> "scan"
                Screen.History -> "history"
                Screen.Settings -> "settings"
                is Screen.ActiveSearch -> null
            }
        }
    },
    restore = { names ->
        names.mapNotNull { name ->
            when (name) {
                "onboarding" -> Screen.Onboarding
                "permissions" -> Screen.Permissions
                "scan" -> Screen.Scan
                "history" -> Screen.History
                "settings" -> Screen.Settings
                else -> null
            }
        }.takeIf { stack ->
            // Permissions may have been revoked while the app was away; the
            // normal start screen asks for them again.
            stack.isNotEmpty() && (permissionsGranted || Screen.Scan !in stack)
        } ?: start
    },
)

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
    val start = listOf(
        when {
            !onboardingDone -> Screen.Onboarding
            !permissionsGranted -> Screen.Permissions
            else -> Screen.Scan
        },
    )
    // Saved across activity recreation: changing the language in Settings
    // recreates the activity and must not throw the user back to Scan.
    var backStack by rememberSaveable(stateSaver = backStackSaver(start, permissionsGranted)) { mutableStateOf(start) }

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
