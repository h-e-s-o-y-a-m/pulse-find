package com.hes0yam.pulsefind.search

import android.bluetooth.BluetoothAdapter
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.VibrationEffect
import android.os.Vibrator
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hes0yam.pulsefind.R
import com.hes0yam.pulsefind.data.AppDatabase
import com.hes0yam.pulsefind.scan.BleDevice
import com.hes0yam.pulsefind.scan.isSignalFresh
import com.hes0yam.pulsefind.scan.signalAgeSeconds
import com.hes0yam.pulsefind.signal.PROXIMITY_HOT_THRESHOLD
import com.hes0yam.pulsefind.signal.PROXIMITY_WARM_THRESHOLD
import com.hes0yam.pulsefind.signal.ProximityLevel
import com.hes0yam.pulsefind.signal.proximityLevelFor
import com.hes0yam.pulsefind.ui.theme.PulseAmber
import com.hes0yam.pulsefind.ui.theme.PulseBackground
import com.hes0yam.pulsefind.ui.theme.PulseGreen
import com.hes0yam.pulsefind.ui.theme.PulseGreenBright
import com.hes0yam.pulsefind.ui.theme.PulseRed
import com.hes0yam.pulsefind.ui.theme.PulseSurface
import com.hes0yam.pulsefind.ui.theme.PulseSurfaceVariant
import com.hes0yam.pulsefind.ui.theme.PulseTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.isActive
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

