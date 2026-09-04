package com.azurgames.pulsefind.signal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RssiFilterTest {

    @Test
    fun `outlier window rejects a single wild spike`() {
        val window = OutlierRejectingWindow(windowSize = 10, sigmaThreshold = 2.0)
        // Build up a stable baseline around -60 dBm with realistic +-1 dB jitter.
        val baseline = listOf(-60.0, -60.0, -60.0, -60.0, -60.0, -60.0, -60.0, -60.5, -59.6, -60.7)
        baseline.forEach { assertEquals(it, window.accept(it)) }

        // A multipath-fading dropout to -90 dBm should be rejected as noise.
        assertEquals(null, window.accept(-90.0))

        // A sample consistent with the baseline is accepted right after.
        assertEquals(-60.0, window.accept(-60.0))
    }

    @Test
    fun `outlier window accepts a genuine sustained shift`() {
        val window = OutlierRejectingWindow(windowSize = 10, sigmaThreshold = 2.0)
        repeat(9) { window.accept(-60.0) }

        // The user actually walked away — repeated low readings should
        // eventually be accepted rather than rejected forever.
        var accepted = false
        repeat(15) {
            if (window.accept(-80.0) != null) accepted = true
        }
        assertTrue("a sustained shift must eventually be accepted", accepted)
    }

    @Test
    fun `kalman filter converges toward a noisy but stable signal`() {
        val kalman = KalmanRssiFilter(processNoise = 0.6, measurementNoise = 4.0)
        val noisySamples = listOf(-60.0, -63.0, -58.0, -61.0, -59.0, -62.0, -60.0, -61.0)
        var last = 0.0
        noisySamples.forEach { last = kalman.update(it) }

        assertTrue("estimate should settle near the true -60 dBm level", kotlin.math.abs(last - -60.0) < 3.0)
    }

    @Test
    fun `kalman filter smooths faster than raw jitter`() {
        val kalman = KalmanRssiFilter(processNoise = 0.6, measurementNoise = 4.0)
        val first = kalman.update(-60.0)
        val jumpEstimate = kalman.update(-90.0)

        // One noisy sample should not immediately drag the estimate all the
        // way to the new raw value — that's the whole point of filtering.
        assertTrue(kotlin.math.abs(jumpEstimate - first) < kotlin.math.abs(-90.0 - first))
    }

    @Test
    fun `rssi to proximity score is monotonic and clamped`() {
        assertEquals(0, rssiToProximityScore(-100.0))
        assertEquals(100, rssiToProximityScore(-20.0))
        assertEquals(0, rssiToProximityScore(-85.0))
        assertEquals(100, rssiToProximityScore(-40.0))

        val far = rssiToProximityScore(-80.0)
        val near = rssiToProximityScore(-50.0)
        assertTrue(near > far)
    }

    @Test
    fun `proximity level buckets match score`() {
        assertEquals(ProximityLevel.COLD, proximityLevelFor(10))
        assertEquals(ProximityLevel.WARM, proximityLevelFor(50))
        assertEquals(ProximityLevel.HOT, proximityLevelFor(90))
    }

    @Test
    fun `proximity level buckets are exact at their threshold boundaries`() {
        // The gauge's colored arcs are sized directly off these two
        // constants (see ActiveSearchScreen.ProximityGauge) — an
        // off-by-one here would make the visual band disagree with the
        // Cold/Warm/Hot label shown right next to it.
        assertEquals(ProximityLevel.COLD, proximityLevelFor(PROXIMITY_WARM_THRESHOLD - 1))
        assertEquals(ProximityLevel.WARM, proximityLevelFor(PROXIMITY_WARM_THRESHOLD))
        assertEquals(ProximityLevel.WARM, proximityLevelFor(PROXIMITY_HOT_THRESHOLD - 1))
        assertEquals(ProximityLevel.HOT, proximityLevelFor(PROXIMITY_HOT_THRESHOLD))
    }

    @Test
    fun `proximity thresholds are ordered and within score range`() {
        assertTrue(PROXIMITY_WARM_THRESHOLD in 0..100)
        assertTrue(PROXIMITY_HOT_THRESHOLD in 0..100)
        assertTrue(PROXIMITY_WARM_THRESHOLD < PROXIMITY_HOT_THRESHOLD)
    }

    @Test
    fun `rssi processor rejects outlier but keeps prior smoothed estimate available`() {
        val processor = RssiProcessor()
        repeat(8) { processor.process(-60) }
        val beforeSpike = processor.currentEstimate()

        val duringSpike = processor.process(-95) // should be rejected -> null
        assertEquals(null, duringSpike)
        assertEquals(beforeSpike, processor.currentEstimate())
    }
}
