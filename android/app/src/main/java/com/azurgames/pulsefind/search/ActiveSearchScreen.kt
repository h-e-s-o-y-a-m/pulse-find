package com.azurgames.pulsefind.search

import android.bluetooth.BluetoothAdapter
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.filled.CheckCircle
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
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
import com.azurgames.pulsefind.signal.PROXIMITY_HOT_THRESHOLD
import com.azurgames.pulsefind.signal.PROXIMITY_WARM_THRESHOLD
import com.azurgames.pulsefind.signal.ProximityLevel
import com.azurgames.pulsefind.ui.theme.PulseAmber
import com.azurgames.pulsefind.ui.theme.PulseGreenBright
import com.azurgames.pulsefind.ui.theme.PulseRed
import com.azurgames.pulsefind.ui.theme.PulseSurface
import com.azurgames.pulsefind.ui.theme.PulseSurfaceVariant
import com.azurgames.pulsefind.ui.theme.PulseTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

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

        // Narrow the shared scanner to a hardware ScanFilter for just this
        // device while the user is homing in on it (per tech spec), then
        // widen back to "everything nearby" for the scan list on the way out.
        ActiveSearchService.sharedScanner?.restartWithFilter(device.address)

        onDispose {
            fmpClient.disconnect()
            ActiveSearchService.sharedScanner?.restartWithFilter(null)
        }
    }

    LaunchedEffect(device.address) {
        delay(FMP_CHECK_TIMEOUT_MS)
        fmpClient.timeoutIfStillChecking()
    }

    // Geiger-counter-style haptic feedback: pulse cadence tightens as the
    // proximity score climbs, per the tech spec's "адаптивная виброотдача".
    val latestScore = rememberUpdatedState(proximityScore)
    val vibrator = remember { context.getSystemService(Vibrator::class.java) }
    LaunchedEffect(Unit) {
        while (isActive) {
            val score = latestScore.value
            val intervalMs = (GEIGER_MAX_INTERVAL_MS - (score / 100f) * (GEIGER_MAX_INTERVAL_MS - GEIGER_MIN_INTERVAL_MS))
                .toLong()
                .coerceIn(GEIGER_MIN_INTERVAL_MS, GEIGER_MAX_INTERVAL_MS)
            vibrator?.vibrate(VibrationEffect.createOneShot(GEIGER_PULSE_MS, VibrationEffect.DEFAULT_AMPLITUDE))
            delay(intervalMs)
        }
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

    // Scrollable: the gauge + found badge + sound button + last-location
    // card add up to more height than a fixed Column can guarantee on a
    // short viewport (small devices, or split-screen multitasking) — this
    // used to just clip silently with no way to reach whatever fell below.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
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

        ProximityGauge(score = proximityScore, rssi = smoothedRssi)

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(levelLabelRes),
            style = MaterialTheme.typography.titleMedium,
            color = levelColor,
            modifier = Modifier.fillMaxWidth(),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )

        AnimatedVisibility(visible = proximityScore >= DEVICE_FOUND_THRESHOLD) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = PulseGreenBright, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.search_device_found),
                    style = MaterialTheme.typography.titleMedium,
                    color = PulseGreenBright,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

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

/** Score at/above which we consider the hunt over — matches the mockup's "Устройство найдено!" state. */
private const val DEVICE_FOUND_THRESHOLD = 90

// Geiger-counter cadence bounds: far away pulses about once a second,
// point-blank tightens to a near-continuous buzz.
private const val GEIGER_MAX_INTERVAL_MS = 1000L
private const val GEIGER_MIN_INTERVAL_MS = 120L
private const val GEIGER_PULSE_MS = 25L

/** How long we'll wait for a GATT capability probe before assuming no Find Me Profile. */
private const val FMP_CHECK_TIMEOUT_MS = 6000L

/**
 * A speedometer-style gauge: a dome arc split into red/amber/green bands
 * (weak → strong) with a needle that eases toward the current proximity
 * score, mirroring the mockup's SoundPulse Pro screen rather than a plain
 * circular progress ring.
 */
