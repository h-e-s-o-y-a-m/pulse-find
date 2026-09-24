package com.hes0yam.pulsefind.signal

import kotlin.math.abs

/**
 * Rejects multipath-fading outliers from a raw RSSI stream before it ever
 * reaches the Kalman filter. Per the tech spec: indoor 2.4 GHz reflections
 * can swing a reading by ~10 dB at a fixed 1 m distance, so a single wild
 * sample must not move the estimate — it should be dropped instead.
 *
 * Holds accepted samples and uses the median absolute deviation (MAD), which
 * remains stable when the window contains occasional large fades.
 */
class OutlierRejectingWindow(
    private val windowSize: Int = 10,
    private val sigmaThreshold: Double = 2.0,
    private val maxConsecutiveRejections: Int = 3,
) {
    init {
        require(windowSize > 0) { "windowSize must be positive" }
        require(sigmaThreshold.isFinite() && sigmaThreshold > 0.0) { "sigmaThreshold must be finite and positive" }
        require(maxConsecutiveRejections > 0) { "maxConsecutiveRejections must be positive" }
    }

    private val buffer = ArrayDeque<Double>(windowSize)
    private var shiftCandidate: Double? = null
    private var shiftCandidateCount = 0

    /** Returns the sample if accepted, or null if rejected as an outlier. */
    fun accept(sample: Double): Double? {
        if (!sample.isFinite()) return null
        if (buffer.size < 3) {
            // Not enough history to judge — accept and start building stats.
            push(sample)
            return sample
        }

        val median = median(buffer)
        val deviations = buffer.map { abs(it - median) }
        val mad = median(deviations)
        // 1.4826 converts MAD to a normal-distribution-equivalent sigma.
        // Keep a practical floor so a flat RSSI stream still tolerates small
        // radio quantization changes while rejecting large fades.
        val robustSpread = maxOf(1.4826 * mad, 1.5)
        if (abs(sample - median) <= sigmaThreshold * robustSpread) {
            push(sample)
            return sample
        }

        // A real movement creates a new cluster. Admit it once several
        // consecutive outliers agree, instead of waiting for an arbitrary
        // number of identical outliers or locking to the old baseline.
        // Compare with the previous candidate rather than its average: a
        // steady walk can move the signal by several dB per advertisement.
        if (shiftCandidate != null && abs(sample - shiftCandidate!!) <= maxOf(6.0, robustSpread * 2.0)) {
            shiftCandidate = sample
            shiftCandidateCount++
        } else {
            shiftCandidate = sample
            shiftCandidateCount = 1
        }
        if (shiftCandidateCount > maxConsecutiveRejections) {
            push(sample)
            return sample
        }
        return null
    }

    private fun push(sample: Double) {
        shiftCandidate = null
        shiftCandidateCount = 0
        if (buffer.size == windowSize) buffer.removeFirst()
        buffer.addLast(sample)
    }

    private fun median(values: Iterable<Double>): Double {
        val sorted = values.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 0) (sorted[middle - 1] + sorted[middle]) / 2.0 else sorted[middle]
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
    init {
        require(processNoise.isFinite() && processNoise > 0.0) { "processNoise must be finite and positive" }
        require(measurementNoise.isFinite() && measurementNoise > 0.0) { "measurementNoise must be finite and positive" }
        require(initialEstimate == null || initialEstimate.isFinite()) { "initialEstimate must be finite" }
    }

    private var estimate: Double = initialEstimate ?: Double.NaN
    private var errorCovariance: Double = 1.0

    fun update(measurement: Double, elapsedSeconds: Double = 1.0): Double {
        require(measurement.isFinite()) { "measurement must be finite" }
        if (estimate.isNaN()) {
            estimate = measurement
            return estimate
        }

        // Predict.
        val safeElapsedSeconds = if (elapsedSeconds.isFinite()) elapsedSeconds.coerceIn(0.05, 10.0) else 1.0
        val predictedCovariance = errorCovariance + processNoise * safeElapsedSeconds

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
    private var lastAcceptedAtMillis: Long? = null

    /** Feeds one raw RSSI reading in; returns the smoothed estimate, or null if this sample was rejected as noise (the previous estimate still stands). */
    fun process(rawRssi: Int, elapsedRealtimeMillis: Long? = null): Double? {
        if (rawRssi !in MIN_VALID_RSSI..MAX_VALID_RSSI) return null
        val accepted = outlierWindow.accept(rawRssi.toDouble()) ?: return null
        val timestamp = elapsedRealtimeMillis?.takeIf { it >= 0L }
        val previous = lastAcceptedAtMillis
        val elapsedSeconds = if (previous != null && timestamp != null) {
            (timestamp - previous).coerceAtLeast(0L) / 1000.0
        } else 1.0
        if (timestamp != null) lastAcceptedAtMillis = timestamp
        return kalman.update(accepted, elapsedSeconds)
    }

    fun currentEstimate(): Double? = kalman.currentEstimate()

    companion object {
        const val MIN_VALID_RSSI = -127
        const val MAX_VALID_RSSI = 20
    }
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
    require(smoothedRssi.isFinite()) { "smoothedRssi must be finite" }
    require(farRssi.isFinite() && nearRssi.isFinite() && nearRssi > farRssi) { "nearRssi must be finite and greater than farRssi" }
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
