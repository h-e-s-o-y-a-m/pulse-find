package com.hes0yam.pulsefind.search

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.hes0yam.pulsefind.R
import com.hes0yam.pulsefind.scan.BleScanner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The "second contour" from the tech spec: a short-lived, explicitly typed
 * foreground service that exists ONLY while the user has the active search
 * screen open. Low-latency scanning is expensive on battery by design — the
 * tradeoff is intentional here because the user is actively watching the
 * screen, unlike the always-on background contour (see
 * [com.hes0yam.pulsefind.background.DeviceDisconnectReceiver]).
 */
class ActiveSearchService : Service() {

    private lateinit var scanner: BleScanner

    override fun onCreate() {
        super.onCreate()
        scanner = BleScanner(this, onUnexpectedStop = { stopSelf() })
        startedAtElapsedRealtime = SystemClock.elapsedRealtime()
        _sharedScannerFlow.value = scanner
        // Explicit type at the call site (not just in the manifest) is the
        // form Android 14+ documents as authoritative — it also degrades
        // cleanly on API 26-28, where the type argument is simply ignored.
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
        )
        if (!scanner.startScan()) stopSelf()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

    override fun onDestroy() {
        scanner.stopScan()
        scanner.clear()
        if (_sharedScannerFlow.value === scanner) {
            _sharedScannerFlow.value = null
            startedAtElapsedRealtime = null
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification() = run {
        val strings = ContextCompat.getContextForLanguage(this)
        ensureChannel(strings)
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(strings.getString(R.string.notif_search_title))
            .setContentText(strings.getString(R.string.notif_search_text))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun ensureChannel(strings: Context) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, strings.getString(R.string.notif_search_channel), NotificationManager.IMPORTANCE_LOW),
        )
    }

    companion object {
        private const val CHANNEL_ID = "active_search"
        private const val NOTIFICATION_ID = 42

        /** Exposed for the Compose UI to collect scan results without a bound-service round trip. */
        private val _sharedScannerFlow = MutableStateFlow<BleScanner?>(null)
        val sharedScannerFlow: StateFlow<BleScanner?> = _sharedScannerFlow
        val sharedScanner: BleScanner? get() = _sharedScannerFlow.value

        /**
         * [SystemClock.elapsedRealtime] timestamp the current scan session
         * began, or null if not scanning. Lives here rather than in
         * ScanScreen's own state so the "00:15" elapsed readout keeps
         * counting correctly across navigation to ActiveSearchScreen and
         * back — a screen composable is recreated on that round trip, but
         * the service (and the scan it's holding) never stops.
         */
        var startedAtElapsedRealtime: Long? = null
            private set

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, ActiveSearchService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ActiveSearchService::class.java))
        }
    }
}
