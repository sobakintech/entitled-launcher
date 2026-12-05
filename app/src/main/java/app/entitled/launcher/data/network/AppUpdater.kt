package app.entitled.launcher.data.network

import android.content.Context
import app.entitled.launcher.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val body: String = "",
    val assets: List<GitHubAssetDto> = emptyList()
)

@Serializable
private data class GitHubAssetDto(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val downloadUrl: String = ""
)

data class AppReleaseInfo(
    val tag: String,
    val versionCode: Int,
    val apkUrl: String,
    val apkSizeBytes: Long,
    val notes: String
)

sealed interface SelfUpdateState {
    data object Idle : SelfUpdateState
    data object Checking : SelfUpdateState
    data object UpToDate : SelfUpdateState
    data class Available(val release: AppReleaseInfo) : SelfUpdateState
    data class Downloading(val release: AppReleaseInfo, val progress: Float) : SelfUpdateState
    data class Installing(val release: AppReleaseInfo) : SelfUpdateState
    data class Error(val message: String) : SelfUpdateState
}

class AppUpdater(
    private val context: Context,
    private val httpClient: OkHttpClient
) {
    companion object {
        private const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/sobakintech/entitled-launcher/releases/latest"
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val _state = MutableStateFlow<SelfUpdateState>(SelfUpdateState.Idle)
    val state: StateFlow<SelfUpdateState> = _state.asStateFlow()

    fun setState(next: SelfUpdateState) {
        _state.value = next
    }

    fun onInstallAborted() {
        val current = _state.value
        if (current is SelfUpdateState.Installing) {
            _state.value = SelfUpdateState.Available(current.release)
        }
    }

    fun onInstallFailed(message: String) {
        _state.value = SelfUpdateState.Error(message)
    }

    suspend fun checkLatestRelease(): Result<AppReleaseInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(LATEST_RELEASE_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Entitled/${BuildConfig.VERSION_NAME}")
                .get()
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 404) return@use null
                if (!resp.isSuccessful) error("GitHub returned HTTP ${resp.code}")
                val raw = resp.body?.string().orEmpty()
                if (raw.isBlank()) return@use null

                val dto = json.decodeFromString<GitHubReleaseDto>(raw)
                val apkAsset = dto.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                    ?: return@use null
                val numericVersion = dto.tagName
                    .trim()
                    .removePrefix("v")
                    .removePrefix("V")
                    .filter(Char::isDigit)
                    .toIntOrNull()
                    ?: return@use null

                if (numericVersion <= BuildConfig.VERSION_CODE) {
                    return@use null
                }

                AppReleaseInfo(
                    tag = dto.tagName.ifBlank { "v$numericVersion" },
                    versionCode = numericVersion,
                    apkUrl = apkAsset.downloadUrl,
                    apkSizeBytes = apkAsset.size,
                    notes = dto.body.trim()
                )
            }
        }
    }

    suspend fun downloadReleaseApk(
        release: AppReleaseInfo,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val updateDir = File(context.cacheDir, "self_update").apply {
                if (exists()) listFiles()?.forEach { it.delete() }
                mkdirs()
            }
            val outFile = File(updateDir, "entitled-${release.versionCode}.apk")
            val tmpFile = File(updateDir, "entitled-${release.versionCode}.apk.tmp")

            val req = Request.Builder()
                .url(release.apkUrl)
                .header("User-Agent", "Entitled/${BuildConfig.VERSION_NAME}")
                .get()
                .build()

            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Download failed (HTTP ${resp.code})")
                val body = resp.body ?: error("Empty APK response")
                val total = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes
                val buf = ByteArray(65536)
                var copied = 0L
                var lastReport = 0L

                FileOutputStream(tmpFile).use { out ->
                    body.byteStream().use { input ->
                        while (true) {
                            val read = input.read(buf)
                            if (read == -1) break
                            out.write(buf, 0, read)
                            copied += read
                            if (total > 0L && copied - lastReport >= 131_072L) {
                                lastReport = copied
                                onProgress((copied.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
            }

            if (outFile.exists()) outFile.delete()
            if (!tmpFile.renameTo(outFile)) {
                tmpFile.copyTo(outFile, overwrite = true)
                tmpFile.delete()
            }
            onProgress(1f)
            outFile
        }
    }
}
