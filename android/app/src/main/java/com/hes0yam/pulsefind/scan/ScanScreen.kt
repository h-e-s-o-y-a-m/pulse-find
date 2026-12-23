package com.hes0yam.pulsefind.scan

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hes0yam.pulsefind.R
import com.hes0yam.pulsefind.search.ActiveSearchService
import com.hes0yam.pulsefind.settings.AppPreferences
import com.hes0yam.pulsefind.settings.DeviceFilterMode
import com.hes0yam.pulsefind.signal.ProximityLevel
import com.hes0yam.pulsefind.ui.theme.PulseAmber
import com.hes0yam.pulsefind.ui.theme.PulseBackground
import com.hes0yam.pulsefind.ui.theme.PulseBlue
import com.hes0yam.pulsefind.ui.theme.PulseGreen
import com.hes0yam.pulsefind.ui.theme.PulseGreenBright
import com.hes0yam.pulsefind.ui.theme.PulseRed
import com.hes0yam.pulsefind.ui.theme.PulseSurface
import com.hes0yam.pulsefind.ui.theme.PulseSurfaceVariant
import com.hes0yam.pulsefind.ui.theme.PulseTextSecondary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
@Composable
fun ScanScreen(
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectDevice: (BleDevice) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferences = remember { AppPreferences(context) }
    val filterMode by preferences.deviceFilterMode.collectAsStateWithLifecycle(initialValue = DeviceFilterMode.ALL)

    // Scanning is owned by ActiveSearchService (the tech spec's "second
    // contour" — a typed foreground service, alive only while a search
    // screen is open) rather than a scanner local to this composable, so
    // the same live results keep flowing when the user drills into
    // ActiveSearchScreen for a specific device.
    val isScanning by remember {
        ActiveSearchService.sharedScannerFlow.flatMapLatest { scanner ->
            scanner?.isScanningFlow ?: flowOf(false)
        }
    }.collectAsStateWithLifecycle(initialValue = false)
    val allDevices by remember {
        ActiveSearchService.sharedScannerFlow.flatMapLatest { it?.devices ?: MutableStateFlow(emptyList()) }
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val focusedAddress by remember {
        ActiveSearchService.sharedScannerFlow.flatMapLatest { it?.focusedAddress ?: flowOf(null) }
    }.collectAsStateWithLifecycle(initialValue = null)
    val visibleDevices = if (filterMode == DeviceFilterMode.PAIRED_ONLY) allDevices.filter { it.isBonded } else allDevices
    val devices = visibleDevices.sortedByDescending { it.address == focusedAddress }

    var elapsedSeconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(isScanning) {
        if (!isScanning) return@LaunchedEffect
        while (true) {
            val startedAt = ActiveSearchService.startedAtElapsedRealtime
            elapsedSeconds = if (startedAt != null) {
                ((android.os.SystemClock.elapsedRealtime() - startedAt) / 1000).toInt()
            } else {
                0
            }
            delay(1000)
        }
    }

    // Everything above the primary action button lives inside ONE
    // LazyColumn — including the header, radar and toggle as regular items
    // — rather than a fixed Column with the device list as its only
    // scrollable piece. A fixed Column here would silently clip the radar,
    // or even the Start/Stop button itself, on any short viewport (a small
    // device, or Android's split-screen multitasking) since there would be
    // nothing to scroll to reach them. The Start/Stop button stays outside
    // and pinned, since it's the one control that must always be reachable.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(PulseBackground, Color(0xFF101D28))))
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "PULSEFIND",
                            style = MaterialTheme.typography.labelLarge,
                            color = PulseGreen,
                            letterSpacing = 2.sp,
                        )
                        Text(
                            text = stringResource(R.string.scan_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    Row {
                        IconButton(onClick = onOpenHistory) {
                            Icon(Icons.Filled.History, contentDescription = stringResource(R.string.history_title), tint = PulseTextSecondary)
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings_title), tint = PulseTextSecondary)
                        }
                    }
                }
            }

            item {
                val minutes = elapsedSeconds / 60
                val seconds = elapsedSeconds % 60
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(BorderStroke(1.dp, PulseSurfaceVariant), RoundedCornerShape(26.dp))
                        .background(Brush.verticalGradient(listOf(PulseSurfaceVariant, PulseSurface)), RoundedCornerShape(26.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(stringResource(R.string.scan_radar), style = MaterialTheme.typography.labelLarge, color = PulseTextSecondary, letterSpacing = 1.4.sp)
                        Row(
                            modifier = Modifier
                                .background(PulseBackground.copy(alpha = 0.72f), RoundedCornerShape(50))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(if (isScanning) PulseGreen else PulseTextSecondary, RoundedCornerShape(50)),
                            )
                            Spacer(modifier = Modifier.width(7.dp))
                            Text(
                                text = if (isScanning) stringResource(R.string.scan_live) else stringResource(R.string.scan_paused),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isScanning) PulseGreen else PulseTextSecondary,
                                letterSpacing = 0.8.sp,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    RadarView(devices = devices, isScanning = isScanning)
                    Text(
                        text = if (isScanning) "%02d:%02d".format(minutes, seconds) else stringResource(R.string.scan_ready),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isScanning) PulseGreen else PulseTextSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isScanning) stringResource(R.string.scan_searching_hint) else stringResource(R.string.scan_start_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = PulseTextSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.scan_found_devices),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .background(PulseSurfaceVariant, RoundedCornerShape(50))
                                .padding(horizontal = 9.dp, vertical = 3.dp),
                        ) {
                            Text("${devices.size}", style = MaterialTheme.typography.labelMedium, color = PulseTextSecondary)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    DeviceFilterToggle(
                        mode = filterMode,
                        onModeChange = { mode -> scope.launch { preferences.setDeviceFilterMode(mode) } },
                    )
                }
            }

            if (devices.isEmpty()) {
                item {
                    val emptyText = if (filterMode == DeviceFilterMode.PAIRED_ONLY && allDevices.isNotEmpty()) {
                        stringResource(R.string.scan_no_paired)
                    } else if (!isScanning) {
                        stringResource(R.string.scan_not_started)
                    } else {
                        stringResource(R.string.scan_empty)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(PulseSurface.copy(alpha = 0.72f), RoundedCornerShape(18.dp))
                            .border(BorderStroke(1.dp, PulseSurfaceVariant), RoundedCornerShape(18.dp))
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Bluetooth, contentDescription = null, tint = PulseBlue, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(emptyText, style = MaterialTheme.typography.bodyMedium, color = PulseTextSecondary)
                    }
                }
            } else {
                items(devices, key = { it.address }) { device ->
                    DeviceRow(device = device, isFocused = device.address == focusedAddress, onClick = { onSelectDevice(device) })
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        val label = if (isScanning) R.string.scan_stop else R.string.scan_start
        val onToggle = {
            if (isScanning) ActiveSearchService.stop(context) else ActiveSearchService.start(context)
        }

        if (isScanning) {
            OutlinedButton(
                onClick = onToggle,
                modifier = Modifier.fillMaxWidth().height(58.dp),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, PulseGreen.copy(alpha = 0.55f)),
            ) {
                Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(19.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(label), fontWeight = FontWeight.SemiBold)
            }
        } else {
            Button(
                onClick = onToggle,
                modifier = Modifier.fillMaxWidth().height(58.dp),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PulseGreen),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(label), color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun DeviceRow(device: BleDevice, isFocused: Boolean, onClick: () -> Unit) {
    val signalColor = when (device.proximityLevel) {
        ProximityLevel.HOT -> PulseGreenBright
        ProximityLevel.WARM -> PulseAmber
        ProximityLevel.COLD -> PulseRed
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(PulseSurface, RoundedCornerShape(18.dp))
            .border(BorderStroke(1.dp, if (isFocused) PulseGreen.copy(alpha = 0.8f) else PulseSurfaceVariant), RoundedCornerShape(18.dp))
            .padding(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .background(PulseSurfaceVariant, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Bluetooth, contentDescription = null, tint = PulseGreen, modifier = Modifier.size(22.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = device.displayName ?: stringResource(R.string.device_unknown),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (isFocused) {
                Text(stringResource(R.string.scan_focused), style = MaterialTheme.typography.labelSmall, color = PulseGreen)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = device.address,
                    style = MaterialTheme.typography.bodySmall,
                    color = PulseTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (device.isBonded) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.scan_paired), style = MaterialTheme.typography.labelSmall, color = PulseGreen)
                }
            }
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "${device.smoothedRssi.toInt()} dBm",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "${device.proximityScore}% · ${device.proximityLevel.label()}",
                style = MaterialTheme.typography.labelSmall,
                color = signalColor,
            )
        }
    }
}

