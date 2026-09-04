package com.azurgames.pulsefind.search

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.azurgames.pulsefind.R
import com.azurgames.pulsefind.scan.BleScanner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The "second contour" from the tech spec: a short-lived, explicitly typed
 * foreground service that exists ONLY while the user has the active search
 * screen open. Low-latency scanning is expensive on battery by design — the
 * tradeoff is intentional here because the user is actively watching the
 * screen, unlike the always-on background contour (see
 * [com.azurgames.pulsefind.background.DeviceDisconnectReceiver]).
 */
class ActiveSearchService : Service() {

    private lateinit var scanner: BleScanner

    override fun onCreate() {
        super.onCreate()
        scanner = BleScanner(this)
        _sharedScannerFlow.value = scanner
        startForeground(NOTIFICATION_ID, buildNotification())
        scanner.startScan()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

    override fun onDestroy() {
        scanner.stopScan()
        scanner.clear()
        if (_sharedScannerFlow.value === scanner) _sharedScannerFlow.value = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification() = run {
        ensureChannel()
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("PulseFind ищет устройства")
            .setContentText("Активное сканирование Bluetooth в реальном времени")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Активный поиск", NotificationManager.IMPORTANCE_LOW),
        )
    }

    companion object {
        private const val CHANNEL_ID = "active_search"
        private const val NOTIFICATION_ID = 42

        /** Exposed for the Compose UI to collect scan results without a bound-service round trip. */
        private val _sharedScannerFlow = MutableStateFlow<BleScanner?>(null)
        val sharedScannerFlow: StateFlow<BleScanner?> = _sharedScannerFlow
        val sharedScanner: BleScanner? get() = _sharedScannerFlow.value

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, ActiveSearchService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ActiveSearchService::class.java))
        }
    }
}
