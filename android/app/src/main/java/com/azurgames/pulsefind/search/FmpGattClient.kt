package com.azurgames.pulsefind.search

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothProfile
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

enum class SoundAlertSupport { CHECKING, SUPPORTED, UNSUPPORTED }

/**
 * Per the tech spec's "Иллюзия гарантированного звукового вызова": most
 * mass-market TWS earbuds only implement classic-Bluetooth audio profiles
 * (A2DP/HFP) and never the GATT-based Find Me Profile, so a universal
 * "play sound" button either hangs forever or silently does nothing. This
 * client connects, checks for the Immediate Alert Service, and only then
 * exposes a working alert — the UI is expected to disable the button while
 * [support] is UNSUPPORTED rather than promise something the hardware
 * cannot do.
 */
class FmpGattClient(private val context: Context) {

    private val _support = MutableStateFlow(SoundAlertSupport.CHECKING)
    val support: StateFlow<SoundAlertSupport> = _support

    private var gatt: BluetoothGatt? = null
    private var alertCharacteristic: BluetoothGattCharacteristic? = null

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                discoverServices(g)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                _support.value = SoundAlertSupport.UNSUPPORTED
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            val service = g.getService(IMMEDIATE_ALERT_SERVICE)
            val characteristic = service?.getCharacteristic(ALERT_LEVEL_CHARACTERISTIC)
            alertCharacteristic = characteristic
            _support.value = if (characteristic != null) SoundAlertSupport.SUPPORTED else SoundAlertSupport.UNSUPPORTED
        }
    }

    @SuppressLint("MissingPermission") // caller verifies BLUETOOTH_CONNECT before opening this screen
    private fun discoverServices(g: BluetoothGatt) {
        g.discoverServices()
    }

    @SuppressLint("MissingPermission")
    fun connect(device: BluetoothDevice) {
        _support.value = SoundAlertSupport.CHECKING
        gatt = device.connectGatt(context, false, callback)
    }

    @Suppress("DEPRECATION") // BluetoothGattCharacteristic.setValue(ByteArray) has no replacement until minSdk 33
    @SuppressLint("MissingPermission")
    fun playAlert() {
        val g = gatt ?: return
        val characteristic = alertCharacteristic ?: return
        characteristic.value = byteArrayOf(HIGH_ALERT)
        g.writeCharacteristic(characteristic)
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        gatt?.disconnect()
        gatt?.close()
        gatt = null
        alertCharacteristic = null
    }

    /**
     * Some devices never deliver a connection callback at all — Android's
     * own GATT connect timeout can run 30s+. Left unchecked, that reproduces
     * exactly the infinite "Подключение…" the tech spec calls out as a
     * trust-destroying pattern, just one layer down (in our own capability
     * probe instead of the play-sound action). The caller should invoke this
     * after a short deadline so the button always settles one way or the
     * other instead of spinning forever.
     */
    fun timeoutIfStillChecking() {
        if (_support.value != SoundAlertSupport.CHECKING) return
        _support.value = SoundAlertSupport.UNSUPPORTED
        disconnect()
    }

    private companion object {
        // Bluetooth SIG standard 16-bit UUIDs for Find Me Profile / Immediate Alert Service.
        val IMMEDIATE_ALERT_SERVICE: UUID = UUID.fromString("00001802-0000-1000-8000-00805f9b34fb")
        val ALERT_LEVEL_CHARACTERISTIC: UUID = UUID.fromString("00002a06-0000-1000-8000-00805f9b34fb")
        const val HIGH_ALERT: Byte = 0x02
    }
}
