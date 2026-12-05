package app.entitled.launcher.data.catalog

import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.sf.sevenzipjbinding.ArchiveFormat
import net.sf.sevenzipjbinding.ExtractAskMode
import net.sf.sevenzipjbinding.ExtractOperationResult
import net.sf.sevenzipjbinding.IArchiveExtractCallback
import net.sf.sevenzipjbinding.ICryptoGetTextPassword
import net.sf.sevenzipjbinding.IInArchive
import net.sf.sevenzipjbinding.IInStream
import net.sf.sevenzipjbinding.ISequentialOutStream
import net.sf.sevenzipjbinding.PropID
import net.sf.sevenzipjbinding.SevenZip
import net.sf.sevenzipjbinding.SevenZipException
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import kotlin.math.min

data class GameExtractionResult(
    val apkFile: File?,
    val obbFilesPlaced: Int,
    val obbStagedFiles: List<File>,
    val installTxtContent: String?,
    val extractedRootDir: File
)

class SevenZipExtractor {
    companion object {
        @Volatile
        private var initialized = false

        private fun ensureInitialized() {
            if (!initialized) {
                synchronized(this) {
                    if (!initialized) {
                        runCatching { SevenZip.initSevenZipFromPlatformJAR() }
                        initialized = true
                    }
                }
            }
        }
    }

    suspend fun extractArchive(
        archiveFiles: List<File>,
        outputDir: File,
        password: String,
        onProgress: (Float) -> Unit = {}
    ): Unit = withContext(Dispatchers.IO) {
        ensureInitialized()
        if (archiveFiles.isEmpty()) error("No archive files provided")
        outputDir.mkdirs()

        val stream = ConcatenatedRandomAccessInStream(archiveFiles)
        var inArchive: IInArchive? = null
        try {
            val archive = SevenZip.openInArchive(ArchiveFormat.SEVEN_ZIP, stream, password)
            inArchive = archive
            val count = archive.numberOfItems
            val indices = IntArray(count) { it }
            val callback = DirectoryExtractCallback(
                archive = archive,
                outputDir = outputDir,
                password = password,
                directObbPackage = null,
                onProgress = onProgress
            )
            archive.extract(indices, false, callback)
            callback.throwIfFailed()
        } finally {
            runCatching { inArchive?.close() }
            runCatching { stream.close() }
        }
    }

    suspend fun extractGameArchive(
        archiveFiles: List<File>,
        stagingDir: File,
        packageName: String,
        password: String,
        onProgress: (Float) -> Unit = {}
    ): GameExtractionResult = withContext(Dispatchers.IO) {
        ensureInitialized()
        if (archiveFiles.isEmpty()) error("No archive parts found")
        stagingDir.mkdirs()

        val canWriteDirectObb = Environment.isExternalStorageManager()
        val directObbDir = if (canWriteDirectObb) {
            File(Environment.getExternalStorageDirectory(), "Android/obb/$packageName").apply { mkdirs() }
        } else {
            null
        }

        val stream = ConcatenatedRandomAccessInStream(archiveFiles)
        var inArchive: IInArchive? = null
        try {
            val archive = SevenZip.openInArchive(ArchiveFormat.SEVEN_ZIP, stream, password)
            inArchive = archive
            val count = archive.numberOfItems
            val indices = IntArray(count) { it }
            val callback = DirectoryExtractCallback(
                archive = archive,
                outputDir = stagingDir,
                password = password,
                directObbPackage = packageName,
                directObbDir = directObbDir,
                onProgress = onProgress
            )
            archive.extract(indices, false, callback)
            callback.throwIfFailed()

            val apk = callback.extractedFiles
                .filter { it.extension.equals("apk", ignoreCase = true) }
                .maxByOrNull { it.length() }

            val installTxt = callback.extractedFiles
                .firstOrNull { it.name.equals("install.txt", ignoreCase = true) }
                ?.let { runCatching { it.readText() }.getOrNull() }

            GameExtractionResult(
                apkFile = apk,
                obbFilesPlaced = callback.directObbCount,
                obbStagedFiles = callback.stagedObbFiles,
                installTxtContent = installTxt,
                extractedRootDir = stagingDir
            )
        } finally {
            runCatching { inArchive?.close() }
            runCatching { stream.close() }
        }
    }

    private class PasswordCallback(private val password: String) : ICryptoGetTextPassword {
        override fun cryptoGetTextPassword(): String = password
    }

