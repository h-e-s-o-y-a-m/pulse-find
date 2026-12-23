package com.hes0yam.pulsefind.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ReplayCircleFilled
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hes0yam.pulsefind.BuildConfig
import com.hes0yam.pulsefind.R
import com.hes0yam.pulsefind.data.AppDatabase
import com.hes0yam.pulsefind.permissions.RequiredPermissions
import com.hes0yam.pulsefind.ui.theme.PulseGreen
import com.hes0yam.pulsefind.ui.theme.PulseGreenBright
import com.hes0yam.pulsefind.ui.theme.PulseBackground
import com.hes0yam.pulsefind.ui.theme.PulseRed
import com.hes0yam.pulsefind.ui.theme.PulseSurface
import com.hes0yam.pulsefind.ui.theme.PulseSurfaceVariant
import com.hes0yam.pulsefind.ui.theme.PulseTextSecondary
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(onBack: () -> Unit, onReplayOnboarding: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferences = remember { AppPreferences(context) }
    val db = remember { AppDatabase.get(context) }

    // Re-check permission state whenever this screen comes back into the
    // foreground — the most likely path here is the user just returned from
    // the system App Info screen after tapping "Открыть настройки приложения".
    var resumeTrigger by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTrigger++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val corePermissionsGranted = remember(resumeTrigger) { RequiredPermissions.allGranted(context) }
    val backgroundLocationGranted = remember(resumeTrigger) { RequiredPermissions.isBackgroundLocationGranted(context) }

    val filterMode by preferences.deviceFilterMode.collectAsStateWithLifecycle(initialValue = DeviceFilterMode.ALL)

    var showClearHistoryConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(PulseBackground, Color(0xFF101D28))))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground)
            }
            Column {
                Text("PULSEFIND", style = MaterialTheme.typography.labelLarge, color = PulseGreen, letterSpacing = 1.6.sp)
                Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        SectionLabel(stringResource(R.string.settings_section_search))
        SettingsCard {
            SettingsRow(
                title = stringResource(R.string.settings_paired_only),
                subtitle = stringResource(R.string.settings_paired_only_hint),
            ) {
                Switch(
                    checked = filterMode == DeviceFilterMode.PAIRED_ONLY,
                    onCheckedChange = { checked ->
                        scope.launch {
                            preferences.setDeviceFilterMode(
                                if (checked) DeviceFilterMode.PAIRED_ONLY else DeviceFilterMode.ALL,
                            )
                        }
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = PulseGreen),
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        SectionLabel(stringResource(R.string.settings_section_language))
        SettingsCard {
            val selected = preferences.appLanguage
            Column(modifier = Modifier.selectableGroup()) {
                LanguageRow(
                    title = stringResource(R.string.language_system),
                    subtitle = stringResource(R.string.language_system_hint),
                    selected = selected == AppLanguage.SYSTEM,
                    onClick = { preferences.appLanguage = AppLanguage.SYSTEM },
                )
                RowDivider()
                LanguageRow(
                    title = stringResource(R.string.language_english),
                    selected = selected == AppLanguage.ENGLISH,
                    onClick = { preferences.appLanguage = AppLanguage.ENGLISH },
                )
                RowDivider()
                LanguageRow(
                    title = stringResource(R.string.language_russian),
                    selected = selected == AppLanguage.RUSSIAN,
                    onClick = { preferences.appLanguage = AppLanguage.RUSSIAN },
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        SectionLabel(stringResource(R.string.settings_section_intro))
        SettingsCard {
            ClickableSettingsRow(
                icon = Icons.Filled.ReplayCircleFilled,
                title = stringResource(R.string.settings_replay_intro),
                subtitle = stringResource(R.string.settings_replay_intro_hint),
                onClick = onReplayOnboarding,
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        SectionLabel(stringResource(R.string.settings_section_permissions))
        SettingsCard {
            PermissionStatusRow(title = stringResource(R.string.settings_permission_core), granted = corePermissionsGranted)
            RowDivider()
            PermissionStatusRow(
                title = stringResource(R.string.settings_permission_background),
                granted = backgroundLocationGranted,
                subtitle = if (!backgroundLocationGranted) {
                    stringResource(R.string.settings_permission_background_hint)
                } else {
                    null
                },
            )
            RowDivider()
            ClickableSettingsRow(
                title = stringResource(R.string.settings_open_app_settings),
                onClick = {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    )
                    context.startActivity(intent)
                },
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        SectionLabel(stringResource(R.string.settings_section_data))
        SettingsCard {
            ClickableSettingsRow(
                icon = Icons.Filled.DeleteOutline,
                title = stringResource(R.string.settings_clear_history),
                subtitle = stringResource(R.string.settings_clear_history_hint),
                onClick = { showClearHistoryConfirm = true },
                tint = PulseRed,
            )
        }

        Spacer(modifier = Modifier.height(32.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("PulseFind", style = MaterialTheme.typography.titleMedium, color = PulseTextSecondary)
            Text(
                text = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodyMedium,
                color = PulseTextSecondary,
            )
        }

        Spacer(modifier = Modifier.height(20.dp))
    }

    if (showClearHistoryConfirm) {
        AlertDialog(
            onDismissRequest = { showClearHistoryConfirm = false },
            title = { Text(stringResource(R.string.clear_history_title)) },
            text = { Text(stringResource(R.string.clear_history_text)) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { db.detectionDao().clearAll() }
                    showClearHistoryConfirm = false
                }) {
                    Text(stringResource(R.string.clear_history_confirm), color = PulseRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelLarge,
        color = PulseTextSecondary,
        letterSpacing = 1.1.sp,
        modifier = Modifier.padding(bottom = 8.dp, start = 4.dp),
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(PulseSurface, RoundedCornerShape(18.dp))
            .border(BorderStroke(1.dp, PulseSurfaceVariant), RoundedCornerShape(18.dp))
            .padding(vertical = 4.dp),
        content = { content() },
    )
}

@Composable
private fun SettingsRow(title: String, subtitle: String? = null, trailing: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = PulseTextSecondary)
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        trailing()
    }
}

@Composable
private fun LanguageRow(title: String, subtitle: String? = null, selected: Boolean, onClick: () -> Unit) {
    Box(modifier = Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick)) {
        SettingsRow(title = title, subtitle = subtitle) {
            RadioButton(
                selected = selected,
                onClick = null, // the whole row is the click target
                colors = RadioButtonDefaults.colors(selectedColor = PulseGreen, unselectedColor = PulseTextSecondary),
            )
        }
    }
}

@Composable
private fun ClickableSettingsRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    tint: Color = PulseTextSecondary,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(14.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = PulseTextSecondary)
            }
        }
        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = PulseTextSecondary)
    }
}

@Composable
private fun PermissionStatusRow(title: String, granted: Boolean, subtitle: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (granted) Icons.Filled.CheckCircle else Icons.Filled.Warning,
            contentDescription = null,
            tint = if (granted) PulseGreenBright else PulseRed,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
            Text(
                text = subtitle ?: if (granted) stringResource(R.string.settings_permission_granted) else stringResource(R.string.settings_permission_denied),
                style = MaterialTheme.typography.bodyMedium,
                color = PulseTextSecondary,
            )
        }
    }
}

@Composable
private fun RowDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(1.dp)
            .background(PulseSurfaceVariant),
    )
}
