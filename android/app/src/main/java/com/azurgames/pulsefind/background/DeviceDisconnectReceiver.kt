package com.azurgames.pulsefind.background

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.azurgames.pulsefind.data.AppDatabase
import com.azurgames.pulsefind.data.Detection
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The whole "background contour" from the tech spec in one receiver: no
 * polling, no persistent scan — just a reaction to the system's own
 * ACTION_ACL_DISCONNECTED broadcast for an already-paired device, followed
 * by a single one-shot high-accuracy location fetch and a local write.
 *
 * This costs zero idle battery: the receiver is dormant until the OS itself
 * decides a Bluetooth link dropped.
 */
class DeviceDisconnectReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BluetoothDevice.ACTION_ACL_DISCONNECTED) return

        val device: BluetoothDevice = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        } ?: return

        if (device.bondState != BluetoothDevice.BOND_BONDED) return // only track paired accessories

        val hasLocationPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasLocationPermission) return

        val deviceName = deviceNameOrFallback(context, device)
        val appContext = context.applicationContext

        LocationServices.getFusedLocationProviderClient(appContext)
            .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
            .addOnSuccessListener { location ->
                if (location == null) return@addOnSuccessListener
                CoroutineScope(Dispatchers.IO).launch {
                    AppDatabase.get(appContext).detectionDao().insert(
                        Detection(
                            deviceAddress = device.address,
                            deviceName = deviceName,
                            latitude = location.latitude,
                            longitude = location.longitude,
                            timestampMillis = System.currentTimeMillis(),
                        ),
                    )
                }
                NotificationHelper.notifyDeviceLost(
                    appContext,
                    notificationId = device.address.hashCode(),
                    deviceName = deviceName,
                )
            }
    }

    private fun deviceNameOrFallback(context: Context, device: BluetoothDevice): String {
        val hasConnectPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.BLUETOOTH_CONNECT,
        ) == PackageManager.PERMISSION_GRANTED
        return if (hasConnectPermission || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            @Suppress("MissingPermission")
            device.name ?: device.address
        } else {
            device.address
        }
    }
}
