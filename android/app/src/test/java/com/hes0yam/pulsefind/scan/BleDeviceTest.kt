package com.hes0yam.pulsefind.scan

import com.hes0yam.pulsefind.signal.ProximityLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BleDeviceTest {

    private fun device(address: String, rssi: Double, name: String? = null, bonded: Boolean = false) = BleDevice(
        address = address,
        name = name,
        rawRssi = rssi.toInt(),
        smoothedRssi = rssi,
        proximityScore = 0,
        proximityLevel = ProximityLevel.COLD,
        isBonded = bonded,
        lastSeenAtElapsedRealtimeMillis = 0L,
    )

    @Test
    fun `new address is appended`() {
        val result = emptyList<BleDevice>().upsertSorted(device("AA:BB", -60.0))
        assertEquals(listOf("AA:BB"), result.map { it.address })
    }

    @Test
    fun `existing address is replaced, not duplicated`() {
        val original = listOf(device("AA:BB", -60.0, name = "Old"))
        val updated = original.upsertSorted(device("AA:BB", -50.0, name = "New"))

        assertEquals(1, updated.size)
        assertEquals("New", updated.single().name)
        assertEquals(-50.0, updated.single().smoothedRssi, 0.0)
    }

    @Test
    fun `result is sorted strongest signal first`() {
        val list = emptyList<BleDevice>()
            .upsertSorted(device("weak", -80.0))
            .upsertSorted(device("strong", -40.0))
            .upsertSorted(device("mid", -60.0))

        assertEquals(listOf("strong", "mid", "weak"), list.map { it.address })
    }

    @Test
    fun `updating one device does not reorder or drop the others`() {
        val list = listOf(device("a", -40.0), device("b", -50.0), device("c", -60.0))
            .upsertSorted(device("c", -30.0)) // "c" is now the strongest

        assertEquals(listOf("c", "a", "b"), list.map { it.address })
        assertEquals(3, list.size)
    }

    @Test
    fun `freshness boundary is exact and monotonic`() {
        assertEquals(4, signalAgeSeconds(5_000, 1_000))
        assertEquals(5, signalAgeSeconds(5_001, 1_000))
        assertTrue(isSignalFresh(5_000, 1_000, 4))
        assertFalse(isSignalFresh(5_001, 1_000, 4))
        assertTrue(isSignalFresh(900, 1_000, 0)) // a future timestamp is treated as age zero
        assertFalse(isSignalFresh(1_001, 1_000, 0))
        assertEquals(Int.MAX_VALUE, signalAgeSeconds(Long.MAX_VALUE, 0L))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `negative freshness interval is rejected`() {
        isSignalFresh(1_000, 0, -1)
    }

    @Test
    fun `advertisement fingerprint requires a name and identifying payload`() {
        assertNull(makeAdvertisementFingerprint(null, emptyList(), listOf("1:aa"), emptyList()))
        assertNull(makeAdvertisementFingerprint("   ", emptyList(), listOf("1:aa"), emptyList()))
        assertNull(makeAdvertisementFingerprint("tracker", listOf("common-service"), emptyList(), emptyList()))
        assertEquals(
            "tracker|common-service|1:aa|",
            makeAdvertisementFingerprint(" Tracker ", listOf("common-service"), listOf("1:aa"), emptyList()),
        )
        assertTrue(
            makeAdvertisementFingerprint("tracker", emptyList(), listOf("1:aa"), emptyList()) !=
                makeAdvertisementFingerprint("tracker", emptyList(), listOf("1:bb"), emptyList()),
        )
    }

    @Test
    fun `address rotation follows only a unique exact fingerprint`() {
        assertTrue(shouldFollowAdvertisement("old", "new", "fp", "fp", 0))
        assertFalse(shouldFollowAdvertisement("old", "new", "fp", "fp", 1))
        assertFalse(shouldFollowAdvertisement("old", "new", "other", "fp", 0))
        assertFalse(shouldFollowAdvertisement("old", "new", null, "fp", 0))
        assertFalse(shouldFollowAdvertisement("old", "old", "fp", "fp", 0))
    }
}
