package app.entitled.launcher.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import app.entitled.launcher.EntitledApp
import app.entitled.launcher.MainActivity

/**
 * Lightweight foreground service that keeps a runtime BroadcastReceiver alive for
 * ACTION_POWER_DISCONNECTED / ACTION_POWER_CONNECTED (Android 8+ blocks manifest-declared
 * receivers for power broadcasts on targetSdk 26+).
 */
class PowerMonitorService : Service() {

    companion object {
        private const val SERVICE_CHANNEL_ID = "entitled_power_monitor"
        private const val SERVICE_NOTIFICATION_ID = 4110
        private const val COOLDOWN_MS = 15_000L

        fun createServiceChannel(context: Context) {
            val channel = NotificationChannel(
                SERVICE_CHANNEL_ID,
                "Power Monitor",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "Keeps charger disconnect alerts active while in VR"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }

        fun syncState(context: Context, enabled: Boolean) {
            val intent = Intent(context, PowerMonitorService::class.java)
            if (enabled) {
                runCatching { context.startForegroundService(intent) }
            } else {
                runCatching { context.stopService(intent) }
            }
        }
    }

    private var receiverRegistered = false
    private var lastAlertElapsedMs = -COOLDOWN_MS

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent?) {
            val action = intent?.action ?: return
            when (action) {
                Intent.ACTION_POWER_CONNECTED -> {
                    PowerAlertReceiver.dismissNotification(ctx)
                }
                Intent.ACTION_POWER_DISCONNECTED -> {
                    val app = ctx.applicationContext as? EntitledApp ?: return
                    val prefs = app.prefsStore.launcherPrefs.value
                    if (!prefs.powerDisconnectAlert) {
                        stopSelf()
                        return
                    }

                    val now = SystemClock.elapsedRealtime()
                    if (now >= lastAlertElapsedMs && now - lastAlertElapsedMs < COOLDOWN_MS) return
                    lastAlertElapsedMs = now

                    val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
                    val isAwake = pm?.isInteractive ?: true
                    val shouldChime = prefs.powerDisconnectSound && isAwake

                    PowerAlertReceiver.postDisconnectAlert(
                        context = ctx,
                        playChime = shouldChime,
                        isTest = false
                    )
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createServiceChannel(this)
        PowerAlertReceiver.createNotificationChannel(this)

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val pi = PendingIntent.getActivity(
            this,
            SERVICE_NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, SERVICE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setContentTitle("Power monitor active")
            .setContentText("Watching for charger or power bank disconnects")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(pi)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                SERVICE_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(SERVICE_NOTIFICATION_ID, notification)
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_POWER_CONNECTED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(powerReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(powerReceiver, filter)
        }
        receiverRegistered = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as? EntitledApp
        if (app != null && !app.prefsStore.launcherPrefs.value.powerDisconnectAlert) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            runCatching { unregisterReceiver(powerReceiver) }
            receiverRegistered = false
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
