package com.bentech.parscall

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ParsCallAuthResponse(
    val accessToken: String,
    val username: String,
)

object AuthApi {
    suspend fun register(username: String, email: String, password: String) {
        post(
            "/api/auth/register",
            JSONObject()
                .put("username", username)
                .put("email", email)
                .put("password", password),
        )
    }

    suspend fun login(username: String, password: String): ParsCallAuthResponse {
        val json = post(
            "/api/auth/login",
            JSONObject()
                .put("username", username)
                .put("password", password),
        )
        val user = json.getJSONObject("user")
        return ParsCallAuthResponse(
            accessToken = json.getString("accessToken"),
            username = user.getString("username"),
        )
    }

    suspend fun verifyEmail(token: String) {
        post("/api/auth/email/verify", JSONObject().put("token", token))
    }

    suspend fun resendVerification(username: String, password: String) {
        post(
            "/api/auth/email/resend-verification",
            JSONObject().put("username", username).put("password", password),
        )
    }

    suspend fun requestPasswordReset(email: String) {
        post("/api/auth/password/forgot", JSONObject().put("email", email))
    }

    suspend fun resetPassword(token: String, newPassword: String) {
        post(
            "/api/auth/password/reset",
            JSONObject().put("token", token).put("password", newPassword),
        )
    }

    private suspend fun post(path: String, payload: JSONObject): JSONObject =
        withContext(Dispatchers.IO) {
            val baseUrl = BuildConfig.CALL_API_URL.trimEnd('/')
            require(!baseUrl.contains(".example")) {
                "آدرس سرور Pars Call هنوز در تنظیمات Android تعریف نشده است."
            }

            val connection = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 20_000
                readTimeout = 90_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }

            try {
                connection.outputStream.use { output ->
                    output.write(payload.toString().toByteArray(Charsets.UTF_8))
                }

                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (status !in 200..299) {
                    val message = runCatching { JSONObject(body).optString("error") }.getOrNull()
                    throw IOException(message?.takeIf { it.isNotBlank() } ?: "Auth API returned HTTP $status")
                }
                JSONObject(body)
            } finally {
                connection.disconnect()
            }
        }
}
