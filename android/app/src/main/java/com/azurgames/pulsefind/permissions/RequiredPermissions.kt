package com.azurgames.pulsefind.permissions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/** The permission set PulseFind needs for scanning + last-location capture, per target SDK. */
object RequiredPermissions {

    fun list(): Array<String> = listFor(Build.VERSION.SDK_INT)

    /**
     * Pure, SDK-version-parameterized so the three permission cutoffs (S for
     * BLUETOOTH_SCAN/CONNECT, TIRAMISU for POST_NOTIFICATIONS) can be unit
     * tested directly — including the boundary just below each cutoff —
     * without needing Robolectric to fake [Build.VERSION.SDK_INT].
     */
    fun listFor(sdkInt: Int): Array<String> = buildList {
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (sdkInt >= Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_SCAN)
            add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }.toTypedArray()

    fun allGranted(context: Context): Boolean = list().all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    /** Separate from [allGranted] — background location is requested in its own follow-up step, see MainActivity. */
    fun isBackgroundLocationGranted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_BACKGROUND_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
    }
}
