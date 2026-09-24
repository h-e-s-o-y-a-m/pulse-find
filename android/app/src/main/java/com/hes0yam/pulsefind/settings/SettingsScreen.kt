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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hes0yam.pulsefind.BuildConfig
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
                Text("Настройки", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        SectionLabel("Поиск устройств")
        SettingsCard {
            SettingsRow(
                title = "Только сопряжённые устройства",
                subtitle = "Скрывать в списке и на радаре все несопряжённые BLE-устройства поблизости",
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

        SectionLabel("Введение")
        SettingsCard {
            ClickableSettingsRow(
                icon = Icons.Filled.ReplayCircleFilled,
                title = "Показать введение ещё раз",
                subtitle = "Честные ограничения Bluetooth-поиска — 4 экрана",
                onClick = onReplayOnboarding,
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        SectionLabel("Разрешения")
        SettingsCard {
            PermissionStatusRow(title = "Bluetooth и геолокация", granted = corePermissionsGranted)
            RowDivider()
            PermissionStatusRow(
                title = "Геолокация в фоне",
                granted = backgroundLocationGranted,
                subtitle = if (!backgroundLocationGranted) {
                    "Без неё точка последнего сигнала не сохранится, если экран погашен"
                } else {
                    null
                },
            )
            RowDivider()
            ClickableSettingsRow(
                title = "Открыть настройки приложения",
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

        SectionLabel("Данные")
        SettingsCard {
            ClickableSettingsRow(
                icon = Icons.Filled.DeleteOutline,
                title = "Очистить историю обнаружений",
                subtitle = "Удалит все сохранённые точки последнего сигнала",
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
                text = "Версия ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodyMedium,
                color = PulseTextSecondary,
            )
        }

        Spacer(modifier = Modifier.height(20.dp))
    }

    if (showClearHistoryConfirm) {
        AlertDialog(
            onDismissRequest = { showClearHistoryConfirm = false },
            title = { Text("Очистить историю?") },
            text = { Text("Все сохранённые точки последнего сигнала будут удалены без возможности восстановления.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { db.detectionDao().clearAll() }
                    showClearHistoryConfirm = false
                }) {
                    Text("Очистить", color = PulseRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistoryConfirm = false }) {
                    Text("Отмена")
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
                text = subtitle ?: if (granted) "Предоставлено" else "Не предоставлено",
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
