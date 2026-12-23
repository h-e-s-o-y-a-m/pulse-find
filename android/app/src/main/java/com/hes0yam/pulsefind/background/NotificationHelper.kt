package com.hes0yam.pulsefind.background

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.hes0yam.pulsefind.R

object NotificationHelper {
    const val CHANNEL_ID = "device_lost"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        // Re-creating an existing channel only updates its name and description,
        // which keeps them in the current app language.
        val strings = ContextCompat.getContextForLanguage(context)
        val channel = NotificationChannel(
            CHANNEL_ID,
            strings.getString(R.string.notif_lost_channel),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            enableVibration(true)
            description = strings.getString(R.string.notif_lost_channel_description)
        }
        manager.createNotificationChannel(channel)
    }

    fun notifyDeviceLost(context: Context, notificationId: Int, deviceName: String) {
        ensureChannel(context)
        val strings = ContextCompat.getContextForLanguage(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(strings.getString(R.string.notif_lost_title, deviceName))
            .setContentText(strings.getString(R.string.notif_lost_text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        if (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
        ) {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
    }
}
