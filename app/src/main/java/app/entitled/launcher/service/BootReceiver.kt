package app.entitled.launcher.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.entitled.launcher.EntitledApp
import app.entitled.launcher.MainActivity

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext as? EntitledApp ?: return
        val prefs = app.prefsStore.launcherPrefs.value

        if (prefs.powerDisconnectAlert) {
            PowerMonitorService.syncState(context, enabled = true)
        }

        if (!prefs.launchOnBoot) return

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(launchIntent) }
    }
}
