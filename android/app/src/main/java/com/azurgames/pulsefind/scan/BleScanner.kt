package com.azurgames.pulsefind.scan

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import com.azurgames.pulsefind.signal.RssiProcessor
import com.azurgames.pulsefind.signal.proximityLevelFor
import com.azurgames.pulsefind.signal.rssiToProximityScore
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
class BleScanner(context: Context) {

    private val bluetoothAdapter: BluetoothAdapter? =
        (context.applicationContext.getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager)
            ?.adapter

    private val _devices = MutableStateFlow<List<BleDevice>>(emptyList())
    val devices: StateFlow<List<BleDevice>> = _devices

    private val filtersByAddress = mutableMapOf<String, RssiProcessor>()

    private var isScanning = false
    private var currentFilterAddress: String? = null

    private val callback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            handleResult(result)
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            results.forEach(::handleResult)
        }

        override fun onScanFailed(errorCode: Int) {
            isScanning = false
        }
    }

    @SuppressLint("MissingPermission") // caller-verified, see class doc
    private fun handleResult(result: ScanResult) {
        val device = result.device
        val address = device.address
        val processor = filtersByAddress.getOrPut(address) { RssiProcessor() }
        val smoothed = processor.process(result.rssi) ?: processor.currentEstimate() ?: return
        val score = rssiToProximityScore(smoothed)

        val entry = BleDevice(
            address = address,
            name = result.scanRecord?.deviceName ?: device.name,
            rawRssi = result.rssi,
            smoothedRssi = smoothed,
            proximityScore = score,
            proximityLevel = proximityLevelFor(score),
            isBonded = device.bondState == android.bluetooth.BluetoothDevice.BOND_BONDED,
            lastSeenAtMillis = System.currentTimeMillis(),
        )

        _devices.update { current ->
            val withoutExisting = current.filterNot { it.address == address }
            (withoutExisting + entry).sortedByDescending { it.smoothedRssi }
        }
    }

    @SuppressLint("MissingPermission") // caller-verified, see class doc
    fun startScan() {
        if (isScanning) return
        startInternal(targetAddress = null)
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
        stopInternal()
        startInternal(targetAddress)
    }

    @SuppressLint("MissingPermission") // caller-verified, see class doc
    fun stopScan() {
        if (!isScanning) return
        stopInternal()
    }

    @SuppressLint("MissingPermission")
    private fun startInternal(targetAddress: String?) {
        val scanner = bluetoothAdapter?.takeIf { it.isEnabled }?.bluetoothLeScanner ?: return
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        val filters = targetAddress?.let {
            listOf(ScanFilter.Builder().setDeviceAddress(it).build())
        } ?: emptyList()
        scanner.startScan(filters, settings, callback)
        currentFilterAddress = targetAddress
        isScanning = true
    }

    @SuppressLint("MissingPermission")
    private fun stopInternal() {
        bluetoothAdapter?.bluetoothLeScanner?.stopScan(callback)
        isScanning = false
        currentFilterAddress = null
    }

    fun clear() {
        filtersByAddress.clear()
        _devices.value = emptyList()
    }

    fun isBluetoothEnabled(): Boolean = bluetoothAdapter?.isEnabled == true
}
