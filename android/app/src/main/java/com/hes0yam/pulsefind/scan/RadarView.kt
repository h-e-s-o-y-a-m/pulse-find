package com.hes0yam.pulsefind.scan

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hes0yam.pulsefind.R
import com.hes0yam.pulsefind.signal.ProximityLevel
import com.hes0yam.pulsefind.ui.theme.PulseAmber
import com.hes0yam.pulsefind.ui.theme.PulseGreen
import com.hes0yam.pulsefind.ui.theme.PulseGreenBright
import com.hes0yam.pulsefind.ui.theme.PulseRed
import com.hes0yam.pulsefind.ui.theme.PulseSurfaceVariant
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

private val RADAR_SIZE_MAX = 200.dp
private val RADAR_SIZE_MIN = 150.dp

/**
 * The scan screen's radar — a rotating sweep with a bright comet head, a
 * slow counter-rotating crosshair, outward-pulsing rings, perimeter tick
 * marks, and a blip per currently visible device (stable per-address angle,
 * radius driven by [BleDevice.proximityScore], and a spring pop-in the
 * first time a device appears). Purely decorative/derived from data already
 * in [BleDevice] — no new scanning behavior.
 */
@Composable
fun RadarView(
    devices: List<BleDevice>,
    isScanning: Boolean,
    modifier: Modifier = Modifier,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "radar")

    val sweepAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing)),
        label = "sweepAngle",
    )
    val crosshairAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = -360f,
        animationSpec = infiniteRepeatable(tween(24000, easing = LinearEasing)),
        label = "crosshairAngle",
    )
    val pulsePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing)),
        label = "pulsePhase",
    )
    val blipPulse by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(700, easing = LinearEasing), repeatMode = RepeatMode.Reverse),
        label = "blipPulse",
    )
    val centerBreath by infiniteTransition.animateFloat(
        initialValue = if (isScanning) 0.94f else 1f,
        targetValue = if (isScanning) 1.08f else 1f,
        animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), repeatMode = RepeatMode.Reverse),
        label = "centerBreath",
    )

    // Every device gets a spring pop-in the first time it's seen, tracked by
    // address so it only plays once rather than on every recomposition.
    val blipScales = remember { mutableStateMapOf<String, Animatable<Float, AnimationVector1D>>() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(devices) {
        val currentAddresses = devices.map { it.address }.toSet()
        currentAddresses.forEach { address ->
            if (!blipScales.containsKey(address)) {
                val entrance = Animatable(0f)
                blipScales[address] = entrance
                scope.launch {
                    entrance.animateTo(
                        1f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
                    )
                }
            }
        }
        blipScales.keys.filterNot { it in currentAddresses }.forEach { blipScales.remove(it) }
    }

    val radarDescription = when {
        !isScanning -> stringResource(R.string.radar_stopped_description)
        devices.isEmpty() -> stringResource(R.string.radar_empty_description)
        else -> stringResource(R.string.radar_devices_description, devices.size)
    }

    BoxWithConstraints(modifier = modifier) {
        // Shrinks on narrow phones, caps out on tablets/foldables instead
        // of either overflowing or looking lost in a sea of empty space.
        val radarSize = maxWidth.coerceIn(RADAR_SIZE_MIN, RADAR_SIZE_MAX)

        Box(
            modifier = Modifier
                .size(radarSize)
                .semantics { contentDescription = radarDescription },
            contentAlignment = Alignment.Center,
        ) {
        Canvas(modifier = Modifier.size(radarSize)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = size.minDimension / 2f * 0.86f // leave room for perimeter ticks

            // Perimeter tick marks — a technical, instrument-panel touch
            // around the outermost guide ring.
            val tickCount = 36
            for (i in 0 until tickCount) {
                val isMajor = i % 3 == 0
                val angleRad = Math.toRadians((i * 360f / tickCount).toDouble())
                val cosA = cos(angleRad).toFloat()
                val sinA = sin(angleRad).toFloat()
                val innerR = maxRadius * (if (isMajor) 1.04f else 1.07f)
                val outerR = maxRadius * 1.1f
                drawLine(
                    color = PulseSurfaceVariant.copy(alpha = if (isMajor) 0.9f else 0.5f),
                    start = Offset(center.x + innerR * cosA, center.y + innerR * sinA),
                    end = Offset(center.x + outerR * cosA, center.y + outerR * sinA),
                    strokeWidth = if (isMajor) 1.6.dp.toPx() else 1.dp.toPx(),
                )
            }

            // Static ring guides, like a real radar scope.
            listOf(0.35f, 0.65f, 1f).forEach { fraction ->
                drawCircle(
                    color = PulseSurfaceVariant,
                    radius = maxRadius * fraction,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }

            // Slow counter-rotating crosshair — subtle depth cue independent
            // of the faster sweep, like a bearing compass under the scan.
            rotate(degrees = crosshairAngle, pivot = center) {
                for (spoke in 0 until 4) {
                    val angleRad = Math.toRadians((spoke * 90f).toDouble())
                    val cosA = cos(angleRad).toFloat()
                    val sinA = sin(angleRad).toFloat()
                    drawLine(
                        color = PulseGreen.copy(alpha = 0.10f),
                        start = center,
                        end = Offset(center.x + maxRadius * cosA, center.y + maxRadius * sinA),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
            }

            if (isScanning) {
                // Outward-pulsing rings, staggered by phase, fading as they expand —
                // three copies of the same animated progress 120° apart in time.
                repeat(3) { index ->
                    val phase = (pulsePhase + index / 3f) % 1f
                    drawCircle(
                        color = PulseGreen.copy(alpha = (1f - phase) * 0.35f),
                        radius = maxRadius * phase,
                        center = center,
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }

                // Rotating sweep wedge with a long soft tail…
                rotate(degrees = sweepAngle, pivot = center) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Transparent,
                                PulseGreen.copy(alpha = 0.04f),
                                PulseGreen.copy(alpha = 0.12f),
                                PulseGreen.copy(alpha = 0.28f),
                                PulseGreen.copy(alpha = 0.5f),
                            ),
                            center = center,
                        ),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = true,
                        topLeft = Offset(center.x - maxRadius, center.y - maxRadius),
                        size = Size(maxRadius * 2, maxRadius * 2),
                    )
                    // …and a bright comet head right at the leading edge.
                    drawArc(
                        color = PulseGreenBright.copy(alpha = 0.85f),
                        startAngle = -4f,
                        sweepAngle = 4f,
                        useCenter = false,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                        topLeft = Offset(center.x - maxRadius, center.y - maxRadius),
                        size = Size(maxRadius * 2, maxRadius * 2),
                    )
                }

                devices.forEach { device ->
                    val angleDegrees = (device.address.hashCode().mod(360)).toFloat()
                    val radiusFraction = (1f - device.proximityScore / 100f).coerceIn(0.18f, 0.92f)
                    val angleRad = Math.toRadians(angleDegrees.toDouble())
                    val blipCenter = Offset(
                        x = center.x + maxRadius * radiusFraction * cos(angleRad).toFloat(),
                        y = center.y + maxRadius * radiusFraction * sin(angleRad).toFloat(),
                    )
                    val blipColor = when (device.proximityLevel) {
                        ProximityLevel.HOT -> PulseGreenBright
                        ProximityLevel.WARM -> PulseAmber
                        ProximityLevel.COLD -> PulseRed
                    }
                    val entrance = blipScales[device.address]?.value ?: 1f
                    drawCircle(
                        color = blipColor.copy(alpha = 0.25f),
                        radius = 9.dp.toPx() * blipPulse * entrance,
                        center = blipCenter,
                    )
                    drawCircle(color = blipColor, radius = 4.dp.toPx() * entrance, center = blipCenter)
                }
            }
        }

        Icon(
            imageVector = Icons.Filled.Bluetooth,
            contentDescription = null,
            tint = PulseGreen,
            modifier = Modifier
                .size(40.dp)
                .scale(if (isScanning) centerBreath else 1f),
        )
        }
    }
}
