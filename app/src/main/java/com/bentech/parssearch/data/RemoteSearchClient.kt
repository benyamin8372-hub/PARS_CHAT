package com.bentech.parssearch.data

import android.net.Uri
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class RemoteSearchResult(
    val title: String,
    val category: String,
    val snippet: String,
    val url: String,
    val source: String,
    val external: Boolean = false
)

data class RemoteDocument(
    val title: String,
    val category: String,
    val body: String,
    val url: String,
    val source: String
)

object RemoteSearchClient {
    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 8_000
    private const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024
    private const val MAX_RESULTS = 50

    fun validateTemplate(template: String) {
        require(template.contains("{query}") &&
            template.indexOf("{query}") == template.lastIndexOf("{query}")) {
            "نشانی باید دقیقاً یک جایگزین {query} داشته باشد."
        }
        val example = Uri.parse(template.replace("{query}", "test"))
        require(example.getQueryParameter("q") == "test") {
            "عبارت جست‌وجو باید در پارامتر q قرار بگیرد."
        }
        validateUrl(example.toString())
    }

    fun search(template: String, query: String): List<RemoteSearchResult> {
        require(query.isNotBlank()) { "عبارت جست‌وجو خالی است." }
        validateTemplate(template)
        val encodedQuery = URLEncoder.encode(query.take(180), StandardCharsets.UTF_8.name())
        val target = template.trim().replace("{query}", encodedQuery)
        val baseUri = Uri.parse(target)
        val root = requestJson(target)
        val error = root.optString("error")
        if (error.isNotBlank()) throw IllegalStateException(error)
        val array = root.optJSONArray("results")
            ?: throw IllegalStateException("فهرست نتایج در پاسخ سرویس وجود ندارد.")

        val origin = "${baseUri.scheme}://${baseUri.encodedAuthority}"
        return buildList {
            for (index in 0 until minOf(array.length(), MAX_RESULTS)) {
                val item = array.optJSONObject(index) ?: continue
                val title = item.optString("title").trim()
                val rawUrl = item.optString("url").trim()
                if (title.isBlank() || rawUrl.isBlank()) continue
                val resolvedUrl = if (rawUrl.startsWith("/")) origin + rawUrl else rawUrl
                val resultUri = Uri.parse(resolvedUrl)
                if (!isSafeResultUrl(baseUri, resultUri)) continue
                add(
                    RemoteSearchResult(
                        title = title.take(180),
                        category = item.optString("category", "شبکه"),
                        snippet = item.optString("snippet").take(700),
                        url = resolvedUrl,
                        source = item.optString("source").take(180),
                        external = item.optBoolean("external", false)
                    )
                )
            }
        }
    }

    fun fetchDocument(url: String): RemoteDocument {
        val uri = Uri.parse(url)
        validateUrl(url)
        val root = requestJson(url)
        val title = root.optString("title").trim()
        val body = root.optString("body").trim()
        require(title.isNotBlank() && body.isNotBlank()) {
            "متن کامل مطلب در پاسخ سرویس وجود ندارد."
        }
        return RemoteDocument(
            title = title.take(180),
            category = root.optString("category", "شبکه").take(80),
            body = body.take(1_500_000),
            url = url,
            source = root.optString("source").take(180)
        )
    }

    private fun requestJson(target: String): JSONObject {
        validateUrl(target)
        val connection = URL(target).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "PARS-Search/0.4")

            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("سرویس جست‌وجوی محلی پاسخ $status برگرداند.")
            }
            val payload = connection.inputStream.use { readLimited(it, MAX_RESPONSE_BYTES) }
            return runCatching { JSONObject(payload) }
                .getOrElse { throw IllegalStateException("پاسخ موتور جست‌وجو JSON معتبر نیست.") }
        } finally {
            connection.disconnect()
        }
    }

    private fun validateUrl(value: String) {
        val uri = Uri.parse(value)
        require((uri.scheme == "http" || uri.scheme == "https") && !uri.host.isNullOrBlank()) {
            "نشانی سرویس باید یک آدرس HTTP یا HTTPS معتبر باشد."
        }
        require(uri.userInfo.isNullOrBlank()) {
            "قرار دادن نام کاربری یا گذرواژه داخل نشانی مجاز نیست."
        }
        if (uri.scheme == "http") {
            require(isPrivateOrLocalHost(uri.host.orEmpty())) {
                "برای HTTP فقط نشانی شبکه محلی مجاز است. برای میزبان عمومی از HTTPS استفاده کن."
            }
        }
    }

    private fun isSafeResultUrl(base: Uri, target: Uri): Boolean {
        val sameOrigin = base.scheme == target.scheme &&
            base.host.equals(target.host, ignoreCase = true) &&
            (base.port.takeIf { it >= 0 } ?: if (base.scheme == "https") 443 else 80) ==
            (target.port.takeIf { it >= 0 } ?: if (target.scheme == "https") 443 else 80)
        if (sameOrigin) return true
        if (target.scheme != "https" || target.host.isNullOrBlank() || !target.userInfo.isNullOrBlank()) return false
        val host = target.host.orEmpty().trim('[', ']').lowercase()
        if (
            host == "localhost" || host.endsWith(".local") ||
            host.endsWith(".lan") || host.endsWith(".home") ||
            host == "metadata.google.internal"
        ) return false
        if (host.contains(":")) {
            if (host == "::1" || host.startsWith("fc") || host.startsWith("fd") || host.startsWith("fe80:")) return false
        }
        val octets = host.split(".")
        if (octets.size == 4) {
            val numbers = octets.map { it.toIntOrNull() ?: return false }
            if (numbers.any { it !in 0..255 }) return false
            if (
                numbers[0] == 0 || numbers[0] == 10 || numbers[0] == 127 || numbers[0] >= 224 ||
                (numbers[0] == 100 && numbers[1] in 64..127) ||
                (numbers[0] == 169 && numbers[1] == 254) ||
                (numbers[0] == 172 && numbers[1] in 16..31) ||
                (numbers[0] == 192 && numbers[1] == 168) ||
                numbers[0] >= 224
            ) return false
        }
        return true
    }

    private fun readLimited(input: java.io.InputStream, maxBytes: Int): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= maxBytes) { "پاسخ موتور جست‌وجو بیش از حد بزرگ است." }
            output.write(buffer, 0, count)
        }
        return String(output.toByteArray(), StandardCharsets.UTF_8)
    }

    private fun isPrivateOrLocalHost(host: String): Boolean {
        val value = host.trim('[', ']').lowercase()
        if (
            value == "localhost" || value == "10.0.2.2" ||
            value.endsWith(".local") || value.endsWith(".lan") || value.endsWith(".home")
        ) return true

        if (
            value == "::1" || value.startsWith("fc") ||
            value.startsWith("fd") || value.startsWith("fe80:")
        ) return true

        val octets = value.split(".")
        if (octets.size != 4) return false
        val numbers = octets.map { it.toIntOrNull() ?: return false }
        if (numbers.any { it !in 0..255 }) return false
        return numbers[0] == 10 ||
            numbers[0] == 127 ||
            (numbers[0] == 192 && numbers[1] == 168) ||
            (numbers[0] == 172 && numbers[1] in 16..31) ||
            (numbers[0] == 169 && numbers[1] == 254)
    }
}
