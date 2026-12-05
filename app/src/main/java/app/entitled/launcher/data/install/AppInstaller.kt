package app.entitled.launcher.data.install

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.SigningInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import androidx.core.content.FileProvider
import app.entitled.launcher.service.InstallResultReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

data class StorageSummary(
    val availableBytes: Long,
    val totalBytes: Long
)

enum class SignatureCheckResult {
    NOT_INSTALLED,
    MATCHING,
    CONFLICT,
    UNKNOWN
}

class AppInstaller(private val context: Context) {

    fun hasAllFilesAccess(): Boolean = Environment.isExternalStorageManager()

    fun canInstallUnknownApps(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun openAllFilesAccessSettings() {
        val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }.onFailure {
            val fallback = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        }
    }

    fun openInstallUnknownAppsSettings() {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun checkApkSignatureConflict(packageName: String, apkFile: File): SignatureCheckResult {
        if (!apkFile.exists()) return SignatureCheckResult.UNKNOWN
        val pm = context.packageManager

        val installedSigs = try {
            val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            extractCertDigests(info.signingInfo)
        } catch (_: PackageManager.NameNotFoundException) {
            return SignatureCheckResult.NOT_INSTALLED
        } catch (_: Exception) {
            return SignatureCheckResult.UNKNOWN
        }

        val apkSigs = try {
            val archiveInfo = pm.getPackageArchiveInfo(
                apkFile.absolutePath,
                PackageManager.GET_SIGNING_CERTIFICATES
            ) ?: return SignatureCheckResult.UNKNOWN
            extractCertDigests(archiveInfo.signingInfo)
        } catch (_: Exception) {
            return SignatureCheckResult.UNKNOWN
        }

        if (installedSigs.isEmpty() || apkSigs.isEmpty()) return SignatureCheckResult.UNKNOWN
        return if (installedSigs.intersect(apkSigs).isNotEmpty()) {
            SignatureCheckResult.MATCHING
        } else {
            SignatureCheckResult.CONFLICT
        }
    }

    private fun extractCertDigests(signingInfo: SigningInfo?): Set<String> {
        if (signingInfo == null) return emptySet()
        val sigs = if (signingInfo.hasMultipleSigners()) {
            signingInfo.apkContentsSigners
        } else {
            signingInfo.signingCertificateHistory
        } ?: return emptySet()

        val md = MessageDigest.getInstance("SHA-256")
        return sigs.map { sig ->
            md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    fun placeStagedObbsIfPossible(packageName: String, stagedDir: File): Int {
        if (!hasAllFilesAccess()) return 0
        val obbSourceDir = File(stagedDir, "staged_obb")
        if (!obbSourceDir.isDirectory) return 0
        val targetDir = File(Environment.getExternalStorageDirectory(), "Android/obb/$packageName")
        targetDir.mkdirs()

        var moved = 0
        obbSourceDir.listFiles()?.forEach { file ->
            if (file.isFile) {
                val dest = File(targetDir, file.name)
                if (dest.exists()) dest.delete()
                if (!file.renameTo(dest)) {
                    file.copyTo(dest, overwrite = true)
                    file.delete()
                }
                moved++
            }
        }
        if (obbSourceDir.listFiles().isNullOrEmpty()) obbSourceDir.delete()
        return moved
    }

    /**
     * Installs via Android PackageInstaller session so we get exact result callbacks
     * (confirmation intent, success, signature conflict, storage error) directly inside Entitled.
     */
    suspend fun installViaPackageInstaller(
        apkFile: File,
        taskId: String,
        packageName: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(apkFile.exists()) { "APK file not found: ${apkFile.name}" }
            val packageInstaller = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(packageName)
                setSize(apkFile.length())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
            }

            val sessionId = packageInstaller.createSession(params)
            val session = packageInstaller.openSession(sessionId)
            try {
                session.openWrite("base.apk", 0, apkFile.length()).use { out ->
                    FileInputStream(apkFile).use { input ->
                        val buffer = ByteArray(131_072)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                        }
                    }
                    session.fsync(out)
                }

                val callbackIntent = Intent(context, InstallResultReceiver::class.java).apply {
                    action = InstallResultReceiver.ACTION_INSTALL_RESULT
                    putExtra(InstallResultReceiver.EXTRA_TASK_ID, taskId)
                    putExtra(InstallResultReceiver.EXTRA_PACKAGE_NAME, packageName)
                }
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    sessionId,
                    callbackIntent,
                    flags
                )
                session.commit(pendingIntent.intentSender)
            } catch (e: Exception) {
                session.abandon()
                throw e
            } finally {
                session.close()
            }
        }
    }

    fun launchApkInstallerFallback(apkFile: File): Result<Unit> = runCatching {
        require(apkFile.exists()) { "APK file not found: ${apkFile.name}" }
        val contentUri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun requestUninstall(packageName: String) {
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = Uri.parse("package:$packageName")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openAppInfo(packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:$packageName")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun getStorageSummary(): StorageSummary {
        val stat = StatFs(Environment.getDataDirectory().path)
        return StorageSummary(
            availableBytes = stat.availableBytes,
            totalBytes = stat.totalBytes
        )
    }

    fun getDownloadsRootDir(): File {
        val base = context.getExternalFilesDir("downloads") ?: File(context.filesDir, "downloads")
        base.mkdirs()
        return base
    }
}
