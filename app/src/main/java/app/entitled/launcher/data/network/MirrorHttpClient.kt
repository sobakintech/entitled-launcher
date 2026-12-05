package app.entitled.launcher.data.network

import app.entitled.launcher.BuildConfig
import app.entitled.launcher.data.model.MirrorConfig
import app.entitled.launcher.data.storage.PreferencesStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.MessageDigest
import java.time.Instant
import java.util.concurrent.TimeUnit

class MirrorHttpClient(private val prefsStore: PreferencesStore) {
    companion object {
        const val RCLONE_USER_AGENT = "rclone/v1.70"

        fun releaseNameHash(releaseName: String): String {
            val md = MessageDigest.getInstance("MD5")
            val digest = md.digest("$releaseName\n".toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val keyMutex = Mutex()
    private var cachedDynamicKey: String? = null
    private var cachedDynamicKeyBaseUri: String? = null
    private var cachedDynamicKeyRefreshAtMs: Long = 0L
    private var keyBackoffUntilMs: Long = 0L

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    val downloadClient: OkHttpClient = OkHttpClient.Builder()
        .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    @Serializable
    private data class KeyRequestBody(
        val client_id: String,
        val build_secret: String,
        val install_id: String,
        val app_version: String
    )

    @Serializable
    private data class KeyResponseBody(
        val apiKey: String? = null,
        val refreshAfter: String? = null
    )

    suspend fun resolveApiKey(config: MirrorConfig): String {
        val hasKeyServiceCreds = config.clientId.isNotBlank() && config.buildSecret.isNotBlank()
        val baseUri = config.normalizedBaseUri
        if (!hasKeyServiceCreds || baseUri.isBlank()) {
            return config.apiKey.ifBlank { BuildConfig.DEFAULT_API_KEY }
        }

        val now = System.currentTimeMillis()
        if (cachedDynamicKey != null &&
            cachedDynamicKeyBaseUri == baseUri &&
            now < cachedDynamicKeyRefreshAtMs
        ) {
            return cachedDynamicKey!!
        }

        if (now < keyBackoffUntilMs) {
            return config.apiKey.ifBlank { BuildConfig.DEFAULT_API_KEY }
        }

        return keyMutex.withLock {
            val nowLocked = System.currentTimeMillis()
            if (cachedDynamicKey != null &&
                cachedDynamicKeyBaseUri == baseUri &&
                nowLocked < cachedDynamicKeyRefreshAtMs
            ) {
                return@withLock cachedDynamicKey!!
            }

            try {
                val payload = json.encodeToString(
                    KeyRequestBody.serializer(),
                    KeyRequestBody(
                        client_id = config.clientId,
                        build_secret = config.buildSecret,
                        install_id = prefsStore.installId,
                        app_version = BuildConfig.VERSION_NAME
                    )
                )
                val req = Request.Builder()
                    .url("${baseUri.trimEnd('/')}/key")
                    .header("User-Agent", RCLONE_USER_AGENT)
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()

                withContext(Dispatchers.IO) {
                    httpClient.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val body = resp.body?.string().orEmpty()
                            val parsed = json.decodeFromString<KeyResponseBody>(body)
                            val key = parsed.apiKey
                            if (!key.isNullOrBlank()) {
                                val refreshAt = parsed.refreshAfter?.let {
                                    runCatching { Instant.parse(it).toEpochMilli() }.getOrNull()
                                } ?: (System.currentTimeMillis() + 60 * 60_000L)
                                cachedDynamicKey = key
                                cachedDynamicKeyBaseUri = baseUri
                                cachedDynamicKeyRefreshAtMs = refreshAt
                                return@withContext key
                            }
                        } else if (resp.code == 429 || resp.code == 403) {
                            keyBackoffUntilMs = System.currentTimeMillis() + 5 * 60_000L
                        }
                        config.apiKey.ifBlank { BuildConfig.DEFAULT_API_KEY }
                    }
                }
            } catch (_: Exception) {
                keyBackoffUntilMs = System.currentTimeMillis() + 2 * 60_000L
                config.apiKey.ifBlank { BuildConfig.DEFAULT_API_KEY }
            }
        }
    }

    fun invalidateDynamicKey() {
        cachedDynamicKey = null
    }

    suspend fun mirrorRequestBuilder(url: String, config: MirrorConfig): Request.Builder {
        val key = resolveApiKey(config)
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", RCLONE_USER_AGENT)
        if (key.isNotBlank()) {
            builder.header("X-API-Key", key)
        }
        return builder
    }
}
