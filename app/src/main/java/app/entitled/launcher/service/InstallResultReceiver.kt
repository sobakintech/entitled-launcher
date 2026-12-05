package app.entitled.launcher.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import app.entitled.launcher.EntitledApp

class InstallResultReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_INSTALL_RESULT = "app.entitled.launcher.INSTALL_RESULT"
        const val EXTRA_TASK_ID = "task_id"
        const val EXTRA_PACKAGE_NAME = "package_name"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_RESULT) return
        val app = context.applicationContext as? EntitledApp ?: return

        val taskId = intent.getStringExtra(EXTRA_TASK_ID).orEmpty()
        val packageName = intent.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val statusMsg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirmIntent) }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                if (taskId != "self_update") {
                    app.downloadManager.onInstallSessionSuccess(taskId, packageName)
                }
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                if (taskId == "self_update") {
                    app.appUpdater.onInstallAborted()
                } else {
                    app.downloadManager.onInstallSessionAborted(taskId)
                }
            }
            PackageInstaller.STATUS_FAILURE_CONFLICT,
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                if (taskId == "self_update") {
                    app.appUpdater.onInstallFailed("Signing key mismatch — uninstall current build first.")
                } else {
                    app.downloadManager.onInstallSessionConflict(taskId, statusMsg)
                }
            }
            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                if (taskId == "self_update") {
                    app.appUpdater.onInstallFailed("Not enough storage space to update.")
                } else {
                    app.downloadManager.onInstallSessionFailed(taskId, "Not enough storage space to install.")
                }
            }
            else -> {
                if (taskId == "self_update") {
                    app.appUpdater.onInstallFailed(statusMsg.ifBlank { "Update failed (code $status)" })
                    return
                }
                val lower = statusMsg.lowercase()
                if (lower.contains("update_incompatible") || lower.contains("signatures do not match") || lower.contains("conflict")) {
                    app.downloadManager.onInstallSessionConflict(taskId, statusMsg)
                } else {
                    app.downloadManager.onInstallSessionFailed(
                        taskId,
                        statusMsg.ifBlank { "Installation failed (code $status)" }
                    )
                }
            }
        }
    }
}
