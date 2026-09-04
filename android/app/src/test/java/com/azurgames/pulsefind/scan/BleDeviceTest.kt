package com.azurgames.pulsefind.scan

import com.azurgames.pulsefind.signal.ProximityLevel
import org.junit.Assert.assertEquals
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
        lastSeenAtMillis = 0L,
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
}
