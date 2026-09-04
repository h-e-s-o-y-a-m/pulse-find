package com.azurgames.pulsefind.search

import android.bluetooth.BluetoothAdapter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.azurgames.pulsefind.R
import com.azurgames.pulsefind.data.AppDatabase
import com.azurgames.pulsefind.scan.BleDevice
import com.azurgames.pulsefind.signal.ProximityLevel
import com.azurgames.pulsefind.ui.theme.PulseAmber
import com.azurgames.pulsefind.ui.theme.PulseGreenBright
import com.azurgames.pulsefind.ui.theme.PulseRed
import com.azurgames.pulsefind.ui.theme.PulseSurface
import com.azurgames.pulsefind.ui.theme.PulseSurfaceVariant
import com.azurgames.pulsefind.ui.theme.PulseTextSecondary
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ActiveSearchScreen(device: BleDevice, onBack: () -> Unit) {
    val context = LocalContext.current

    val fmpClient = remember { FmpGattClient(context) }
    val soundSupport by fmpClient.support.collectAsStateWithLifecycle()

    var proximityScore by remember { mutableIntStateOf(device.proximityScore) }
    var proximityLevel by remember { mutableStateOf(device.proximityLevel) }
    var smoothedRssi by remember { mutableIntStateOf(device.smoothedRssi.toInt()) }

    DisposableEffect(device.address) {
        val adapter = BluetoothAdapter.getDefaultAdapter()
        val remote = adapter?.getRemoteDevice(device.address)
        remote?.let(fmpClient::connect)

        onDispose { fmpClient.disconnect() }
    }

    // While this screen is open, ride on the shared active-search scanner
    // (see ActiveSearchService) for live-updating readings of this device.
    val liveDevices by (ActiveSearchService.sharedScanner?.devices
        ?: kotlinx.coroutines.flow.MutableStateFlow(emptyList()))
        .collectAsStateWithLifecycle()

    LaunchedEffect(liveDevices) {
        liveDevices.firstOrNull { it.address == device.address }?.let {
            proximityScore = it.proximityScore
            proximityLevel = it.proximityLevel
            smoothedRssi = it.smoothedRssi.toInt()
        }
    }

    val db = remember { AppDatabase.get(context) }
    val lastDetection by remember {
        db.detectionDao().observeAll().map { list -> list.firstOrNull { it.deviceAddress == device.address } }
    }.collectAsStateWithLifecycle(initialValue = null)

    val levelColor = when (proximityLevel) {
        ProximityLevel.HOT -> PulseGreenBright
        ProximityLevel.WARM -> PulseAmber
        ProximityLevel.COLD -> PulseRed
    }
    val levelLabelRes = when (proximityLevel) {
        ProximityLevel.HOT -> R.string.proximity_hot
        ProximityLevel.WARM -> R.string.proximity_warm
        ProximityLevel.COLD -> R.string.proximity_cold
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground)
            }
            Text(
                text = device.displayName,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        ProximityGauge(score = proximityScore, color = levelColor, rssi = smoothedRssi)

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(levelLabelRes),
            style = MaterialTheme.typography.titleMedium,
            color = levelColor,
            modifier = Modifier.fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(32.dp))

        val canPlaySound = soundSupport == SoundAlertSupport.SUPPORTED
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(88.dp)
                .background(if (canPlaySound) levelColor else PulseSurfaceVariant, CircleShape)
                .alpha(if (soundSupport == SoundAlertSupport.CHECKING) 0.6f else 1f),
            contentAlignment = Alignment.Center,
        ) {
            IconButton(onClick = { if (canPlaySound) fmpClient.playAlert() }, enabled = canPlaySound) {
                Icon(
                    Icons.Filled.VolumeUp,
                    contentDescription = null,
                    tint = if (canPlaySound) MaterialTheme.colorScheme.onPrimary else PulseTextSecondary,
                    modifier = Modifier.size(36.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = when (soundSupport) {
                SoundAlertSupport.CHECKING -> "Проверяем поддержку звукового сигнала…"
                SoundAlertSupport.SUPPORTED -> stringResource(R.string.search_play_sound)
                SoundAlertSupport.UNSUPPORTED -> "Устройство не поддерживает удалённый звуковой сигнал (нет профиля Find Me)"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = PulseTextSecondary,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(28.dp))

        lastDetection?.let { detection ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PulseSurface, RoundedCornerShape(16.dp))
                    .padding(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.search_last_location),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(6.dp))
                val formatted = remember(detection.timestampMillis) {
                    SimpleDateFormat("dd MMM, HH:mm", Locale("ru")).format(Date(detection.timestampMillis))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.LocationOn, contentDescription = null, tint = PulseTextSecondary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "$formatted · %.5f, %.5f".format(detection.latitude, detection.longitude),
                        style = MaterialTheme.typography.bodyMedium,
                        color = PulseTextSecondary,
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                androidx.compose.material3.OutlinedButton(
                    onClick = {
                        val uri = android.net.Uri.parse(
                            "geo:${detection.latitude},${detection.longitude}?q=${detection.latitude},${detection.longitude}(${detection.deviceName})",
                        )
                        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, uri)
                        if (intent.resolveActivity(context.packageManager) != null) {
                            context.startActivity(intent)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(stringResource(R.string.search_build_route))
                }
            }
        }
    }
}

@Composable
private fun ProximityGauge(score: Int, color: Color, rssi: Int) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(180.dp)) {
            val stroke = 16.dp.toPx()
            drawArc(
                color = PulseSurfaceVariant,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
                size = Size(size.width - stroke, size.height - stroke),
                topLeft = androidx.compose.ui.geometry.Offset(stroke / 2, stroke / 2),
            )
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 360f * (score / 100f),
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
                size = Size(size.width - stroke, size.height - stroke),
                topLeft = androidx.compose.ui.geometry.Offset(stroke / 2, stroke / 2),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "$rssi",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "dBm",
                style = MaterialTheme.typography.bodyMedium,
                color = PulseTextSecondary,
            )
        }
    }
}
