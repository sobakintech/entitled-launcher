package app.entitled.launcher.data.download

import app.entitled.launcher.data.model.MirrorConfig
import app.entitled.launcher.data.network.MirrorHttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.net.URLDecoder

data class RemoteArchivePart(
    val name: String,
    val url: String,
    val sizeBytes: Long
)

data class DownloadProgress(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
    val etaSeconds: Long,
    val currentPart: Int,
    val totalParts: Int,
    val partName: String
)

class GameDownloader(private val mirrorHttp: MirrorHttpClient) {
    private val hrefRegex = Regex("""href=["']([^"']+)["']""", RegexOption.IGNORE_CASE)

    suspend fun listRemoteParts(
        releaseHash: String,
        config: MirrorConfig
    ): List<RemoteArchivePart> = withContext(Dispatchers.IO) {
        val dirUrl = "${config.normalizedBaseUri}$releaseHash/"
        val req = mirrorHttp.mirrorRequestBuilder(dirUrl, config).get().build()

        val html = mirrorHttp.httpClient.newCall(req).execute().use { resp ->
            if (resp.code == 403) {
                mirrorHttp.invalidateDynamicKey()
                error("Mirror returned 403 Forbidden (check X-API-Key)")
            }
            if (resp.code == 404) {
                error("Game folder not found on mirror (HTTP 404)")
            }
            if (!resp.isSuccessful) {
                error("Failed to list game files (HTTP ${resp.code})")
            }
            resp.body?.string().orEmpty()
        }

        val baseUri = URI(dirUrl)
        val rawLinks = linkedMapOf<String, String>()
        for (match in hrefRegex.findAll(html)) {
            val href = match.groupValues[1].trim()
            if (href.isEmpty() ||
                href == "../" ||
                href == ".." ||
                href.startsWith("?") ||
                href.startsWith("#") ||
                href.endsWith("/")
            ) {
                continue
            }
            val resolved = runCatching { baseUri.resolve(href).toString() }.getOrNull() ?: continue
            val rawName = resolved.substringAfterLast('/').substringBefore('?')
            val decodedName = runCatching { URLDecoder.decode(rawName, "UTF-8") }.getOrDefault(rawName)
            if (decodedName.isNotBlank() && decodedName != "..") {
                rawLinks[decodedName] = resolved
            }
        }

        val archiveEntries = rawLinks.entries
            .filter { (name, _) ->
                val lower = name.lowercase()
                lower.contains(".7z") || lower.endsWith(".apk") || lower.endsWith(".obb")
            }
            .ifEmpty { rawLinks.entries.toList() }
            .sortedBy { it.key }

        if (archiveEntries.isEmpty()) {
            error("No downloadable files found in mirror directory")
        }

        archiveEntries.map { (name, url) ->
            currentCoroutineContext().ensureActive()
            val headReq = mirrorHttp.mirrorRequestBuilder(url, config).head().build()
            val size = runCatching {
                mirrorHttp.httpClient.newCall(headReq).execute().use { resp ->
                    resp.header("Content-Length")?.toLongOrNull() ?: -1L
                }
            }.getOrDefault(-1L)
            RemoteArchivePart(name = name, url = url, sizeBytes = size)
        }
    }

    suspend fun downloadParts(
        parts: List<RemoteArchivePart>,
        destDir: File,
        config: MirrorConfig,
        onProgress: (DownloadProgress) -> Unit
    ): List<File> = withContext(Dispatchers.IO) {
        destDir.mkdirs()
        val totalKnownBytes = parts.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        val downloadedFiles = mutableListOf<File>()

        var completedPreviousBytes = 0L
        val windowStart = System.nanoTime()
        var sessionBytesRead = 0L
        var lastEmitMs = 0L

        parts.forEachIndexed { index, part ->
            currentCoroutineContext().ensureActive()
            val finalFile = File(destDir, part.name)
            val partialFile = File(destDir, "${part.name}.part")

            if (finalFile.exists() && part.sizeBytes > 0L && finalFile.length() == part.sizeBytes) {
                completedPreviousBytes += finalFile.length()
                downloadedFiles.add(finalFile)
                onProgress(
                    DownloadProgress(
                        downloadedBytes = completedPreviousBytes,
                        totalBytes = totalKnownBytes,
                        speedBytesPerSec = 0L,
                        etaSeconds = -1L,
                        currentPart = index + 1,
                        totalParts = parts.size,
                        partName = part.name
                    )
                )
                return@forEachIndexed
            }

            var existingOffset = if (partialFile.exists()) partialFile.length() else 0L
            if (part.sizeBytes > 0L && existingOffset > part.sizeBytes) {
                partialFile.delete()
                existingOffset = 0L
            }

            val reqBuilder = mirrorHttp.mirrorRequestBuilder(part.url, config).get()
            if (existingOffset > 0L) {
                reqBuilder.header("Range", "bytes=$existingOffset-")
            }

            mirrorHttp.downloadClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 403) {
                    mirrorHttp.invalidateDynamicKey()
                    error("Mirror returned 403 Forbidden during download")
                }
                if (resp.code == 416) {
                    // Already fully downloaded in partialFile
                    if (partialFile.exists()) {
                        partialFile.renameTo(finalFile)
                        completedPreviousBytes += finalFile.length()
                        downloadedFiles.add(finalFile)
                        return@use
                    }
                }
                if (!resp.isSuccessful && resp.code != 206) {
                    error("Download failed for ${part.name} (HTTP ${resp.code})")
                }

                val isResumed = resp.code == 206 && existingOffset > 0L
                val startOffset = if (isResumed) existingOffset else 0L
                val bodyStream = resp.body?.byteStream() ?: error("Empty response stream for ${part.name}")

                FileOutputStream(partialFile, isResumed).use { out ->
                    val buffer = ByteArray(131_072)
                    var partDownloaded = startOffset
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = bodyStream.read(buffer)
                        if (read == -1) break
                        out.write(buffer, 0, read)
                        partDownloaded += read
                        sessionBytesRead += read

                        val nowMs = System.currentTimeMillis()
                        if (nowMs - lastEmitMs >= 200L) {
                            lastEmitMs = nowMs
                            val elapsedSec = ((System.nanoTime() - windowStart) / 1_000_000_000.0)
                                .coerceAtLeast(0.1)
                            val speed = (sessionBytesRead / elapsedSec).toLong()
                            val overallDownloaded = completedPreviousBytes + partDownloaded
                            val remaining = (totalKnownBytes - overallDownloaded).coerceAtLeast(0L)
                            val eta = if (speed > 0L && totalKnownBytes > 0L) remaining / speed else -1L

                            onProgress(
                                DownloadProgress(
                                    downloadedBytes = overallDownloaded,
                                    totalBytes = totalKnownBytes,
                                    speedBytesPerSec = speed,
                                    etaSeconds = eta,
                                    currentPart = index + 1,
                                    totalParts = parts.size,
                                    partName = part.name
                                )
                            )
                        }
                    }
                    out.flush()
                }
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partialFile.renameTo(finalFile)) {
                partialFile.copyTo(finalFile, overwrite = true)
                partialFile.delete()
            }

            completedPreviousBytes += finalFile.length()
            downloadedFiles.add(finalFile)
        }

        downloadedFiles
    }
}
