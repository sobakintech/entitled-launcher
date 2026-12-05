package app.entitled.launcher.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import app.entitled.launcher.data.catalog.SevenZipExtractor
import app.entitled.launcher.data.download.GameDownloader
import app.entitled.launcher.data.install.AppInstaller
import app.entitled.launcher.data.install.SignatureCheckResult
import app.entitled.launcher.data.model.CatalogGame
import app.entitled.launcher.data.model.DownloadStatus
import app.entitled.launcher.data.model.DownloadTaskState
import app.entitled.launcher.data.storage.PreferencesStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

class DownloadManager(
    private val context: Context,
    private val prefsStore: PreferencesStore,
    private val downloader: GameDownloader,
    private val extractor: SevenZipExtractor,
    private val installer: AppInstaller
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val queueFile = File(context.filesDir, "download_queue.json")
    @Volatile
    private var lastPersistMs: Long = 0L

    private val _tasks = MutableStateFlow<List<DownloadTaskState>>(emptyList())
    val tasks: StateFlow<List<DownloadTaskState>> = _tasks.asStateFlow()

    private var activeTaskId: String? = null
    private var activeJob: Job? = null

    init {
        restoreQueueFromDisk()
    }

    private fun restoreQueueFromDisk() {
        val loaded = if (queueFile.exists()) {
            runCatching {
                json.decodeFromString(ListSerializer(DownloadTaskState.serializer()), queueFile.readText())
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val restored = loaded.mapNotNull { task ->
            val workDir = File(installer.getDownloadsRootDir(), task.game.releaseHash)
            val extractDir = File(workDir, "extracted")
            val existingApk = task.extractedApkPath?.let { File(it) }?.takeIf { it.exists() }
                ?: findExtractedApk(extractDir)

            when (task.status) {
                DownloadStatus.READY_TO_INSTALL, DownloadStatus.INSTALLING -> {
                    if (existingApk != null) {
                        task.copy(
                            status = DownloadStatus.READY_TO_INSTALL,
                            progress = 1f,
                            extractedApkPath = existingApk.absolutePath,
                            speedBytesPerSec = 0L,
                            etaSeconds = -1L,
                            statusDetail = "Ready to install"
                        )
                    } else {
                        null
                    }
                }
                DownloadStatus.DOWNLOADING,
                DownloadStatus.LISTING,
                DownloadStatus.EXTRACTING,
                DownloadStatus.QUEUED -> {
                    if (existingApk != null && !File(workDir, "archives").exists()) {
                        task.copy(
                            status = DownloadStatus.READY_TO_INSTALL,
                            progress = 1f,
                            extractedApkPath = existingApk.absolutePath,
                            speedBytesPerSec = 0L,
                            etaSeconds = -1L,
                            statusDetail = "Ready to install"
                        )
                    } else {
                        task.copy(
                            status = DownloadStatus.QUEUED,
                            speedBytesPerSec = 0L,
                            etaSeconds = -1L,
                            statusDetail = "Resuming download..."
                        )
                    }
                }
                DownloadStatus.PAUSED -> task.copy(speedBytesPerSec = 0L, etaSeconds = -1L)
                DownloadStatus.COMPLETED, DownloadStatus.FAILED, DownloadStatus.CANCELLED -> task
            }
        }

        _tasks.value = restored
        persistQueueNow(restored)

        if (restored.any { it.status == DownloadStatus.QUEUED }) {
            ensureServiceRunning()
            scheduleNext()
        }
    }

    fun enqueue(game: CatalogGame) {
        val existing = _tasks.value.firstOrNull {
            it.game.releaseHash == game.releaseHash &&
                it.status !in setOf(DownloadStatus.CANCELLED, DownloadStatus.FAILED, DownloadStatus.COMPLETED)
        }
        if (existing != null) {
            if (existing.status == DownloadStatus.PAUSED) resume(existing.id)
            return
        }

        val task = DownloadTaskState(
            id = game.releaseHash,
            game = game,
            status = DownloadStatus.QUEUED,
            statusDetail = "Queued for download"
        )
        _tasks.update { list -> list.filterNot { it.id == task.id } + task }
        persistQueueNow(_tasks.value)
        ensureServiceRunning()
        scheduleNext()
    }

    fun pause(taskId: String) {
        if (activeTaskId == taskId) {
            activeJob?.cancel()
            activeJob = null
            activeTaskId = null
        }
        updateTask(taskId, persistNow = true) {
            it.copy(
                status = DownloadStatus.PAUSED,
                speedBytesPerSec = 0L,
                etaSeconds = -1L,
                statusDetail = "Paused — tap Resume to continue"
            )
        }
        scheduleNext()
    }

    fun resume(taskId: String) {
        updateTask(taskId, persistNow = true) {
            it.copy(
                status = DownloadStatus.QUEUED,
                errorMessage = null,
                statusDetail = "Queued to resume"
            )
        }
        ensureServiceRunning()
        scheduleNext()
    }

    fun cancel(taskId: String) {
        if (activeTaskId == taskId) {
            activeJob?.cancel()
            activeJob = null
            activeTaskId = null
        }
        val task = _tasks.value.firstOrNull { it.id == taskId }
        if (task != null) {
            File(installer.getDownloadsRootDir(), task.game.releaseHash).deleteRecursively()
        }
        updateTask(taskId, persistNow = true) {
            it.copy(
                status = DownloadStatus.CANCELLED,
                speedBytesPerSec = 0L,
                etaSeconds = -1L,
                statusDetail = "Cancelled"
            )
        }
        scheduleNext()
    }

    fun removeTask(taskId: String) {
        if (activeTaskId == taskId) cancel(taskId)
        _tasks.update { list -> list.filterNot { it.id == taskId } }
        persistQueueNow(_tasks.value)
    }

    fun refreshSignatureStatus(taskId: String) {
        val task = _tasks.value.firstOrNull { it.id == taskId } ?: return
        val apkPath = task.extractedApkPath ?: return
        val check = installer.checkApkSignatureConflict(task.game.packageName, File(apkPath))
        val isConflict = check == SignatureCheckResult.CONFLICT
        if (task.signatureConflict != isConflict) {
            updateTask(taskId, persistNow = true) {
                it.copy(
                    signatureConflict = isConflict,
                    errorMessage = if (isConflict) it.errorMessage else null,
                    statusDetail = if (isConflict) {
                        "Uninstall existing version first (signature mismatch)"
                    } else {
                        "Ready to finish installation"
                    }
                )
            }
        }
    }

    fun triggerInstall(taskId: String) {
        val task = _tasks.value.firstOrNull { it.id == taskId } ?: return
        val apkPath = task.extractedApkPath ?: return
        val apkFile = File(apkPath)

        val check = installer.checkApkSignatureConflict(task.game.packageName, apkFile)
        if (check == SignatureCheckResult.CONFLICT) {
            updateTask(taskId, persistNow = true) {
                it.copy(
                    status = DownloadStatus.READY_TO_INSTALL,
                    signatureConflict = true,
                    errorMessage = "Installed copy has a different signature. Uninstall it first, then tap Finish.",
                    statusDetail = "Signature mismatch — uninstall current version first"
                )
            }
            return
        }

        val workDir = File(installer.getDownloadsRootDir(), task.game.releaseHash)
        val stagingDir = File(workDir, "extracted")
        val newlyPlacedObbs = installer.placeStagedObbsIfPossible(task.game.packageName, stagingDir)
        if (newlyPlacedObbs > 0) {
            updateTask(taskId, persistNow = true) { it.copy(obbFilesPlaced = it.obbFilesPlaced + newlyPlacedObbs) }
        }

        updateTask(taskId, persistNow = true) {
            it.copy(
                status = DownloadStatus.INSTALLING,
                signatureConflict = false,
                errorMessage = null,
                statusDetail = "Preparing system installer..."
            )
        }

        scope.launch {
            val res = installer.installViaPackageInstaller(apkFile, taskId, task.game.packageName)
            res.onFailure {
                // Fallback to ACTION_VIEW if PackageInstaller session fails to commit
                val fallback = installer.launchApkInstallerFallback(apkFile)
                fallback.onFailure { err ->
                    updateTask(taskId, persistNow = true) {
                        it.copy(
                            status = DownloadStatus.READY_TO_INSTALL,
                            errorMessage = err.message ?: "Could not launch installer",
                            statusDetail = "Tap Finish to try again"
                        )
                    }
                }
            }
        }
    }

    fun onInstallSessionSuccess(taskId: String, packageName: String) {
        onPackageInstalled(packageName)
        updateTask(taskId, persistNow = true) {
            it.copy(
                status = DownloadStatus.COMPLETED,
                progress = 1f,
                signatureConflict = false,
                errorMessage = null,
                statusDetail = "Installed"
            )
        }
    }

    fun onInstallSessionAborted(taskId: String) {
        updateTask(taskId, persistNow = true) {
            it.copy(
                status = DownloadStatus.READY_TO_INSTALL,
                statusDetail = "Ready to finish installation"
            )
        }
    }

    fun onInstallSessionConflict(taskId: String, detail: String) {
        updateTask(taskId, persistNow = true) {
            it.copy(
                status = DownloadStatus.READY_TO_INSTALL,
                signatureConflict = true,
                errorMessage = "Installed copy has a different signature (e.g. Meta Store or another release). Uninstall it first, then tap Finish.",
                statusDetail = "Uninstall existing version first"
            )
        }
    }

    fun onInstallSessionFailed(taskId: String, message: String) {
        updateTask(taskId, persistNow = true) {
            it.copy(
                status = DownloadStatus.READY_TO_INSTALL,
                errorMessage = message,
                statusDetail = message
            )
        }
    }

    fun onPackageRemoved(packageName: String) {
        var changed = false
        _tasks.update { list ->
            list.map { task ->
                if (task.game.packageName == packageName && task.signatureConflict) {
                    changed = true
                    task.copy(
                        signatureConflict = false,
                        errorMessage = null,
                        status = DownloadStatus.READY_TO_INSTALL,
                        statusDetail = "Old version removed — tap Finish to install"
                    )
                } else {
                    task
                }
            }
        }
        if (changed) persistQueueNow(_tasks.value)
    }

    fun onPackageInstalled(packageName: String) {
        var changed = false
        _tasks.update { list ->
            list.map { task ->
                if (task.game.packageName == packageName &&
                    task.status in setOf(DownloadStatus.READY_TO_INSTALL, DownloadStatus.INSTALLING)
                ) {
                    changed = true
                    File(installer.getDownloadsRootDir(), task.game.releaseHash).deleteRecursively()
                    task.copy(
                        status = DownloadStatus.COMPLETED,
                        progress = 1f,
                        statusDetail = "Installed on device"
                    )
                } else {
                    task
                }
            }
        }
        if (changed) persistQueueNow(_tasks.value)
    }

    private fun scheduleNext() {
        if (activeJob?.isActive == true) return
        val next = _tasks.value.firstOrNull { it.status == DownloadStatus.QUEUED }
        if (next == null) {
            DownloadService.stopIfIdle(context)
            return
        }

        activeTaskId = next.id
        activeJob = scope.launch {
            runTask(next)
            activeTaskId = null
            activeJob = null
            scheduleNext()
        }
    }

    private suspend fun runTask(initialTask: DownloadTaskState) {
        val taskId = initialTask.id
        val game = initialTask.game
        val config = prefsStore.mirrorConfig.value

        if (!config.isConfigured) {
            updateTask(taskId, persistNow = true) {
                it.copy(
                    status = DownloadStatus.FAILED,
                    errorMessage = "Mirror is not configured",
                    statusDetail = "Configure mirror in Settings"
                )
            }
            return
        }

        val workDir = File(installer.getDownloadsRootDir(), game.releaseHash)
        val archiveDir = File(workDir, "archives")
        val extractDir = File(workDir, "extracted")

        // If already extracted from a previous session and archives cleaned up, jump straight to install!
        val preExtractedApk = findExtractedApk(extractDir)
        if (preExtractedApk != null && !archiveDir.exists()) {
            updateTask(taskId, persistNow = true) {
                it.copy(
                    status = DownloadStatus.READY_TO_INSTALL,
                    progress = 1f,
                    extractedApkPath = preExtractedApk.absolutePath,
                    statusDetail = "Ready to install"
                )
            }
            return
        }

        try {
            updateTask(taskId, persistNow = true) {
                it.copy(
                    status = DownloadStatus.LISTING,
                    statusDetail = "Checking files on mirror...",
                    errorMessage = null
                )
            }

            val parts = downloader.listRemoteParts(game.releaseHash, config)
            val totalBytes = parts.sumOf { it.sizeBytes.coerceAtLeast(0L) }

            updateTask(taskId, persistNow = true) {
                it.copy(
                    status = DownloadStatus.DOWNLOADING,
                    totalBytes = totalBytes,
                    totalParts = parts.size,
                    currentPart = 1,
                    statusDetail = "Starting download (${parts.size} part${if (parts.size == 1) "" else "s"})..."
                )
            }

            val downloadedFiles = downloader.downloadParts(
                parts = parts,
                destDir = archiveDir,
                config = config
            ) { progress ->
                val ratio = if (progress.totalBytes > 0L) {
                    (progress.downloadedBytes.toFloat() / progress.totalBytes.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                updateTask(taskId, persistNow = false) {
                    it.copy(
                        status = DownloadStatus.DOWNLOADING,
                        progress = ratio,
                        downloadedBytes = progress.downloadedBytes,
                        totalBytes = progress.totalBytes,
                        speedBytesPerSec = progress.speedBytesPerSec,
                        etaSeconds = progress.etaSeconds,
                        currentPart = progress.currentPart,
                        totalParts = progress.totalParts,
                        statusDetail = "Part ${progress.currentPart}/${progress.totalParts} — ${progress.partName}"
                    )
                }
            }

            val sevenZipParts = downloadedFiles
                .filter { it.name.lowercase().contains(".7z") }
                .sortedBy { it.name }

            val extractedApk: File?
            val obbPlacedCount: Int
            val installTxt: String?

            if (sevenZipParts.isNotEmpty()) {
                updateTask(taskId, persistNow = true) {
                    it.copy(
                        status = DownloadStatus.EXTRACTING,
                        progress = 0f,
                        speedBytesPerSec = 0L,
                        etaSeconds = -1L,
                        statusDetail = "Extracting archive..."
                    )
                }

                val result = extractor.extractGameArchive(
                    archiveFiles = sevenZipParts,
                    stagingDir = extractDir,
                    packageName = game.packageName,
                    password = config.decodedPassword
                ) { extractProgress ->
                    updateTask(taskId, persistNow = false) {
                        it.copy(
                            status = DownloadStatus.EXTRACTING,
                            progress = extractProgress,
                            statusDetail = "Extracting (${(extractProgress * 100).toInt()}%)..."
                        )
                    }
                }

                archiveDir.deleteRecursively()

                extractedApk = result.apkFile
                obbPlacedCount = result.obbFilesPlaced
                installTxt = result.installTxtContent
            } else {
                extractedApk = downloadedFiles.firstOrNull { it.extension.equals("apk", ignoreCase = true) }
                obbPlacedCount = 0
                installTxt = null
            }

            if (extractedApk == null) {
                error("No .apk file found inside downloaded release")
            }

            val obbNote = if (obbPlacedCount > 0) " ($obbPlacedCount OBB file${if (obbPlacedCount == 1) "" else "s"} placed)" else ""
            val hasConflict = installer.checkApkSignatureConflict(game.packageName, extractedApk) == SignatureCheckResult.CONFLICT
            updateTask(taskId, persistNow = true) {
                it.copy(
                    status = DownloadStatus.READY_TO_INSTALL,
                    progress = 1f,
                    extractedApkPath = extractedApk.absolutePath,
                    obbFilesPlaced = obbPlacedCount,
                    hasInstallTxt = !installTxt.isNullOrBlank(),
                    installTxtContent = installTxt,
                    signatureConflict = hasConflict,
                    statusDetail = if (hasConflict) {
                        "Uninstall existing version first (signature mismatch)"
                    } else {
                        "Ready to finish$obbNote"
                    }
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            updateTask(taskId, persistNow = true) {
                it.copy(
                    status = DownloadStatus.FAILED,
                    speedBytesPerSec = 0L,
                    etaSeconds = -1L,
                    errorMessage = e.message ?: "Download failed",
                    statusDetail = e.message ?: "Download failed"
                )
            }
        }
    }

    private fun findExtractedApk(extractDir: File): File? {
        if (!extractDir.isDirectory) return null
        return extractDir.walkTopDown()
            .filter { it.isFile && it.extension.equals("apk", ignoreCase = true) }
            .maxByOrNull { it.length() }
    }

    private fun updateTask(
        taskId: String,
        persistNow: Boolean = false,
        transform: (DownloadTaskState) -> DownloadTaskState
    ) {
        var snapshot: List<DownloadTaskState> = emptyList()
        _tasks.update { list ->
            val next = list.map { if (it.id == taskId) transform(it) else it }
            snapshot = next
            next
        }
        val now = System.currentTimeMillis()
        if (persistNow || now - lastPersistMs >= 1500L) {
            lastPersistMs = now
            persistQueueNow(snapshot)
        }
    }

    private fun persistQueueNow(snapshot: List<DownloadTaskState>) {
        runCatching {
            val encoded = json.encodeToString(ListSerializer(DownloadTaskState.serializer()), snapshot)
            val tmp = File(queueFile.parentFile, "${queueFile.name}.tmp")
            tmp.writeText(encoded)
            if (!tmp.renameTo(queueFile)) {
                queueFile.writeText(encoded)
                tmp.delete()
            }
        }
    }

    private fun ensureServiceRunning() {
        val intent = Intent(context, DownloadService::class.java)
        runCatching { ContextCompat.startForegroundService(context, intent) }
    }
}
