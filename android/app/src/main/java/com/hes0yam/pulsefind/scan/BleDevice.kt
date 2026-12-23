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
    val lastSeenAtElapsedRealtimeMillis: Long,
    /** Conservative advertisement signature; null when the payload cannot identify this device reliably. */
    val advertisementFingerprint: String? = null,
) {
    /** Null when the device does not advertise a name; the UI then shows a localized placeholder. */
    val displayName: String? get() = name?.takeIf { it.isNotBlank() }
}

fun signalAgeSeconds(nowElapsedRealtimeMillis: Long, lastSeenAtElapsedRealtimeMillis: Long): Int =
    signalAgeMillis(nowElapsedRealtimeMillis, lastSeenAtElapsedRealtimeMillis).let { ageMillis ->
        ageMillis / 1000L + if (ageMillis % 1000L == 0L) 0L else 1L
    }
        .coerceAtMost(Int.MAX_VALUE.toLong())
        .toInt()

fun isSignalFresh(nowElapsedRealtimeMillis: Long, lastSeenAtElapsedRealtimeMillis: Long, freshForSeconds: Int): Boolean {
    require(freshForSeconds >= 0) { "freshForSeconds cannot be negative" }
    return signalAgeMillis(nowElapsedRealtimeMillis, lastSeenAtElapsedRealtimeMillis) <= freshForSeconds * 1000L
}

private fun signalAgeMillis(nowElapsedRealtimeMillis: Long, lastSeenAtElapsedRealtimeMillis: Long): Long {
    require(nowElapsedRealtimeMillis >= 0L && lastSeenAtElapsedRealtimeMillis >= 0L) { "elapsed realtime cannot be negative" }
    return if (nowElapsedRealtimeMillis <= lastSeenAtElapsedRealtimeMillis) 0L
    else nowElapsedRealtimeMillis - lastSeenAtElapsedRealtimeMillis
}

internal fun makeAdvertisementFingerprint(
    name: String?,
    serviceUuids: List<String>,
    manufacturerData: List<String>,
    serviceData: List<String>,
): String? {
    val normalizedName = name?.trim()?.lowercase().orEmpty()
    val manufacturers = manufacturerData.sorted()
    val services = serviceData.sorted()
    if (normalizedName.isBlank() || (manufacturers.isEmpty() && services.isEmpty())) return null
    return listOf(normalizedName, serviceUuids.sorted().joinToString(","), manufacturers.joinToString(","), services.joinToString(","))
        .joinToString("|")
}

internal fun shouldFollowAdvertisement(
    focusedAddress: String?,
    candidateAddress: String,
    candidateFingerprint: String?,
    focusedFingerprint: String?,
    otherRecentMatches: Int,
): Boolean = candidateAddress != focusedAddress &&
    candidateFingerprint != null && candidateFingerprint == focusedFingerprint && otherRecentMatches == 0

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
