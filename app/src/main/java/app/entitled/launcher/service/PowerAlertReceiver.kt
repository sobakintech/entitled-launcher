package app.entitled.launcher.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.entitled.launcher.EntitledApp
import app.entitled.launcher.MainActivity
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Listens for external power / power bank disconnects even while playing VR games in the background.
 * Posts a high-priority notification and plays a subtle descending chime while the headset is awake.
 */
class PowerAlertReceiver : BroadcastReceiver() {

    companion object {
        const val CHANNEL_ID = "entitled_power_alerts"
        private const val NOTIFICATION_ID = 4109
        private const val PREFS_NAME = "entitled_power_alerts_state"
        private const val KEY_LAST_ALERT_ELAPSED_MS = "last_alert_elapsed_ms"
        private const val COOLDOWN_MS = 15_000L

        fun createNotificationChannel(context: Context) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Power Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts when a charger or external power bank stops charging"
                setShowBadge(false)
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }

        fun dismissNotification(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.cancel(NOTIFICATION_ID)
        }

        fun postDisconnectAlert(
            context: Context,
            playChime: Boolean,
            isTest: Boolean = false,
            onDone: (() -> Unit)? = null
        ) {
            createNotificationChannel(context)

            val level = readBatteryPercent(context)
            val title = if (isTest) "Charger disconnected (test)" else "Charger disconnected"
            val body = when {
                level in 0..20 -> "Low battery ($level%) · External power stopped charging"
                level in 21..100 -> "Headset is now on battery ($level%)"
                else -> "External power stopped charging"
            }

            if (hasNotificationPermission(context)) {
                val openIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
                }
                val pi = PendingIntent.getActivity(
                    context,
                    NOTIFICATION_ID,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_ALARM)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setDefaults(NotificationCompat.DEFAULT_VIBRATE)
                    .setAutoCancel(true)
                    .setContentIntent(pi)
                    .build()

                val nm = context.getSystemService(NotificationManager::class.java)
                nm.notify(NOTIFICATION_ID, notification)
            }

            if (playChime) {
                thread(name = "power-disconnect-chime", isDaemon = true) {
                    try {
                        playDisconnectChime()
                    } finally {
                        onDone?.invoke()
                    }
                }
            } else {
                onDone?.invoke()
            }
        }

        fun hasNotificationPermission(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        }

        private fun readBatteryPercent(context: Context): Int {
            val sticky = runCatching {
                context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            }.getOrNull()
            val rawLevel = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val rawScale = sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            if (rawLevel >= 0 && rawScale > 0) {
                return ((rawLevel * 100f) / rawScale).roundToInt().coerceIn(0, 100)
            }
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            return bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 } ?: -1
        }

        /**
         * Synthesizes a soft, pleasant two-note descending chime (G5 -> D5) with smooth decay.
         * Uses USAGE_ASSISTANCE_SONIFICATION so it plays clearly in VR without hijacking game audio.
         */
        private fun playDisconnectChime() {
            runCatching {
                val sampleRate = 24_000
                val note1Samples = (sampleRate * 0.13).toInt()
                val gapSamples = (sampleRate * 0.025).toInt()
                val note2Samples = (sampleRate * 0.22).toInt()
                val totalSamples = note1Samples + gapSamples + note2Samples
                val pcm = ShortArray(totalSamples)

                fun fillNote(offset: Int, count: Int, freqHz: Double, amp: Double) {
                    val attack = (sampleRate * 0.012).coerceAtLeast(1.0)
                    for (i in 0 until count) {
                        val t = i.toDouble() / sampleRate
                        val envAttack = (i / attack).coerceAtMost(1.0)
                        val envDecay = exp(-t * 14.0)
                        val fundamental = sin(2.0 * PI * freqHz * t)
                        val harmonic = 0.22 * sin(2.0 * PI * freqHz * 2.0 * t)
                        val sample = (fundamental + harmonic) * envAttack * envDecay * amp
                        pcm[offset + i] = (sample * Short.MAX_VALUE).roundToInt()
                            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                            .toShort()
                    }
                }

                fillNote(0, note1Samples, 783.99, 0.34) // G5
                fillNote(note1Samples + gapSamples, note2Samples, 587.33, 0.32) // D5

                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val format = AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()

                val bufferBytes = pcm.size * 2
                val track = AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(bufferBytes)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                try {
                    track.write(pcm, 0, pcm.size)
                    track.play()
                    Thread.sleep(420L)
                } finally {
                    runCatching { track.stop() }
                    runCatching { track.release() }
                }
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            Intent.ACTION_POWER_CONNECTED -> {
                dismissNotification(context)
            }
            Intent.ACTION_POWER_DISCONNECTED -> {
                val app = context.applicationContext as? EntitledApp ?: return
                val prefs = app.prefsStore.launcherPrefs.value
                if (!prefs.powerDisconnectAlert) return

                val statePrefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val now = SystemClock.elapsedRealtime()
                val last = statePrefs.getLong(KEY_LAST_ALERT_ELAPSED_MS, -COOLDOWN_MS)
                if (now >= last && now - last < COOLDOWN_MS) return
                statePrefs.edit().putLong(KEY_LAST_ALERT_ELAPSED_MS, now).apply()

                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                val isAwake = pm?.isInteractive ?: true
                val shouldChime = prefs.powerDisconnectSound && isAwake

                val pending = if (shouldChime) goAsync() else null
                postDisconnectAlert(
                    context = context,
                    playChime = shouldChime,
                    isTest = false,
                    onDone = { pending?.finish() }
                )
            }
        }
    }
}
