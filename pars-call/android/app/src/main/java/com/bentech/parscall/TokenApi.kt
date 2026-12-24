package com.bentech.parscall

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class JoinTokenResponse(
    val serverUrl: String,
    val token: String,
)

object TokenApi {
    suspend fun requestToken(
        roomName: String,
        displayName: String,
        sessionToken: String,
    ): JoinTokenResponse = withContext(Dispatchers.IO) {
        val baseUrl = BuildConfig.CALL_API_URL.trimEnd('/')
        require(!baseUrl.contains(".example")) {
            "آدرس سرور Pars Call هنوز در تنظیمات Android تعریف نشده است."
        }
        require(sessionToken.isNotBlank()) {
            "نشست PARS CHAT معتبر نیست؛ دوباره وارد حساب شوید."
        }

        val connection = (URL("$baseUrl/api/calls/token").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 12_000
            readTimeout = 12_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $sessionToken")
        }

        try {
            val payload = JSONObject()
                .put("roomName", roomName)
                .put("displayName", displayName)
            connection.outputStream.use { output ->
                output.write(payload.toString().toByteArray(Charsets.UTF_8))
            }

            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val message = runCatching { JSONObject(body).optString("error") }.getOrNull()
                throw IOException(message?.takeIf { it.isNotBlank() } ?: "Token API returned HTTP $status")
            }

            val json = JSONObject(body)
            val serverUrl = json.getString("serverUrl")
            val token = json.getString("token")
            require(serverUrl.startsWith("wss://")) { "سرور تماس باید از اتصال امن WSS استفاده کند." }
            require(token.isNotBlank()) { "سرور توکن خالی برگرداند." }
            JoinTokenResponse(serverUrl = serverUrl, token = token)
        } finally {
            connection.disconnect()
        }
    }
}
