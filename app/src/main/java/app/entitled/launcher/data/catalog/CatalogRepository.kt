package app.entitled.launcher.data.catalog

import android.content.Context
import app.entitled.launcher.data.model.CatalogGame
import app.entitled.launcher.data.model.CatalogSyncState
import app.entitled.launcher.data.model.MirrorConfig
import app.entitled.launcher.data.network.MirrorHttpClient
import app.entitled.launcher.data.network.TelegramConfigFetcher
import app.entitled.launcher.data.storage.PreferencesStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream

class CatalogRepository(
    private val context: Context,
    private val prefsStore: PreferencesStore,
    private val mirrorHttp: MirrorHttpClient,
    private val telegramFetcher: TelegramConfigFetcher,
    private val extractor: SevenZipExtractor
) {
    private val json = Json { ignoreUnknownKeys = true }

    private val metaDir = File(context.filesDir, "catalog_meta")
    private val metaArchiveFile = File(context.filesDir, "meta.7z")
    private val catalogCacheFile = File(context.filesDir, "catalog_cache.json")

    private val _games = MutableStateFlow<List<CatalogGame>>(loadCachedCatalog())
    val games: StateFlow<List<CatalogGame>> = _games.asStateFlow()

    @Volatile
    private var gameNameByPackage: Map<String, String> = buildNameIndex(_games.value)

    private fun buildNameIndex(list: List<CatalogGame>): Map<String, String> {
        val map = HashMap<String, String>(list.size)
        for (game in list) {
            val key = game.packageName.trim().lowercase()
            if (key.isNotEmpty() && game.gameName.isNotBlank()) {
                map.putIfAbsent(key, game.gameName.trim())
            }
        }
        return map
    }

    fun findGameNameForPackage(packageName: String): String? {
        return gameNameByPackage[packageName.trim().lowercase()]
    }

    private val _syncState = MutableStateFlow<CatalogSyncState>(CatalogSyncState.Idle)
    val syncState: StateFlow<CatalogSyncState> = _syncState.asStateFlow()

    private fun loadCachedCatalog(): List<CatalogGame> {
        if (!catalogCacheFile.exists()) return emptyList()
        return runCatching {
            json.decodeFromString(ListSerializer(CatalogGame.serializer()), catalogCacheFile.readText())
        }.getOrDefault(emptyList())
    }

    suspend fun syncFromTelegramAndRefresh(forceMetaDownload: Boolean = false): Result<Int> {
        _syncState.value = CatalogSyncState.Syncing("Fetching mirror JSON from Telegram...")
        val channel = prefsStore.mirrorConfig.value.telegramChannel
        val tgResult = telegramFetcher.fetchFromTelegramChannel(channel)
        tgResult.onSuccess { payload ->
            prefsStore.updateMirrorConfig { current ->
                val uriChanged = current.baseUri != payload.baseUri
                current.copy(
                    baseUri = payload.baseUri,
                    passwordBase64 = payload.password,
                    metaEtag = if (uriChanged) "" else current.metaEtag,
                    metaLastModified = if (uriChanged) "" else current.metaLastModified
                )
            }
        }.onFailure { err ->
            if (!prefsStore.mirrorConfig.value.isConfigured) {
                val msg = "Telegram fetch failed: ${err.message}"
                _syncState.value = CatalogSyncState.Error(msg)
                return Result.failure(IllegalStateException(msg, err))
            }
        }
        return refreshCatalog(forceDownload = forceMetaDownload)
    }

    suspend fun refreshCatalog(forceDownload: Boolean = false): Result<Int> = withContext(Dispatchers.IO) {
        val config = prefsStore.mirrorConfig.value
        if (!config.isConfigured) {
            val msg = "No mirror configured. Tap 'Sync from Telegram' or paste Public JSON in Settings."
            _syncState.value = CatalogSyncState.Error(msg)
            return@withContext Result.failure(IllegalStateException(msg))
        }

        try {
            _syncState.value = CatalogSyncState.Syncing("Connecting to mirror...")
            val metaUrl = "${config.normalizedBaseUri}meta.7z"
            val reqBuilder = mirrorHttp.mirrorRequestBuilder(metaUrl, config)
            if (!forceDownload && metaArchiveFile.exists() && config.metaEtag.isNotBlank()) {
                reqBuilder.header("If-None-Match", config.metaEtag)
            }

            var downloadedNewArchive = false
            mirrorHttp.downloadClient.newCall(reqBuilder.build()).execute().use { response ->
                when {
                    response.code == 304 -> {
                        downloadedNewArchive = false
                    }
                    response.code == 403 -> {
                        mirrorHttp.invalidateDynamicKey()
                        error("Mirror returned 403 Forbidden. Check your X-API-Key in Settings.")
                    }
                    !response.isSuccessful -> {
                        error("Mirror returned HTTP ${response.code} for meta.7z")
                    }
                    else -> {
                        val total = response.body?.contentLength() ?: -1L
                        val bodyStream = response.body?.byteStream() ?: error("Empty meta.7z response")
                        val tmpArchive = File(context.filesDir, "meta.7z.tmp")

                        _syncState.value = CatalogSyncState.Syncing("Downloading catalog metadata...", 0f)
                        FileOutputStream(tmpArchive).use { out ->
                            val buf = ByteArray(65536)
                            var copied = 0L
                            var lastReport = 0L
                            while (true) {
                                val read = bodyStream.read(buf)
                                if (read == -1) break
                                out.write(buf, 0, read)
                                copied += read
                                if (total > 0L && copied - lastReport >= 262_144L) {
                                    lastReport = copied
                                    val progress = (copied.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                    val mbDone = copied / (1024.0 * 1024.0)
                                    val mbTotal = total / (1024.0 * 1024.0)
                                    _syncState.value = CatalogSyncState.Syncing(
                                        stage = "Downloading meta.7z (%.1f / %.1f MB)".format(mbDone, mbTotal),
                                        progress = progress
                                    )
                                }
                            }
                        }

                        if (!tmpArchive.renameTo(metaArchiveFile)) {
                            tmpArchive.copyTo(metaArchiveFile, overwrite = true)
                            tmpArchive.delete()
                        }

                        val newEtag = response.header("ETag").orEmpty()
                        val newLastMod = response.header("Last-Modified").orEmpty()
                        prefsStore.updateMirrorConfig {
                            it.copy(
                                metaEtag = newEtag,
                                metaLastModified = newLastMod,
                                lastSyncedEpochMs = System.currentTimeMillis()
                            )
                        }
                        downloadedNewArchive = true
                    }
                }
            }

            if (downloadedNewArchive || !hasExtractedGameList()) {
                _syncState.value = CatalogSyncState.Syncing("Extracting meta.7z...", 0f)
                val extractTemp = File(context.filesDir, "catalog_meta_new")
                if (extractTemp.exists()) extractTemp.deleteRecursively()
                extractTemp.mkdirs()

                extractor.extractArchive(
                    archiveFiles = listOf(metaArchiveFile),
                    outputDir = extractTemp,
                    password = config.decodedPassword,
                    onProgress = { p ->
                        _syncState.value = CatalogSyncState.Syncing(
                            stage = "Extracting catalog (${(p * 100).toInt()}%)...",
                            progress = p
                        )
                    }
                )

                if (metaDir.exists()) metaDir.deleteRecursively()
                if (!extractTemp.renameTo(metaDir)) {
                    extractTemp.copyRecursively(metaDir, overwrite = true)
                    extractTemp.deleteRecursively()
                }
            }

            _syncState.value = CatalogSyncState.Syncing("Parsing game list...")
            val parsedGames = parseExtractedMetadata()
            gameNameByPackage = buildNameIndex(parsedGames)
            _games.value = parsedGames
            saveCatalogCache(parsedGames)
            prefsStore.updateMirrorConfig { it.copy(lastSyncedEpochMs = System.currentTimeMillis()) }
            _syncState.value = CatalogSyncState.Idle
            Result.success(parsedGames.size)
        } catch (e: Exception) {
            val msg = e.message ?: "Failed to sync catalog"
            _syncState.value = CatalogSyncState.Error(msg)
            Result.failure(e)
        }
    }

    fun readGameNote(game: CatalogGame): String? {
        val path = game.notePath ?: return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching { file.readText().trim() }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    fun findThumbnailForPackage(packageName: String): String? {
        val thumbDir = findMetaSubdir("thumbnails") ?: return null
        for (ext in listOf("jpg", "jpeg", "png", "webp")) {
            val f = File(thumbDir, "$packageName.$ext")
            if (f.exists()) return f.absolutePath
        }
        return null
    }

    private fun hasExtractedGameList(): Boolean = findGameListFile() != null

    private fun findGameListFile(): File? {
        if (!metaDir.exists()) return null
        return metaDir.walkTopDown()
            .maxDepth(3)
            .firstOrNull { it.isFile && it.name.endsWith("ameList.txt", ignoreCase = true) }
    }

    private fun findMetaSubdir(name: String): File? {
        val dotMeta = File(metaDir, ".meta/$name")
        if (dotMeta.isDirectory) return dotMeta
        val direct = File(metaDir, name)
        if (direct.isDirectory) return direct
        return metaDir.walkTopDown()
            .maxDepth(3)
            .firstOrNull { it.isDirectory && it.name.equals(name, ignoreCase = true) }
    }

    private fun parseExtractedMetadata(): List<CatalogGame> {
        val listFile = findGameListFile() ?: error("Game list (*ameList.txt) not found inside meta.7z")

        val thumbDir = findMetaSubdir("thumbnails")
        val thumbMap = mutableMapOf<String, String>()
        thumbDir?.listFiles()?.forEach { file ->
            if (file.isFile) {
                thumbMap[file.nameWithoutExtension.lowercase()] = file.absolutePath
            }
        }

        val notesDir = findMetaSubdir("notes")
        val notesMap = mutableMapOf<String, String>()
        notesDir?.listFiles()?.forEach { file ->
            if (file.isFile) {
                notesMap[file.nameWithoutExtension.lowercase()] = file.absolutePath
            }
        }

        val lines = listFile.readLines(Charsets.UTF_8)
        val result = ArrayList<CatalogGame>(lines.size)

        for (index in 1 until lines.size) {
            val line = lines[index].trim()
            if (line.isEmpty()) continue
            val cols = line.split(';')
            if (cols.size < 4) continue

            val gameName = cols.getOrNull(0)?.trim().orEmpty()
            val releaseName = cols.getOrNull(1)?.trim().orEmpty()
            val packageName = cols.getOrNull(2)?.trim().orEmpty()
            val versionCode = cols.getOrNull(3)?.trim()?.toLongOrNull() ?: 0L
            val lastUpdated = cols.getOrNull(4)?.trim().orEmpty()
            val sizeMb = cols.getOrNull(5)?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0

            if (gameName.isEmpty() || releaseName.isEmpty()) continue

            val thumb = thumbMap[packageName.lowercase()]
                ?: thumbMap[releaseName.lowercase()]
                ?: thumbMap[gameName.lowercase()]
            val note = notesMap[releaseName.lowercase()]
                ?: notesMap[packageName.lowercase()]
                ?: notesMap[gameName.lowercase()]

            result.add(
                CatalogGame(
                    gameName = gameName,
                    releaseName = releaseName,
                    packageName = packageName,
                    versionCode = versionCode,
                    lastUpdated = lastUpdated,
                    sizeMb = sizeMb,
                    releaseHash = MirrorHttpClient.releaseNameHash(releaseName),
                    thumbnailPath = thumb,
                    notePath = note
                )
            )
        }

        return result.sortedBy { it.gameName.lowercase() }
    }

    private fun saveCatalogCache(games: List<CatalogGame>) {
        runCatching {
            val tmp = File(context.filesDir, "catalog_cache.json.tmp")
            tmp.writeText(json.encodeToString(ListSerializer(CatalogGame.serializer()), games))
            if (!tmp.renameTo(catalogCacheFile)) {
                catalogCacheFile.writeText(tmp.readText())
                tmp.delete()
            }
        }
    }
}