    private class DirectoryExtractCallback(
        private val archive: IInArchive,
        private val outputDir: File,
        private val password: String,
        private val directObbPackage: String?,
        private val directObbDir: File? = null,
        private val onProgress: (Float) -> Unit
    ) : IArchiveExtractCallback, ICryptoGetTextPassword {

        private var totalBytes: Long = 0L
        private var currentStream: OutputStream? = null
        private var currentTarget: File? = null
        private var lastError: String? = null
        private var lastProgressSent: Float = -1f

        val extractedFiles = mutableListOf<File>()
        val stagedObbFiles = mutableListOf<File>()
        var directObbCount: Int = 0
            private set

        override fun cryptoGetTextPassword(): String = password

        override fun setTotal(total: Long) {
            totalBytes = total
        }

        override fun setCompleted(complete: Long) {
            if (totalBytes > 0L) {
                val ratio = (complete.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                if (ratio - lastProgressSent >= 0.005f || ratio >= 1f) {
                    lastProgressSent = ratio
                    onProgress(ratio)
                }
            }
        }

        override fun getStream(index: Int, extractAskMode: ExtractAskMode): ISequentialOutStream? {
            closeCurrent()
            if (extractAskMode != ExtractAskMode.EXTRACT) return null

            val isFolder = archive.getProperty(index, PropID.IS_FOLDER) as? Boolean ?: false
            val rawPath = (archive.getProperty(index, PropID.PATH) as? String ?: "entry_$index")
                .replace('\\', '/')
                .trimStart('/')

            if (rawPath.contains("..")) return null

            val targetFile = resolveTargetFile(rawPath, isFolder)
            if (isFolder) {
                targetFile.mkdirs()
                return null
            }

            targetFile.parentFile?.mkdirs()
            currentTarget = targetFile
            val out = BufferedOutputStream(FileOutputStream(targetFile), 65536)
            currentStream = out
            return ISequentialOutStream { data ->
                out.write(data)
                data.size
            }
        }

        private fun resolveTargetFile(rawPath: String, isFolder: Boolean): File {
            if (!isFolder && directObbPackage != null) {
                val lower = rawPath.lowercase()
                val fileName = rawPath.substringAfterLast('/')
                val isObb = lower.endsWith(".obb") ||
                    (rawPath.contains("/$directObbPackage/") && !lower.endsWith(".apk"))
                if (isObb) {
                    if (directObbDir != null) {
                        // Preserve any nested subdirectory under the package OBB folder if present
                        val marker = "$directObbPackage/"
                        val relativeUnderPkg = if (rawPath.contains(marker)) {
                            rawPath.substringAfter(marker)
                        } else {
                            fileName
                        }
                        val obbTarget = File(directObbDir, relativeUnderPkg)
                        directObbCount++
                        return obbTarget
                    } else {
                        val staged = File(outputDir, "staged_obb/$fileName")
                        stagedObbFiles.add(staged)
                        return staged
                    }
                }
            }
            return File(outputDir, rawPath)
        }

        override fun prepareOperation(extractAskMode: ExtractAskMode) = Unit

        override fun setOperationResult(extractOperationResult: ExtractOperationResult) {
            val target = currentTarget
            closeCurrent()
            if (extractOperationResult == ExtractOperationResult.OK) {
                if (target != null) extractedFiles.add(target)
            } else {
                lastError = "7z extraction failed: $extractOperationResult"
            }
        }

        fun throwIfFailed() {
            closeCurrent()
            lastError?.let { throw SevenZipException(it) }
        }

        private fun closeCurrent() {
            runCatching { currentStream?.flush() }
            runCatching { currentStream?.close() }
            currentStream = null
            currentTarget = null
        }
    }

    /**
     * Presents one or more split `.7z.001`, `.7z.002`, ... volume files as a single
     * contiguous seekable [IInStream] for 7-Zip-JBinding.
     */
    private class ConcatenatedRandomAccessInStream(files: List<File>) : IInStream {
        private val sortedFiles = files.sortedBy { it.name }
        private val rafs = sortedFiles.map { RandomAccessFile(it, "r") }
        private val offsets = LongArray(rafs.size)
        private val lengths = LongArray(rafs.size)
        private val totalLength: Long
        private var position: Long = 0L

        init {
            var acc = 0L
            for (i in rafs.indices) {
                offsets[i] = acc
                val len = rafs[i].length()
                lengths[i] = len
                acc += len
            }
            totalLength = acc
        }

        override fun seek(offset: Long, seekOrigin: Int): Long {
            val target = when (seekOrigin) {
                IInStream.SEEK_SET -> offset
                IInStream.SEEK_CUR -> position + offset
                IInStream.SEEK_END -> totalLength + offset
                else -> throw SevenZipException("Unsupported seek origin: $seekOrigin")
            }
            if (target < 0L) throw SevenZipException("Negative seek position: $target")
            position = target.coerceAtMost(totalLength)
            return position
        }

        override fun read(data: ByteArray): Int {
            if (position >= totalLength || data.isEmpty()) return 0
            val partIdx = findPartIndex(position)
            val partOffset = position - offsets[partIdx]
            val availableInPart = (lengths[partIdx] - partOffset).coerceAtLeast(0L)
            if (availableInPart == 0L) return 0

            val toRead = min(data.size.toLong(), availableInPart).toInt()
            val raf = rafs[partIdx]
            raf.seek(partOffset)
            val read = raf.read(data, 0, toRead)
            if (read > 0) {
                position += read
                return read
            }
            return 0
        }

        private fun findPartIndex(pos: Long): Int {
            var low = 0
            var high = offsets.lastIndex
            while (low <= high) {
                val mid = (low + high) ushr 1
                val start = offsets[mid]
                val end = start + lengths[mid]
                when {
                    pos < start -> high = mid - 1
                    pos >= end -> low = mid + 1
                    else -> return mid
                }
            }
            return offsets.lastIndex
        }

        override fun close() {
            rafs.forEach { runCatching { it.close() } }
        }
    }
}