@Composable
@OptIn(ExperimentalCoroutinesApi::class)
fun ActiveSearchScreen(device: BleDevice, onBack: () -> Unit) {
    val context = LocalContext.current

    val fmpClient = remember { FmpGattClient(context) }
    val soundSupport by fmpClient.support.collectAsStateWithLifecycle()

    var proximityScore by remember { mutableIntStateOf(device.proximityScore) }
    var proximityLevel by remember { mutableStateOf(device.proximityLevel) }
    var smoothedRssi by remember { mutableIntStateOf(device.smoothedRssi.toInt()) }
    var isDeviceFound by remember(device.address) { mutableStateOf(false) }
    var lastSignalAtElapsedRealtimeMillis by remember(device.address) { mutableLongStateOf(device.lastSeenAtElapsedRealtimeMillis) }
    var clockNowMillis by remember { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }

    LaunchedEffect(device.address) {
        while (isActive) {
            clockNowMillis = android.os.SystemClock.elapsedRealtime()
            delay(1000)
        }
    }

    val signalAge = signalAgeSeconds(clockNowMillis, lastSignalAtElapsedRealtimeMillis)
    val hasFreshSignal = isSignalFresh(clockNowMillis, lastSignalAtElapsedRealtimeMillis, SIGNAL_FRESH_FOR_SECONDS)

    DisposableEffect(device.address) {
        val adapter = BluetoothAdapter.getDefaultAdapter()
        val remote = adapter?.getRemoteDevice(device.address)
        remote?.let(fmpClient::connect)

        // Narrow the shared scanner to a hardware ScanFilter for just this
        // device while the user is homing in on it (per tech spec), then
        // widen back to "everything nearby" for the scan list on the way out.
        ActiveSearchService.sharedScanner?.let { scanner ->
            scanner.focusOn(device)
            scanner.restartWithFilter(device.address.takeIf { device.isBonded })
        }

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
    val scanner = ActiveSearchService.sharedScanner
    val liveDevices by (scanner?.devices
        ?: kotlinx.coroutines.flow.MutableStateFlow(emptyList()))
        .collectAsStateWithLifecycle()
    val focusedAddress by remember {
        ActiveSearchService.sharedScannerFlow.flatMapLatest { it?.focusedAddress ?: flowOf(null) }
    }.collectAsStateWithLifecycle(initialValue = device.address)

    LaunchedEffect(liveDevices, focusedAddress) {
        val liveDevice = liveDevices.firstOrNull { it.address == focusedAddress }
        if (liveDevice == null) {
            isDeviceFound = false
        } else {
            lastSignalAtElapsedRealtimeMillis = liveDevice.lastSeenAtElapsedRealtimeMillis
            if (liveDevice.proximityScore < DEVICE_FOUND_RESET_THRESHOLD) isDeviceFound = false
            proximityScore = liveDevice.proximityScore
            proximityLevel = liveDevice.proximityLevel
            smoothedRssi = liveDevice.smoothedRssi.toInt()
        }
    }

    LaunchedEffect(proximityScore >= DEVICE_FOUND_THRESHOLD, hasFreshSignal) {
        if (hasFreshSignal && proximityScore >= DEVICE_FOUND_THRESHOLD) {
            delay(DEVICE_FOUND_CONFIRMATION_MS)
            if (hasFreshSignal && proximityScore >= DEVICE_FOUND_RESET_THRESHOLD) isDeviceFound = true
        }
    }

    LaunchedEffect(hasFreshSignal) {
        if (!hasFreshSignal) isDeviceFound = false
    }

    val db = remember { AppDatabase.get(context) }
    val lastDetection by remember {
        db.detectionDao().observeLastForDevice(device.address)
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
            .background(Brush.verticalGradient(listOf(PulseBackground, Color(0xFF101D28))))
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.search_label), style = MaterialTheme.typography.labelSmall, color = PulseGreen, letterSpacing = 1.5.sp)
                Text(
                    text = device.displayName ?: stringResource(R.string.device_unknown),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(BorderStroke(1.dp, PulseSurfaceVariant), RoundedCornerShape(26.dp))
                .background(Brush.verticalGradient(listOf(PulseSurfaceVariant, PulseSurface)), RoundedCornerShape(26.dp))
                .padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ProximityGauge(score = proximityScore, rssi = smoothedRssi)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(levelLabelRes),
                style = MaterialTheme.typography.titleMedium,
                color = levelColor,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
            Text(
                text = when {
                    focusedAddress != device.address -> stringResource(R.string.search_address_followed)
                    !device.isBonded && !hasFreshSignal -> stringResource(R.string.search_address_lost)
                    !hasFreshSignal -> stringResource(R.string.search_signal_stale, signalAge)
                    signalAge == 0 -> stringResource(R.string.search_signal_now)
                    else -> stringResource(R.string.search_signal_age, signalAge)
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (hasFreshSignal) PulseTextSecondary else PulseAmber,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
            AnimatedVisibility(visible = isDeviceFound) {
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
        }

        Spacer(modifier = Modifier.height(32.dp))

        val canPlaySound = soundSupport == SoundAlertSupport.SUPPORTED
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(96.dp)
                .background(
                    if (canPlaySound) Brush.radialGradient(listOf(levelColor.copy(alpha = 0.85f), levelColor.copy(alpha = 0.35f)))
                    else Brush.radialGradient(listOf(PulseSurfaceVariant, PulseSurface)),
                    CircleShape,
                )
                .border(BorderStroke(1.dp, if (canPlaySound) levelColor.copy(alpha = 0.7f) else PulseSurfaceVariant), CircleShape)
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
                SoundAlertSupport.CHECKING -> stringResource(R.string.search_sound_checking)
                SoundAlertSupport.SUPPORTED -> stringResource(R.string.search_play_sound)
                SoundAlertSupport.UNSUPPORTED -> stringResource(R.string.search_sound_unsupported)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = PulseTextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(modifier = Modifier.height(28.dp))

        lastDetection?.let { detection ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PulseSurface, RoundedCornerShape(16.dp))
                    .border(BorderStroke(1.dp, PulseSurfaceVariant), RoundedCornerShape(16.dp))
                    .padding(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.search_last_location),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(6.dp))
                val locale = Locale(stringResource(R.string.ui_language))
                val formatted = remember(detection.timestampMillis, locale) {
                    SimpleDateFormat("dd MMM, HH:mm", locale).format(Date(detection.timestampMillis))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.LocationOn, contentDescription = null, tint = PulseTextSecondary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "$formatted · %.5f, %.5f".format(locale, detection.latitude, detection.longitude),
                        style = MaterialTheme.typography.bodyMedium,
                        color = PulseTextSecondary,
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = {
                        val uri = Uri.parse(
                            "geo:${detection.latitude},${detection.longitude}?q=${detection.latitude},${detection.longitude}(${Uri.encode(detection.deviceName)})",
                        )
                        val intent = Intent(Intent.ACTION_VIEW, uri)
                        // No resolveActivity() check: on Android 11+ package visibility
                        // hides map apps from it, so it would report none installed.
                        try {
                            context.startActivity(intent)
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(context, R.string.search_no_map_app, Toast.LENGTH_LONG).show()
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
private const val DEVICE_FOUND_RESET_THRESHOLD = 84
private const val DEVICE_FOUND_CONFIRMATION_MS = 1500L
private const val SIGNAL_FRESH_FOR_SECONDS = 4

// Geiger-counter cadence bounds: far away pulses about once a second,
// point-blank tightens to a near-continuous buzz.
private const val GEIGER_MAX_INTERVAL_MS = 1000L
private const val GEIGER_MIN_INTERVAL_MS = 120L
private const val GEIGER_PULSE_MS = 25L

/** How long we'll wait for a GATT capability probe before assuming no Find Me Profile. */
private const val FMP_CHECK_TIMEOUT_MS = 6000L

/**
 * A speedometer-style gauge: a dome arc split into red/amber/green bands
 * (weak → strong) with a tapered needle that eases toward the current
 * proximity score, a radial dial-face fill, inward-facing scale ticks, and
 * a soft glow behind the needle tip that breathes faster the closer the
 * device gets — the same "Geiger" cadence idea as the haptics, made
 * visible.
 */
@Composable
private fun ProximityGauge(score: Int, rssi: Int) {
    val animatedScore by animateFloatAsState(
        targetValue = score.toFloat(),
        animationSpec = tween(durationMillis = 500),
        label = "gaugeScore",
    )
    val level = proximityLevelFor(score)
    val levelColor = when (level) {
        ProximityLevel.HOT -> PulseGreenBright
        ProximityLevel.WARM -> PulseAmber
        ProximityLevel.COLD -> PulseRed
    }

    // Glow pulse tightens as the score climbs — mirrors GEIGER_MAX/MIN_INTERVAL_MS
    // below so the visual and haptic cadences read as the same signal.
    val glowPeriodMs = (GEIGER_MAX_INTERVAL_MS - (score / 100f) * (GEIGER_MAX_INTERVAL_MS - GEIGER_MIN_INTERVAL_MS))
        .toInt()
        .coerceIn(GEIGER_MIN_INTERVAL_MS.toInt(), GEIGER_MAX_INTERVAL_MS.toInt())
    val glowTransition = rememberInfiniteTransition(label = "gaugeGlow")
    val glowPhase by glowTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(glowPeriodMs, easing = FastOutSlowInEasing), repeatMode = RepeatMode.Reverse),
        label = "gaugeGlowPhase",
    )

    // BoxWithConstraints so the gauge can shrink on narrow phones (down to
    // a 320dp-wide screen minus padding still fits) instead of overflowing
    // — 122dp is the design radius on a normal-width phone, used as-is on
    // anything wide enough to afford it. Ticks now live inside the band
    // rather than radiating past it, so the only outward allowance left is
    // a small margin for the glow's soft edge.
    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val gaugeStroke = 18.dp
        val outerGlowMargin = 10.dp
        val pivotBottomClearance = 13.dp // room for the pivot hub below the dome
        val maxRadiusForWidth = maxWidth / 2 - gaugeStroke / 2 - outerGlowMargin
        val gaugeRadius = maxRadiusForWidth.coerceIn(84.dp, 122.dp)
        val halfExtent = gaugeRadius + gaugeStroke / 2 + outerGlowMargin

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

                // Dial face: a soft radial fill behind the whole dome so the
                // gauge reads as a physical instrument rather than lines
                // floating on the plain background.
                drawArc(
                    brush = Brush.radialGradient(
                        colors = listOf(PulseSurfaceVariant.copy(alpha = 0.9f), Color.Transparent),
                        center = pivot,
                        radius = radius + stroke / 2f,
                    ),
                    startAngle = 180f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = arcTopLeft,
                    size = arcSize,
                )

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
                // real speedometer face, but engraved just INSIDE the color
                // band instead of sticking out past it, with a small jewel dot
                // marking each major tick.
                val tickOuterRadius = radius - stroke / 2f - 4.dp.toPx()
                val minorTickLength = 10.dp.toPx()
                val majorTickLength = 18.dp.toPx()
                for (i in 0..20) {
                    val fraction = i / 20f
                    val isMajor = i % 5 == 0
                    val angleRad = Math.toRadians((180f + 180f * fraction).toDouble())
                    val cosA = cos(angleRad).toFloat()
                    val sinA = sin(angleRad).toFloat()
                    val tickLength = if (isMajor) majorTickLength else minorTickLength
                    val outer = Offset(pivot.x + tickOuterRadius * cosA, pivot.y + tickOuterRadius * sinA)
                    val inner = Offset(
                        pivot.x + (tickOuterRadius - tickLength) * cosA,
                        pivot.y + (tickOuterRadius - tickLength) * sinA,
                    )
                    drawLine(
                        color = GaugeTickColor.copy(alpha = if (isMajor) 0.7f else 0.35f),
                        start = outer,
                        end = inner,
                        strokeWidth = if (isMajor) 2.dp.toPx() else 1.dp.toPx(),
                    )
                    if (isMajor) {
                        drawCircle(color = GaugeTickColor.copy(alpha = 0.7f), radius = 2.dp.toPx(), center = inner)
                    }
                }

                // Needle: sweeps from due-left (0%, weakest) to due-right (100%, strongest).
                val needleAngleDeg = 180f + 180f * (animatedScore / 100f)
                val needleAngleRad = Math.toRadians(needleAngleDeg.toDouble())
                val needleLength = tickOuterRadius - majorTickLength - 8.dp.toPx()
                val needleEnd = Offset(
                    x = pivot.x + needleLength * cos(needleAngleRad).toFloat(),
                    y = pivot.y + needleLength * sin(needleAngleRad).toFloat(),
                )

                // Glow behind the tip — breathes via glowPhase, colored to the
                // current Cold/Warm/Hot band so it visually agrees with the
                // arc the needle is pointing into.
                val glowAlpha = 0.15f + 0.35f * glowPhase
                val glowRadius = (10.dp.toPx()) + 6.dp.toPx() * glowPhase
                drawCircle(color = levelColor.copy(alpha = glowAlpha), radius = glowRadius, center = needleEnd)

                // Tapered dart-shaped needle with a short counterweight tail,
                // rather than a plain line — reads more like a real instrument
                // needle.
                val perpAngleRad = needleAngleRad + Math.PI / 2
                val perpCos = cos(perpAngleRad).toFloat()
                val perpSin = sin(perpAngleRad).toFloat()
                val baseHalfWidth = 5.dp.toPx()
                val baseLeft = Offset(pivot.x + baseHalfWidth * perpCos, pivot.y + baseHalfWidth * perpSin)
                val baseRight = Offset(pivot.x - baseHalfWidth * perpCos, pivot.y - baseHalfWidth * perpSin)
                val needlePath = Path().apply {
                    moveTo(baseLeft.x, baseLeft.y)
                    lineTo(needleEnd.x, needleEnd.y)
                    lineTo(baseRight.x, baseRight.y)
                    close()
                }
                drawPath(needlePath, color = GaugeNeedleColor)

                val tailLength = 16.dp.toPx()
                val tailEnd = Offset(
                    x = pivot.x - tailLength * cos(needleAngleRad).toFloat(),
                    y = pivot.y - tailLength * sin(needleAngleRad).toFloat(),
                )
                drawLine(color = GaugeNeedleColor, start = pivot, end = tailEnd, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)

                // Hub — two concentric circles for a small "screwed-down" look.
                drawCircle(color = GaugeNeedleColor, radius = 7.dp.toPx(), center = pivot)
                drawCircle(color = PulseSurfaceVariant, radius = 3.dp.toPx(), center = pivot)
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
