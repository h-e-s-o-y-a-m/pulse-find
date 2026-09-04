package com.azurgames.pulsefind.signal

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Rejects multipath-fading outliers from a raw RSSI stream before it ever
 * reaches the Kalman filter. Per the tech spec: indoor 2.4 GHz reflections
 * can swing a reading by ~10 dB at a fixed 1 m distance, so a single wild
 * sample must not move the estimate — it should be dropped instead.
 *
 * Holds the last [windowSize] accepted samples and rejects a new one if it
 * falls outside mean ± [sigmaThreshold] standard deviations of that window.
 */
class OutlierRejectingWindow(
    private val windowSize: Int = 10,
    private val sigmaThreshold: Double = 2.0,
    private val maxConsecutiveRejections: Int = 3,
) {
    private val buffer = ArrayDeque<Double>(windowSize)
    private var consecutiveRejections = 0

    /** Returns the sample if accepted, or null if rejected as an outlier. */
    fun accept(sample: Double): Double? {
        if (buffer.size < 3) {
            // Not enough history to judge — accept and start building stats.
            push(sample)
            return sample
        }

        val mean = buffer.average()
        val variance = buffer.sumOf { (it - mean) * (it - mean) } / buffer.size
        val stdDev = sqrt(variance)

        // A near-flat window (stdDev ~ 0) is exactly when a real multipath
        // spike is most obvious and most important to catch — a stationary
        // device's signal barely moves, so don't let the raw stdDev shrink
        // the rejection band to nothing. Floor it instead of bypassing the
        // check entirely.
        val effectiveStdDev = maxOf(stdDev, 0.5)
        if (abs(sample - mean) <= sigmaThreshold * effectiveStdDev) {
            push(sample)
            return sample
        }

        // The device may have genuinely walked out of range rather than hit
        // a transient fade — a fixed rejection band alone would lock onto a
        // stale baseline forever. If the "outlier" keeps recurring, treat it
        // as a real shift and let it in.
        consecutiveRejections++
        if (consecutiveRejections > maxConsecutiveRejections) {
            push(sample)
            return sample
        }
        return null
    }

    private fun push(sample: Double) {
        consecutiveRejections = 0
        if (buffer.size == windowSize) buffer.removeFirst()
        buffer.addLast(sample)
    }
}

/**
 * A scalar (1D) Kalman filter tracking the true RSSI level underneath
 * measurement noise, per the recursive estimator described in the tech
 * spec: state-covariance predict step, then a measurement-update step
 * driven by the Kalman gain.
 *
 * @param processNoise Q — how much the true signal is expected to drift
 *   between samples; tuned for a walking pace, not a stationary beacon.
 * @param measurementNoise R — sensor noise variance of the BLE radio chip.
 */
class KalmanRssiFilter(
    private val processNoise: Double = 0.6,
    private val measurementNoise: Double = 4.0,
    initialEstimate: Double? = null,
) {
    private var estimate: Double = initialEstimate ?: Double.NaN
    private var errorCovariance: Double = 1.0

    fun update(measurement: Double): Double {
        if (estimate.isNaN()) {
            estimate = measurement
            return estimate
        }

        // Predict.
        val predictedCovariance = errorCovariance + processNoise

        // Correct.
        val kalmanGain = predictedCovariance / (predictedCovariance + measurementNoise)
        estimate += kalmanGain * (measurement - estimate)
        errorCovariance = (1 - kalmanGain) * predictedCovariance

        return estimate
    }

    fun currentEstimate(): Double? = estimate.takeUnless { it.isNaN() }
}

/**
 * Full pipeline for one device's RSSI stream: outlier rejection then Kalman
 * smoothing. One instance per tracked device — the filter's internal state
 * (window + estimate) must not be shared across devices.
 */
class RssiProcessor(
    windowSize: Int = 10,
    sigmaThreshold: Double = 2.0,
    processNoise: Double = 0.6,
    measurementNoise: Double = 4.0,
) {
    private val outlierWindow = OutlierRejectingWindow(windowSize, sigmaThreshold)
    private val kalman = KalmanRssiFilter(processNoise, measurementNoise)

    /** Feeds one raw RSSI reading in; returns the smoothed estimate, or null if this sample was rejected as noise (the previous estimate still stands). */
    fun process(rawRssi: Int): Double? {
        val accepted = outlierWindow.accept(rawRssi.toDouble()) ?: return null
        return kalman.update(accepted)
    }

    fun currentEstimate(): Double? = kalman.currentEstimate()
}

/**
 * Maps a smoothed RSSI value to a 0..100 proximity score for the UI's
 * "Холодно — Тепло — Горячо" indicator. This is deliberately NOT a distance
 * estimate in meters — the tech spec is explicit that promising metric
 * accuracy from RSSI alone creates false expectations the radio physics
 * can't satisfy.
 *
 * Calibrated so -85 dBm (typical noise-floor/edge-of-range reading) maps to
 * 0%, and -40 dBm (device essentially in-hand) maps to 100%.
 */
fun rssiToProximityScore(smoothedRssi: Double, farRssi: Double = -85.0, nearRssi: Double = -40.0): Int {
    val clamped = smoothedRssi.coerceIn(farRssi, nearRssi)
    val normalized = (clamped - farRssi) / (nearRssi - farRssi)
    return (normalized * 100).toInt().coerceIn(0, 100)
}

enum class ProximityLevel { COLD, WARM, HOT }

/**
 * Score thresholds for the Cold/Warm/Hot bucketing — the single source of
 * truth for both [proximityLevelFor] and any UI that visually represents
 * the same bands (e.g. the active-search gauge's colored arcs and tick
 * marks). Keeping them here means the gauge can never silently drift out of
 * sync with the level a device is actually bucketed into.
 */
const val PROXIMITY_WARM_THRESHOLD = 35
const val PROXIMITY_HOT_THRESHOLD = 75

fun proximityLevelFor(score: Int): ProximityLevel = when {
    score >= PROXIMITY_HOT_THRESHOLD -> ProximityLevel.HOT
    score >= PROXIMITY_WARM_THRESHOLD -> ProximityLevel.WARM
    else -> ProximityLevel.COLD
}
