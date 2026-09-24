package com.hes0yam.pulsefind.background

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.hes0yam.pulsefind.data.AppDatabase
import com.hes0yam.pulsefind.data.Detection
import com.hes0yam.pulsefind.permissions.RequiredPermissions
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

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

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) return
        if (device.bondState != BluetoothDevice.BOND_BONDED) return // only track paired accessories

        val hasLocationPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasLocationPermission) return
        if (!RequiredPermissions.isBackgroundLocationGranted(context)) return

        val deviceName = deviceNameOrFallback(context, device)
        val deviceAddress = device.address
        val appContext = context.applicationContext

        // getCurrentLocation() is asynchronous and can take several seconds
        // to get a fix. A manifest-registered BroadcastReceiver is only
        // guaranteed to keep its host process alive until onReceive()
        // *returns* — without goAsync(), Android is free to kill the
        // process the moment this function exits, and on most devices does
        // so quickly once the screen is off (exactly the scenario this
        // receiver exists for). Without this, the location callback below
        // would frequently never fire at all, silently breaking the one
        // feature the whole background contour promises: recording where a
        // device was last seen. goAsync() extends that guarantee to ~10s,
        // long enough for a fix under PRIORITY_HIGH_ACCURACY in practice.
        val pendingResult = goAsync()
        val isFinished = AtomicBoolean(false)
        val timeoutHandler = Handler(Looper.getMainLooper())
        val timeoutRunnable = Runnable {
            if (isFinished.compareAndSet(false, true)) pendingResult.finish()
        }
        timeoutHandler.postDelayed(timeoutRunnable, LOCATION_FETCH_TIMEOUT_MS)

        fun finishOnce() {
            if (isFinished.compareAndSet(false, true)) {
                timeoutHandler.removeCallbacks(timeoutRunnable)
                pendingResult.finish()
            }
        }

        try {
            LocationServices.getFusedLocationProviderClient(appContext)
                .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                .addOnSuccessListener { location ->
                    if (isFinished.get()) return@addOnSuccessListener
                    if (location == null) {
                        finishOnce()
                        return@addOnSuccessListener
                    }
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            AppDatabase.get(appContext).detectionDao().insertAndPrune(
                                Detection(
                                    deviceAddress = deviceAddress,
                                    deviceName = deviceName,
                                    latitude = location.latitude,
                                    longitude = location.longitude,
                                    timestampMillis = System.currentTimeMillis(),
                                ),
                            )
                            NotificationHelper.notifyDeviceLost(
                                appContext,
                                notificationId = deviceAddress.hashCode(),
                                deviceName = deviceName,
                            )
                        } catch (_: Exception) {
                            // A failed local write must not leave goAsync() open.
                        } finally {
                            finishOnce()
                        }
                    }
                }
                .addOnFailureListener { finishOnce() }
        } catch (_: SecurityException) {
            finishOnce()
        } catch (_: IllegalStateException) {
            finishOnce()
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

    private companion object {
        // goAsync()'s keep-alive is roughly 10s on stock Android before the
        // system considers the receiver an ANR risk — stay comfortably
        // under that so we always release it ourselves.
        const val LOCATION_FETCH_TIMEOUT_MS = 8000L
    }
}
