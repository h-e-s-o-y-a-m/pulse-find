package com.azurgames.pulsefind.scan

import com.azurgames.pulsefind.signal.ProximityLevel

/** One BLE device currently visible in a scan session, with filtered signal state. */
data class BleDevice(
    val address: String,
    val name: String?,
    val rawRssi: Int,
    val smoothedRssi: Double,
    val proximityScore: Int,
    val proximityLevel: ProximityLevel,
    val isBonded: Boolean,
    val lastSeenAtMillis: Long,
) {
    val displayName: String get() = name?.takeIf { it.isNotBlank() } ?: "Неизвестное устройство"
}