@Composable
private fun ProximityGauge(score: Int, rssi: Int) {
    val animatedScore by animateFloatAsState(
        targetValue = score.toFloat(),
        animationSpec = tween(durationMillis = 500),
        label = "gaugeScore",
    )

    // BoxWithConstraints so the gauge can shrink on narrow phones (down to
    // a 320dp-wide screen minus padding still fits) instead of overflowing
    // — 122dp is the design radius on a normal-width phone, used as-is on
    // anything wide enough to afford it.
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val gaugeStroke = 18.dp
        val tickClearance = 15.dp // 3dp gap + 12dp longest (major) tick
        val pivotBottomClearance = 13.dp // room for the pivot dot below the dome
        val maxRadiusForWidth = maxWidth / 2 - gaugeStroke / 2 - tickClearance
        val gaugeRadius = maxRadiusForWidth.coerceIn(84.dp, 122.dp)
        val halfExtent = gaugeRadius + gaugeStroke / 2 + tickClearance

    // Sequential layout on purpose: the readout used to be positioned with
    // a hand-picked padding-top offset meant to clear the pivot, and a
    // gauge width/height tweak silently made it start overlapping the
    // needle's pivot dot again. Stacking the canvas and the text in a
    // plain Column means there is no overlap to re-break.
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(
            modifier = Modifier
                .width(halfExtent * 2)
                .height(halfExtent + pivotBottomClearance),
        ) {
            val stroke = gaugeStroke.toPx()
            val radius = gaugeRadius.toPx()
            val pivot = Offset(size.width / 2f, halfExtent.toPx())
            val arcTopLeft = Offset(pivot.x - radius, pivot.y - radius)
            val arcSize = Size(radius * 2, radius * 2)

            // Three color bands, weak (red) to strong (green) — sized to
            // the exact same PROXIMITY_WARM_THRESHOLD/PROXIMITY_HOT_THRESHOLD
            // cut points that proximityLevelFor() buckets on, so the gauge
            // can never show green for a score the rest of the app still
            // treats as merely "Тепло".
            val redSweep = 180f * (PROXIMITY_WARM_THRESHOLD / 100f)
            val amberSweep = 180f * ((PROXIMITY_HOT_THRESHOLD - PROXIMITY_WARM_THRESHOLD) / 100f)
            val greenSweep = 180f - redSweep - amberSweep
            drawArc(
                color = PulseRed,
                startAngle = 180f,
                sweepAngle = redSweep,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
                topLeft = arcTopLeft,
                size = arcSize,
            )
            drawArc(
                color = PulseAmber,
                startAngle = 180f + redSweep,
                sweepAngle = amberSweep,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
                topLeft = arcTopLeft,
                size = arcSize,
            )
            drawArc(
                color = PulseGreenBright,
                startAngle = 180f + redSweep + amberSweep,
                sweepAngle = greenSweep,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
                topLeft = arcTopLeft,
                size = arcSize,
            )

            // Scale divisions, minor every 5% and major every 25% — like a
            // real speedometer face — radiating just outside the color bands.
            val tickBaseRadius = radius + stroke / 2f + 3.dp.toPx()
            val minorTickLength = 6.dp.toPx()
            val majorTickLength = 12.dp.toPx()
            for (i in 0..20) {
                val fraction = i / 20f
                val isMajor = i % 5 == 0
                val angleRad = Math.toRadians((180f + 180f * fraction).toDouble())
                val cosA = cos(angleRad).toFloat()
                val sinA = sin(angleRad).toFloat()
                val tickLength = if (isMajor) majorTickLength else minorTickLength
                val start = Offset(pivot.x + tickBaseRadius * cosA, pivot.y + tickBaseRadius * sinA)
                val end = Offset(pivot.x + (tickBaseRadius + tickLength) * cosA, pivot.y + (tickBaseRadius + tickLength) * sinA)
                drawLine(
                    color = GaugeTickColor.copy(alpha = if (isMajor) 0.6f else 0.3f),
                    start = start,
                    end = end,
                    strokeWidth = if (isMajor) 2.dp.toPx() else 1.dp.toPx(),
                )
            }

            // Needle: sweeps from due-left (0%, weakest) to due-right (100%, strongest).
            val needleAngleDeg = 180f + 180f * (animatedScore / 100f)
            val needleAngleRad = Math.toRadians(needleAngleDeg.toDouble())
            val needleLength = radius - stroke - 10.dp.toPx()
            val needleEnd = Offset(
                x = pivot.x + needleLength * cos(needleAngleRad).toFloat(),
                y = pivot.y + needleLength * sin(needleAngleRad).toFloat(),
            )
            drawLine(
                color = GaugeNeedleColor,
                start = pivot,
                end = needleEnd,
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawCircle(color = GaugeNeedleColor, radius = 7.dp.toPx(), center = pivot)
        }

        Spacer(modifier = Modifier.height(18.dp))

        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = "$rssi",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "dBm",
                style = MaterialTheme.typography.bodyMedium,
                color = PulseTextSecondary,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
    }
    }
}

private val GaugeNeedleColor = Color(0xFFE7EEF0)
private val GaugeTickColor = Color(0xFFE7EEF0)
