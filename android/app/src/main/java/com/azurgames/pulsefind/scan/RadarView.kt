package com.azurgames.pulsefind.scan

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.azurgames.pulsefind.signal.ProximityLevel
import com.azurgames.pulsefind.ui.theme.PulseAmber
import com.azurgames.pulsefind.ui.theme.PulseGreen
import com.azurgames.pulsefind.ui.theme.PulseGreenBright
import com.azurgames.pulsefind.ui.theme.PulseRed
import com.azurgames.pulsefind.ui.theme.PulseSurfaceVariant
import kotlin.math.cos
import kotlin.math.sin

/**
 * The scan screen's radar — a rotating sweep, outward-pulsing rings, and a
 * blip per currently visible device, positioned by a stable per-address
 * angle and a radius driven by [BleDevice.proximityScore] (closer device =
 * closer to center). Purely decorative/derived from data already in
 * [BleDevice] — no new scanning behavior.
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

    Box(modifier = modifier.size(180.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(180.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = size.minDimension / 2f

            // Static ring guides, like a real radar scope.
            listOf(0.35f, 0.65f, 1f).forEach { fraction ->
                drawCircle(
                    color = PulseSurfaceVariant,
                    radius = maxRadius * fraction,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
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

                // Rotating sweep wedge, like a classic radar scan line.
                rotate(degrees = sweepAngle, pivot = center) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Transparent,
                                PulseGreen.copy(alpha = 0.05f),
                                PulseGreen.copy(alpha = 0.45f),
                            ),
                            center = center,
                        ),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = true,
                        topLeft = Offset(center.x - maxRadius, center.y - maxRadius),
                        size = androidx.compose.ui.geometry.Size(maxRadius * 2, maxRadius * 2),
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
                    drawCircle(color = blipColor.copy(alpha = 0.25f), radius = 9.dp.toPx() * blipPulse, center = blipCenter)
                    drawCircle(color = blipColor, radius = 4.dp.toPx(), center = blipCenter)
                }
            }
        }

        Icon(
            imageVector = Icons.Filled.Bluetooth,
            contentDescription = null,
            tint = PulseGreen,
            modifier = Modifier.size(40.dp),
        )
    }
}
