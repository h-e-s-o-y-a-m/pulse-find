package com.hes0yam.pulsefind.scan

import com.hes0yam.pulsefind.signal.ProximityLevel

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
    /** Conservative advertisement signature; null when the payload cannot identify this device reliably. */
    val advertisementFingerprint: String? = null,
) {
    val displayName: String get() = name?.takeIf { it.isNotBlank() } ?: "Неизвестное устройство"
}

/**
 * Replaces any existing entry for [entry]'s address with [entry] and
 * re-sorts strongest-signal-first. Pulled out of [BleScanner] as a pure
 * function (no Android framework types involved) so the dedupe/ordering
 * behavior is unit testable without a real [android.bluetooth.le.ScanResult].
 */
fun List<BleDevice>.upsertSorted(entry: BleDevice): List<BleDevice> =
    filterNot { it.address == entry.address }
        .plus(entry)
        .sortedByDescending { it.smoothedRssi }
