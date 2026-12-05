package app.entitled.launcher.data.launcher

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

data class AppUsageSnapshot(
    val playtimeByPkg: Map<String, Long> = emptyMap(),
    val lastPlayedByPkg: Map<String, Long> = emptyMap()
)

class PlaytimeTracker(private val context: Context) {

    fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun openUsageStatsSettings() {
        val direct = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            setPackage("com.android.settings")
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (runCatching { context.startActivity(direct) }.isSuccess) return

        val fallback = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(fallback) }
    }

    suspend fun loadUsageSnapshot(): AppUsageSnapshot = withContext(Dispatchers.IO) {
        if (!hasUsageStatsPermission()) return@withContext AppUsageSnapshot()
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return@withContext AppUsageSnapshot()
        val end = System.currentTimeMillis()
        val start = end - TimeUnit.DAYS.toMillis(365)
        val stats = runCatching {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_YEARLY, start, end)
        }.getOrNull().orEmpty()

        val totals = HashMap<String, Long>()
        val lastUsed = HashMap<String, Long>()
        for (item in stats) {
            if (item.totalTimeInForeground > 0L) {
                totals[item.packageName] = (totals[item.packageName] ?: 0L) + item.totalTimeInForeground
            }
            if (item.lastTimeUsed > 0L) {
                val prev = lastUsed[item.packageName] ?: 0L
                if (item.lastTimeUsed > prev) {
                    lastUsed[item.packageName] = item.lastTimeUsed
                }
            }
        }
        AppUsageSnapshot(playtimeByPkg = totals, lastPlayedByPkg = lastUsed)
    }

    suspend fun loadPlaytimeMsByPackage(): Map<String, Long> = loadUsageSnapshot().playtimeByPkg

    companion object {
        fun formatPlaytime(ms: Long): String {
            if (ms < 60_000L) return ""
            val totalMin = ms / 60_000L
            val hours = totalMin / 60L
            val mins = totalMin % 60L
            return when {
                hours >= 10 -> "${hours}h"
                hours > 0 -> "${hours}h ${mins}m"
                else -> "${mins}m"
            }
        }
    }
}
