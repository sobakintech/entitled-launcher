package app.entitled.launcher.data.launcher

import android.content.Context
import app.entitled.launcher.data.model.MetaMetadataEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class MetaMetadataRepository(
    context: Context,
    private val httpClient: OkHttpClient
) {
    companion object {
        private val BASE_URLS = listOf(
            "https://raw.githubusercontent.com/threethan/MetaMetadata/main/data/common/",
            "https://raw.githubusercontent.com/threethan/MetaMetadata/main/data/sidequest/"
        )
        private const val NEGATIVE_TTL_MS = 24L * 60L * 60L * 1000L
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val cacheDir = File(context.cacheDir, "metametadata").apply { mkdirs() }
    private val memoryCache = ConcurrentHashMap<String, MetaMetadataEntry?>()
    private val negativeCache = ConcurrentHashMap<String, Long>()
    private val semaphore = Semaphore(6)

    /** Fast local-only lookup (memory + disk cache) with zero network I/O. */
    fun getCachedForPackage(packageName: String): MetaMetadataEntry? {
        memoryCache[packageName]?.let { return it }
        val diskFile = File(cacheDir, "$packageName.json")
        if (!diskFile.exists()) return null
        val cached = runCatching {
            json.decodeFromString<MetaMetadataEntry>(diskFile.readText())
        }.getOrNull() ?: return null
        memoryCache[packageName] = cached
        return cached
    }

    suspend fun getForPackage(packageName: String): MetaMetadataEntry? = withContext(Dispatchers.IO) {
        getCachedForPackage(packageName)?.let { return@withContext it }

        val negUntil = negativeCache[packageName]
        if (negUntil != null && System.currentTimeMillis() < negUntil) {
            return@withContext null
        }

        semaphore.withPermit {
            getCachedForPackage(packageName)?.let { return@withPermit it }

            var fetched: MetaMetadataEntry? = null
            for (baseUrl in BASE_URLS) {
                val req = Request.Builder()
                    .url("$baseUrl$packageName.json")
                    .get()
                    .build()

                fetched = runCatching {
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        val body = resp.body?.string().orEmpty()
                        if (body.isBlank()) return@use null
                        val entry = json.decodeFromString<MetaMetadataEntry>(body)
                        runCatching { diskFileWrite(packageName, body) }
                        entry
                    }
                }.getOrNull()

                if (fetched != null) break
            }

            if (fetched != null) {
                memoryCache[packageName] = fetched
            } else {
                negativeCache[packageName] = System.currentTimeMillis() + NEGATIVE_TTL_MS
            }
            fetched
        }
    }

    private fun diskFileWrite(packageName: String, body: String) {
        val diskFile = File(cacheDir, "$packageName.json")
        diskFile.writeText(body)
    }
}
