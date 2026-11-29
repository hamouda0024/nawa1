package com.example.nq.core

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class WebBlockedException(message: String) : IOException(message)

data class WebFetchOutcome(
    val allowed: Boolean,
    val sourceUrl: String,
    val title: String,
    val sandboxedContent: String,
    val byteCount: Int
)

/**
 * Controlled opt-in web fetcher (Spec Sections 2.1, 5.5, 12, 15).
 * Enforces a hard OkHttp Interceptor kill-switch: when webEnabledProvider() returns false,
 * ZERO network connections are permitted at the transport boundary.
 */
class WebFetcher(
    private val webEnabledProvider: () -> Boolean
) {
    private val maxBytes = 256 * 1024

    private val killSwitchInterceptor = Interceptor { chain ->
        if (!webEnabledProvider()) {
            throw WebBlockedException("Internet access is disabled by user privacy switch (0 requests sent).")
        }
        chain.proceed(chain.request())
    }

    val client: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(killSwitchInterceptor)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    fun fetchSafely(queryOrUrl: String): WebFetchOutcome {
        if (!webEnabledProvider()) {
            return WebFetchOutcome(
                allowed = false,
                sourceUrl = "",
                title = "الإنترنت مغلق",
                sandboxedContent = "تم حظر الاتصال الشبكي: مفتاح الإنترنت مغلق افتراضياً حفاظاً على الخصوصية (0 طلبات شبكية). فعّل المفتاح من الشريط العلوي للمتابعة.",
                byteCount = 0
            )
        }

        val trimmed = queryOrUrl.trim()
        val isDirectUrl = trimmed.startsWith("http://") || trimmed.startsWith("https://")
        return if (isDirectUrl) {
            fetchWebPage(trimmed)
        } else {
            fetchWikipediaSummary(trimmed)
        }
    }

    private fun fetchWikipediaSummary(topic: String): WebFetchOutcome {
        val isArabic = topic.any { it in '\u0600'..'\u06FF' }
        val lang = if (isArabic) "ar" else "en"
        val encoded = URLEncoder.encode(topic.replace(" ", "_"), "UTF-8")
        val url = "https://$lang.wikipedia.org/api/rest_v1/page/summary/$encoded"

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "NQ-Agent-Android/1.0 (Local Privacy Assistant)")
            .build()

        client.newCall(request).execute().use { response ->
            val raw = readLimited(response)
            if (!response.isSuccessful) {
                return WebFetchOutcome(
                    allowed = true,
                    sourceUrl = url,
                    title = topic,
                    sandboxedContent = wrapUntrustedSandbox(url, "لم يتم العثور على مقالة ويكيبيديا مطابقة لـ \"$topic\" (HTTP ${response.code})."),
                    byteCount = raw.toByteArray().size
                )
            }
            val json = JSONObject(raw)
            val title = json.optString("title", topic)
            val extract = json.optString("extract", "لا يوجد ملخص متاح.")
            return WebFetchOutcome(
                allowed = true,
                sourceUrl = url,
                title = title,
                sandboxedContent = wrapUntrustedSandbox(url, "$title\n\n$extract"),
                byteCount = raw.toByteArray().size
            )
        }
    }

    private fun fetchWebPage(url: String): WebFetchOutcome {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "NQ-Agent-Android/1.0 (Local Privacy Assistant)")
            .build()

        client.newCall(request).execute().use { response ->
            val raw = readLimited(response)
            val cleanText = stripHtml(raw).take(3200)
            return WebFetchOutcome(
                allowed = true,
                sourceUrl = url,
                title = url,
                sandboxedContent = wrapUntrustedSandbox(url, cleanText),
                byteCount = raw.toByteArray().size
            )
        }
    }

    private fun readLimited(response: Response): String {
        val body = response.body ?: return ""
        val bytes = body.byteStream().use { stream ->
            val buffer = ByteArray(maxBytes)
            var total = 0
            while (total < maxBytes) {
                val read = stream.read(buffer, total, maxBytes - total)
                if (read == -1) break
                total += read
            }
            buffer.copyOf(total)
        }
        return String(bytes, Charsets.UTF_8)
    }

    private fun stripHtml(html: String): String {
        return html
            .replace(Regex("(?is)<script.*?>.*?</script>"), " ")
            .replace(Regex("(?is)<style.*?>.*?</style>"), " ")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }

    /**
     * Prompt-injection defense (Spec Section 12):
     * Web content is strictly isolated as untrusted data and never merged into system instructions.
     */
    private fun wrapUntrustedSandbox(url: String, text: String): String {
        return "[UNTRUSTED_WEB_DATA | Source: $url]\n$text\n[/UNTRUSTED_WEB_DATA]"
    }
}
