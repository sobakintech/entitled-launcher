package app.entitled.launcher.data.network

import android.text.Html
import app.entitled.launcher.data.model.PublicJsonPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

class TelegramConfigFetcher(private val client: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true }

    private val messageRegex = Regex(
        """<div class="tgme_widget_message_text[^"]*"[^>]*>(.*?)</div>""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    private val jsonObjectRegex = Regex(
        """\{[^{}]*"baseUri"\s*:\s*"[^"]+"[^{}]*"password"\s*:\s*"[^"]+"[^{}]*\}""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    private val jsonObjectReverseRegex = Regex(
        """\{[^{}]*"password"\s*:\s*"[^"]+"[^{}]*"baseUri"\s*:\s*"[^"]+"[^{}]*\}""",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
    )

    suspend fun fetchFromTelegramChannel(channelHandle: String = "the_vrSrc"): Result<PublicJsonPayload> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanHandle = channelHandle.trim().removePrefix("@").ifBlank { "the_vrSrc" }
                val url = "https://t.me/s/$cleanHandle"
                val request = Request.Builder()
                    .url(url)
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                    )
                    .build()

                val html = client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        error("Telegram returned HTTP ${response.code}")
                    }
                    response.body?.string() ?: error("Empty response from Telegram")
                }

                // Scan messages newest-first so we always pick the latest mirror post
                val messages = messageRegex.findAll(html).toList().reversed()
                for (match in messages) {
                    val plain = decodeHtmlText(match.groupValues[1])
                    val parsed = extractPublicJson(plain)
                    if (parsed != null) return@runCatching parsed
                }

                // Fallback: search the entire decoded document
                val fallback = extractPublicJson(decodeHtmlText(html))
                fallback ?: error("No valid public JSON found in @$cleanHandle")
            }
        }

    fun parseManualJson(rawInput: String): Result<PublicJsonPayload> = runCatching {
        extractPublicJson(rawInput)
            ?: error("JSON must contain \"baseUri\" and \"password\" fields")
    }

    private fun extractPublicJson(text: String): PublicJsonPayload? {
        val candidate = jsonObjectRegex.find(text)?.value
            ?: jsonObjectReverseRegex.find(text)?.value
            ?: text.trim().takeIf { it.startsWith("{") && it.endsWith("}") }
            ?: return null

        val payload = runCatching {
            json.decodeFromString<PublicJsonPayload>(candidate)
        }.getOrNull() ?: return null

        if (payload.baseUri.isBlank() || payload.password.isBlank()) return null
        return payload.copy(
            baseUri = payload.baseUri.trim(),
            password = payload.password.trim()
        )
    }

    private fun decodeHtmlText(rawHtml: String): String {
        val withNewlines = rawHtml.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        return Html.fromHtml(withNewlines, Html.FROM_HTML_MODE_LEGACY).toString()
    }
}
