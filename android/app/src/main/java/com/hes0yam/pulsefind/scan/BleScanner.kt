package com.hes0yam.pulsefind.scan

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.bluetooth.le.ScanRecord
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.hes0yam.pulsefind.signal.RssiProcessor
import com.hes0yam.pulsefind.signal.RssiProcessor.Companion.MAX_VALID_RSSI
import com.hes0yam.pulsefind.signal.RssiProcessor.Companion.MIN_VALID_RSSI
import com.hes0yam.pulsefind.signal.proximityLevelFor
import com.hes0yam.pulsefind.signal.rssiToProximityScore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Wraps [android.bluetooth.le.BluetoothLeScanner] for the active-search
 * contour (see tech spec's "второй контур"): low-latency scanning while the
 * user has a search screen open, with per-device RSSI smoothing so the UI
 * never shows raw, jittery dBm values.
 *
 * Caller is responsible for holding BLUETOOTH_SCAN (API 31+) or
 * ACCESS_FINE_LOCATION (API <31) before calling [startScan] — this class
 * does not request permissions itself.
 */
class BleScanner(context: Context, private val onUnexpectedStop: () -> Unit = {}) {

    private val bluetoothAdapter: BluetoothAdapter? =
        (context.applicationContext.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager)
            ?.adapter

    private val _devices = MutableStateFlow<List<BleDevice>>(emptyList())
    val devices: StateFlow<List<BleDevice>> = _devices
    private val _isScanningFlow = MutableStateFlow(false)
    val isScanningFlow: StateFlow<Boolean> = _isScanningFlow
    private val _focusedAddress = MutableStateFlow<String?>(null)
    val focusedAddress: StateFlow<String?> = _focusedAddress

    private val filtersByAddress = mutableMapOf<String, RssiProcessor>()

    private var isScanning = false
    private var currentFilterAddress: String? = null
    private var focusedFingerprint: String? = null

    // Android 9+ silently blocks the whole radio for 30s after 5
    // startScan() calls within a 30s window (see tech spec / AOSP
    // ScanManager) — with no error callback, so the app would just look
    // "stuck" rather than fail visibly. restartWithFilter() calls
    // stopScan()+startScan() on every device the user taps, so on an old
    // device navigating briskly between six or seven devices in half a
    // minute could realistically trip it. Track our own recent starts and
    // simply keep the current filter instead of risking the lockout.
    private val recentScanStarts = ArrayDeque<Long>()
    private val cleanupHandler = Handler(Looper.getMainLooper())
    private val cleanupRunnable = object : Runnable {
        override fun run() {
            if (!isScanning) return
            removeStaleDevices()
            cleanupHandler.postDelayed(this, DEVICE_STALE_AFTER_MS / 2)
        }
    }

    private val callback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            handleResult(result)
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            results.forEach(::handleResult)
        }

        override fun onScanFailed(errorCode: Int) {
            isScanning = false
            _isScanningFlow.value = false
            currentFilterAddress = null
            cleanupHandler.removeCallbacks(cleanupRunnable)
            onUnexpectedStop()
        }
    }

    @SuppressLint("MissingPermission") // caller-verified, see class doc
    private fun handleResult(result: ScanResult) {
        try {
            handleResultWithPermission(result)
        } catch (_: SecurityException) {
            isScanning = false
            _isScanningFlow.value = false
            cleanupHandler.removeCallbacks(cleanupRunnable)
            onUnexpectedStop()
        }
    }

    @SuppressLint("MissingPermission") // caller-verified, see class doc
    private fun handleResultWithPermission(result: ScanResult) {
        val device = result.device
        val address = device.address
        if (result.rssi !in MIN_VALID_RSSI..MAX_VALID_RSSI) return
        val processor = filtersByAddress.getOrPut(address) { RssiProcessor() }
        val now = SystemClock.elapsedRealtime()
        val fingerprint = result.scanRecord?.let { advertisementFingerprint(it, device.name) }
        val otherMatches = _devices.value.count {
            it.address != _focusedAddress.value && it.advertisementFingerprint == fingerprint && now - it.lastSeenAtElapsedRealtimeMillis <= DEVICE_STALE_AFTER_MS
        }
        if (shouldFollowAdvertisement(_focusedAddress.value, address, fingerprint, focusedFingerprint, otherMatches)) {
            _focusedAddress.value = address
        }
        val processed = processor.process(result.rssi, SystemClock.elapsedRealtime())
        val smoothed = processed ?: processor.currentEstimate()
        if (smoothed == null) return
        if (processed == null) {
            // A noisy RSSI sample still proves that the device is advertising.
            // Refresh visibility without feeding the rejected value into the UI estimate.
            _devices.update { current ->
                current.map { existing ->
                    if (existing.address == address) existing.copy(
                        rawRssi = result.rssi,
                        lastSeenAtElapsedRealtimeMillis = now,
                    ) else existing
                }
            }
            return
        }
        val score = rssiToProximityScore(smoothed)

        val entry = BleDevice(
            address = address,
            name = result.scanRecord?.deviceName ?: device.name,
            rawRssi = result.rssi,
            smoothedRssi = smoothed,
            proximityScore = score,
            proximityLevel = proximityLevelFor(score),
            isBonded = device.bondState == android.bluetooth.BluetoothDevice.BOND_BONDED,
            lastSeenAtElapsedRealtimeMillis = now,
            advertisementFingerprint = fingerprint,
        )

        _devices.update { current -> current.upsertSorted(entry) }
    }

    @SuppressLint("MissingPermission") // caller-verified, see class doc
    fun startScan(): Boolean {
        if (isScanning) return true
        startInternal(targetAddress = null)
        return isScanning
    }

    /**
     * Narrows (or widens, with `null`) an already-running scan to a single
     * device's hardware [ScanFilter] by MAC address — per the tech spec,
     * the active-search contour should filter in hardware rather than
     * stream every nearby advertisement through the app callback once the
     * user has picked a specific device to home in on.
     *
     * Only meaningful for devices with a stable address (typically bonded
     * ones): unbonded BLE-privacy devices rotate their advertised address
     * every 15-30 minutes, so filtering on it would silently stop matching
     * after a rotation. This does not clear per-device RSSI smoothing
     * state, so re-widening the scan resumes with the estimate it had.
     */
    @SuppressLint("MissingPermission") // caller-verified, see class doc
    fun restartWithFilter(targetAddress: String?) {
        if (!isScanning || currentFilterAddress == targetAddress) return
        if (!canStartScanWithoutThrottle()) return
        stopInternal()
        startInternal(targetAddress)
    }

    @SuppressLint("MissingPermission") // caller-verified, see class doc
    fun stopScan() {
        if (!isScanning) return
        stopInternal()
    }

    /** Keeps the selected device at the top and records a cautious RPA fallback signature. */
    fun focusOn(device: BleDevice) {
        _focusedAddress.value = device.address
        focusedFingerprint = device.advertisementFingerprint
    }

    private fun canStartScanWithoutThrottle(): Boolean {
        val now = SystemClock.elapsedRealtime()
        while (recentScanStarts.isNotEmpty() && now - recentScanStarts.first() > SCAN_THROTTLE_WINDOW_MS) {
            recentScanStarts.removeFirst()
        }
        return recentScanStarts.size < SCAN_THROTTLE_MAX_STARTS
    }

    @SuppressLint("MissingPermission")
    private fun startInternal(targetAddress: String?) {
        val scanner = try {
            bluetoothAdapter?.takeIf { it.isEnabled }?.bluetoothLeScanner
        } catch (_: SecurityException) {
            onUnexpectedStop()
            return
        } ?: run {
            onUnexpectedStop()
            return
        }
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        val filters = targetAddress?.let {
            listOf(ScanFilter.Builder().setDeviceAddress(it).build())
        } ?: emptyList()
        try {
            scanner.startScan(filters, settings, callback)
        } catch (_: SecurityException) {
            onUnexpectedStop()
            return
        } catch (_: IllegalStateException) {
            onUnexpectedStop()
            return
        }
        recentScanStarts.addLast(SystemClock.elapsedRealtime())
        currentFilterAddress = targetAddress
        isScanning = true
        _isScanningFlow.value = true
        cleanupHandler.removeCallbacks(cleanupRunnable)
        cleanupHandler.postDelayed(cleanupRunnable, DEVICE_STALE_AFTER_MS / 2)
    }

    @SuppressLint("MissingPermission")
    private fun stopInternal() {
        try {
            bluetoothAdapter?.bluetoothLeScanner?.stopScan(callback)
        } catch (_: SecurityException) {
            // Permission may have been revoked while the service was alive.
        } catch (_: IllegalStateException) {
            // The platform scanner may already have been torn down.
        }
        isScanning = false
        _isScanningFlow.value = false
        currentFilterAddress = null
        cleanupHandler.removeCallbacks(cleanupRunnable)
    }

    private fun removeStaleDevices() {
        val cutoff = SystemClock.elapsedRealtime() - DEVICE_STALE_AFTER_MS
        _devices.update { current -> current.filter { it.lastSeenAtElapsedRealtimeMillis >= cutoff } }
        val liveAddresses = _devices.value.mapTo(mutableSetOf()) { it.address }
        filtersByAddress.keys.retainAll(liveAddresses)
    }

    private fun advertisementFingerprint(record: ScanRecord, fallbackName: String?): String? {
        val services = record.serviceUuids.orEmpty().map { it.uuid.toString() }
        val manufacturerData = (0 until record.manufacturerSpecificData.size()).map { index ->
            val id = record.manufacturerSpecificData.keyAt(index)
            "$id:${record.manufacturerSpecificData.valueAt(index).toHex()}"
        }.sorted()
        val serviceData = record.serviceData.orEmpty().map { (uuid, bytes) ->
            "${uuid.uuid}:${bytes.toHex()}"
        }.sorted()
        // Match only payloads with a name and device-specific data. Common service UUIDs
        // alone would risk following a different nearby device of the same model.
        return makeAdvertisementFingerprint(record.deviceName ?: fallbackName, services, manufacturerData, serviceData)
    }

    private fun ByteArray.toHex(): String = joinToString(separator = "") { byte -> "%02x".format(byte.toInt() and 0xff) }

    fun clear() {
        cleanupHandler.removeCallbacks(cleanupRunnable)
        filtersByAddress.clear()
        _devices.value = emptyList()
    }

    fun isBluetoothEnabled(): Boolean = bluetoothAdapter?.isEnabled == true

    private companion object {
        // Matches the AOSP ScanManager throttle introduced in Android 9
        // (API 28): more than 5 startScan() calls inside a rolling 30s
        // window get silently blocked for the next 30s, with no callback.
        const val SCAN_THROTTLE_WINDOW_MS = 30_000L
        const val SCAN_THROTTLE_MAX_STARTS = 5
        const val DEVICE_STALE_AFTER_MS = 12_000L
    }
}
