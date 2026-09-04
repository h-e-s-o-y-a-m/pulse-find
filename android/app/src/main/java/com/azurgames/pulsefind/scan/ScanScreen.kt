package com.azurgames.pulsefind.scan

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.azurgames.pulsefind.R
import com.azurgames.pulsefind.search.ActiveSearchService
import com.azurgames.pulsefind.settings.AppPreferences
import com.azurgames.pulsefind.settings.DeviceFilterMode
import com.azurgames.pulsefind.signal.ProximityLevel
import com.azurgames.pulsefind.ui.theme.PulseAmber
import com.azurgames.pulsefind.ui.theme.PulseGreen
import com.azurgames.pulsefind.ui.theme.PulseGreenBright
import com.azurgames.pulsefind.ui.theme.PulseRed
import com.azurgames.pulsefind.ui.theme.PulseSurface
import com.azurgames.pulsefind.ui.theme.PulseSurfaceVariant
import com.azurgames.pulsefind.ui.theme.PulseTextSecondary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
@Composable
fun ScanScreen(
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onReplayOnboarding: () -> Unit,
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
    var isScanning by remember { mutableStateOf(ActiveSearchService.sharedScanner != null) }
    val allDevices by remember {
        ActiveSearchService.sharedScannerFlow.flatMapLatest { it?.devices ?: MutableStateFlow(emptyList()) }
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val devices = if (filterMode == DeviceFilterMode.PAIRED_ONLY) allDevices.filter { it.isBonded } else allDevices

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
            .background(MaterialTheme.colorScheme.background)
            .padding(20.dp),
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
                    Text(
                        text = stringResource(R.string.scan_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Row {
                        IconButton(onClick = onReplayOnboarding) {
                            Icon(Icons.Filled.HelpOutline, contentDescription = "Показать введение ещё раз", tint = PulseTextSecondary)
                        }
                        IconButton(onClick = onOpenHistory) {
                            Icon(Icons.Filled.History, contentDescription = "История", tint = PulseTextSecondary)
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Filled.Settings, contentDescription = "Настройки", tint = PulseTextSecondary)
                        }
                    }
                }
            }

            item {
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(modifier = Modifier.height(6.dp))

                    RadarView(devices = devices, isScanning = isScanning)

                    Spacer(modifier = Modifier.height(12.dp))

                    val minutes = elapsedSeconds / 60
                    val seconds = elapsedSeconds % 60
                    Text(
                        text = if (isScanning) {
                            "%s %02d:%02d".format(stringResource(R.string.scan_in_progress), minutes, seconds)
                        } else {
                            stringResource(R.string.scan_idle)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isScanning) PulseGreen else PulseTextSecondary,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                }
            }

            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = stringResource(R.string.scan_found_devices),
                        style = MaterialTheme.typography.titleMedium,
                        color = PulseTextSecondary,
                    )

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
                        "Среди найденных поблизости нет сопряжённых устройств. Переключитесь на «Все», чтобы увидеть остальные."
                    } else {
                        stringResource(R.string.scan_empty)
                    }
                    Text(
                        text = emptyText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = PulseTextSecondary,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            } else {
                items(devices, key = { it.address }) { device ->
                    DeviceRow(device = device, onClick = { onSelectDevice(device) })
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        val label = if (isScanning) R.string.scan_stop else R.string.scan_start
        val onToggle = {
            if (isScanning) ActiveSearchService.stop(context) else ActiveSearchService.start(context)
            isScanning = !isScanning
        }

        if (isScanning) {
            OutlinedButton(
                onClick = onToggle,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(stringResource(label), fontWeight = FontWeight.SemiBold)
            }
        } else {
            Button(
                onClick = onToggle,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PulseGreen),
            ) {
                Text(stringResource(label), color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun DeviceRow(device: BleDevice, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(PulseSurface, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f, fill = false)) {
            Text(
                text = device.displayName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = device.address,
                style = MaterialTheme.typography.bodyMedium,
                color = PulseTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        SignalBars(level = device.proximityLevel, rssi = device.smoothedRssi.toInt())
    }
}

@Composable
private fun SignalBars(level: ProximityLevel, rssi: Int) {
    val color = when (level) {
        ProximityLevel.HOT -> PulseGreenBright
        ProximityLevel.WARM -> PulseAmber
        ProximityLevel.COLD -> PulseRed
    }
    val activeBars = when (level) {
        ProximityLevel.HOT -> 4
        ProximityLevel.WARM -> 2
        ProximityLevel.COLD -> 1
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "$rssi dBm",
            style = MaterialTheme.typography.bodyMedium,
            color = PulseTextSecondary,
        )
        Spacer(modifier = Modifier.width(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            for (bar in 1..4) {
                Box(
                    modifier = Modifier
                        .padding(horizontal = 1.dp)
                        .width(4.dp)
                        .height((6 + bar * 4).dp)
                        .background(
                            color = if (bar <= activeBars) color else PulseSurfaceVariant,
                            shape = RoundedCornerShape(2.dp),
                        ),
                )
            }
        }
    }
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
            label = "Все",
            selected = mode == DeviceFilterMode.ALL,
            onClick = { onModeChange(DeviceFilterMode.ALL) },
        )
        Spacer(modifier = Modifier.width(32.dp))
        FilterSegment(
            label = "Сопряжённые",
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
