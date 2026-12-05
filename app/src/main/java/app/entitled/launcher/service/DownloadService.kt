package app.entitled.launcher.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import app.entitled.launcher.EntitledApp
import app.entitled.launcher.MainActivity
import app.entitled.launcher.data.model.DownloadStatus
import app.entitled.launcher.data.model.DownloadTaskState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class DownloadService : Service() {
    companion object {
        const val CHANNEL_ID = "entitled_downloads"
        private const val NOTIFICATION_ID = 4102
        private const val ACTION_STOP_IF_IDLE = "app.entitled.launcher.STOP_IF_IDLE"

        fun createNotificationChannel(context: Context) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Game Downloads & Extraction",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Background game downloads and 7z extraction progress"
                setShowBadge(false)
            }
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }

        fun stopIfIdle(context: Context) {
            val intent = Intent(context, DownloadService::class.java).apply {
                action = ACTION_STOP_IF_IDLE
            }
            runCatching { context.startService(intent) }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel(this)
        acquireLocks()
        val initial = buildNotification(null)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, initial, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, initial)
        }

        val app = application as EntitledApp
        scope.launch {
            app.downloadManager.tasks.collectLatest { tasks ->
                val active = tasks.firstOrNull {
                    it.status in setOf(
                        DownloadStatus.LISTING,
                        DownloadStatus.DOWNLOADING,
                        DownloadStatus.EXTRACTING,
                        DownloadStatus.QUEUED
                    )
                }
                if (active == null) {
                    stopSelf()
                } else {
                    val nm = getSystemService(NotificationManager::class.java)
                    nm.notify(NOTIFICATION_ID, buildNotification(active))
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_IF_IDLE) {
            val app = application as EntitledApp
            val hasActive = app.downloadManager.tasks.value.any {
                it.status in setOf(
                    DownloadStatus.LISTING,
                    DownloadStatus.DOWNLOADING,
                    DownloadStatus.EXTRACTING,
                    DownloadStatus.QUEUED
                )
            }
            if (!hasActive) stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        releaseLocks()
        super.onDestroy()
    }

    private fun buildNotification(task: DownloadTaskState?): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val title = when (task?.status) {
            DownloadStatus.EXTRACTING -> "Extracting ${task.game.gameName}"
            DownloadStatus.DOWNLOADING -> "Downloading ${task.game.gameName}"
            DownloadStatus.LISTING -> "Preparing ${task.game.gameName}"
            else -> "Entitled Download Service"
        }
        val text = task?.statusDetail ?: "Managing downloads"
        val pct = ((task?.progress ?: 0f) * 100).toInt().coerceIn(0, 100)
        val indeterminate = task == null || task.status == DownloadStatus.LISTING || task.status == DownloadStatus.QUEUED

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, pct, indeterminate)
            .setContentIntent(openAppIntent)
            .build()
    }

    private fun acquireLocks() {
        runCatching {
            val pm = getSystemService(PowerManager::class.java)
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "entitled:download_lock").apply {
                acquire(4 * 60 * 60 * 1000L)
            }
            val wm = applicationContext.getSystemService(WifiManager::class.java)
            @Suppress("DEPRECATION")
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wm.createWifiLock(mode, "entitled:wifi_lock").apply { acquire() }
        }
    }

    private fun releaseLocks() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        runCatching { if (wifiLock?.isHeld == true) wifiLock?.release() }
        wakeLock = null
        wifiLock = null
    }
}