@Composable
private fun ProximityLevel.label(): String = when (this) {
    ProximityLevel.COLD -> stringResource(R.string.proximity_cold)
    ProximityLevel.WARM -> stringResource(R.string.proximity_warm)
    ProximityLevel.HOT -> stringResource(R.string.scan_level_hot)
}

/**
 * A minimal, centered tab pair between "all nearby BLE devices" and
 * "paired only" — plain labels with a thin animated underline under the
 * active one, rather than a heavy filled pill, so it reads as a lightweight
 * view filter and not a prominent on/off control.
 */
@Composable
private fun DeviceFilterToggle(mode: DeviceFilterMode, onModeChange: (DeviceFilterMode) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
    ) {
        FilterSegment(
            label = stringResource(R.string.scan_filter_all),
            selected = mode == DeviceFilterMode.ALL,
            onClick = { onModeChange(DeviceFilterMode.ALL) },
        )
        Spacer(modifier = Modifier.width(32.dp))
        FilterSegment(
            label = stringResource(R.string.scan_filter_paired),
            selected = mode == DeviceFilterMode.PAIRED_ONLY,
            onClick = { onModeChange(DeviceFilterMode.PAIRED_ONLY) },
        )
    }
}

@Composable
private fun FilterSegment(label: String, selected: Boolean, onClick: () -> Unit) {
    val contentColor by animateColorAsState(
        targetValue = if (selected) PulseGreen else PulseTextSecondary,
        label = "filterSegmentContent",
    )
    val underlineAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        label = "filterSegmentUnderline",
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = contentColor,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
        Spacer(modifier = Modifier.height(5.dp))
        Box(
            modifier = Modifier
                .height(2.dp)
                .width(18.dp)
                .alpha(underlineAlpha)
                .background(PulseGreen, RoundedCornerShape(1.dp)),
        )
    }
}
