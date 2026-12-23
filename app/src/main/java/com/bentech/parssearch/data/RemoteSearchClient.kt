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
    val source: String
)

object RemoteSearchClient {
    private const val CONNECT_TIMEOUT_MS = 5_000
    private const val READ_TIMEOUT_MS = 8_000
    private const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024
    private const val MAX_RESULTS = 50

    fun validateTemplate(template: String) {
        require(template.contains("{query}")) {
            "نشانی باید شامل جایگزین {query} باشد."
        }
        val example = template.replace("{query}", "test")
        val uri = Uri.parse(example)
        require((uri.scheme == "http" || uri.scheme == "https") && !uri.host.isNullOrBlank()) {
            "نشانی سرویس باید یک آدرس HTTP یا HTTPS معتبر باشد."
        }
        if (uri.scheme == "http") {
            require(isPrivateOrLocalHost(uri.host.orEmpty())) {
                "برای HTTP فقط نشانی شبکه محلی مجاز است. برای میزبان عمومی از HTTPS استفاده کن."
            }
        }
    }

    fun search(template: String, query: String): List<RemoteSearchResult> {
        require(query.isNotBlank()) { "عبارت جست‌وجو خالی است." }
        validateTemplate(template)
        val encodedQuery = URLEncoder.encode(query.take(180), StandardCharsets.UTF_8.name())
        val target = template.trim().replace("{query}", encodedQuery)
        val targetUri = Uri.parse(target)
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
            val root = runCatching { JSONObject(payload) }
                .getOrElse { throw IllegalStateException("پاسخ موتور جست‌وجو JSON معتبر نیست.") }
            val error = root.optString("error")
            if (error.isNotBlank()) throw IllegalStateException(error)
            val array = root.optJSONArray("results")
                ?: throw IllegalStateException("فهرست نتایج در پاسخ سرویس وجود ندارد.")

            val origin = "${targetUri.scheme}://${targetUri.encodedAuthority}"
            buildList {
                for (index in 0 until minOf(array.length(), MAX_RESULTS)) {
                    val item = array.optJSONObject(index) ?: continue
                    val title = item.optString("title").trim()
                    val rawUrl = item.optString("url").trim()
                    if (title.isBlank() || rawUrl.isBlank()) continue
                    val resolvedUrl = if (rawUrl.startsWith("/")) origin + rawUrl else rawUrl
                    val resultUri = Uri.parse(resolvedUrl)
                    if (resultUri.scheme != "http" && resultUri.scheme != "https") continue
                    if (resultUri.host.isNullOrBlank()) continue
                    add(
                        RemoteSearchResult(
                            title = title.take(180),
                            category = item.optString("category", "شبکه"),
                            snippet = item.optString("snippet").take(700),
                            url = resolvedUrl,
                            source = item.optString("source").take(180)
                        )
                    )
                }
            }
        } finally {
            connection.disconnect()
        }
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

        if (value == "::1" || value.startsWith("fc") ||
            value.startsWith("fd") || value.startsWith("fe80:")) return true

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
