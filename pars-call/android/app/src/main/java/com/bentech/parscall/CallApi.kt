package com.bentech.parscall

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class CallInvitation(
    val id: String,
    val roomName: String,
    val username: String,
    val status: String,
)

data class CallHistoryItem(
    val username: String,
    val status: String,
    val createdAt: String,
)

object CallApi {
    suspend fun invite(authToken: String, recipientUsername: String): CallInvitation {
        val json = request(
            "POST",
            "/api/calls/invitations",
            authToken,
            JSONObject().put("recipientUsername", recipientUsername),
        )
        return CallInvitation(
            id = json.getString("id"),
            roomName = json.getString("roomName"),
            username = json.optString("recipientUsername"),
            status = json.optString("status", "pending"),
        )
    }

    suspend fun incoming(authToken: String): List<CallInvitation> {
        val json = request("GET", "/api/calls/invitations/incoming", authToken)
        return parseInvitations(json.optJSONArray("invitations"), isIncoming = true)
    }

    suspend fun outgoing(authToken: String): List<CallInvitation> {
        val json = request("GET", "/api/calls/invitations/outgoing", authToken)
        return parseInvitations(json.optJSONArray("invitations"), isIncoming = false)
    }

    suspend fun history(authToken: String): List<CallHistoryItem> {
        val json = request("GET", "/api/calls/history", authToken)
        val array = json.optJSONArray("calls") ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                add(
                    CallHistoryItem(
                        username = item.optString("username"),
                        status = item.optString("status"),
                        createdAt = item.optString("created_at"),
                    ),
                )
            }
        }
    }

    suspend fun blockedUsers(authToken: String): List<String> {
        val json = request("GET", "/api/users/blocks", authToken)
        val array = json.optJSONArray("blockedUsers") ?: return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                add(array.getJSONObject(index).optString("username").lowercase())
            }
        }
    }

    suspend fun block(authToken: String, username: String) {
        request("POST", "/api/users/blocks", authToken, JSONObject().put("username", username))
    }

    suspend fun unblock(authToken: String, username: String) {
        request("DELETE", "/api/users/blocks/$username", authToken)
    }

    suspend fun report(
        authToken: String,
        username: String,
        invitationId: String?,
        details: String,
    ) {
        val payload = JSONObject()
            .put("username", username)
            .put("reason", "other")
            .put("details", details)
        if (!invitationId.isNullOrBlank()) payload.put("invitationId", invitationId)
        request("POST", "/api/users/report", authToken, payload)
    }

    suspend fun accept(authToken: String, invitationId: String): String {
        val json = request(
            "POST",
            "/api/calls/invitations/$invitationId/accept",
            authToken,
            JSONObject(),
        )
        return json.getString("roomName")
    }

    suspend fun decline(authToken: String, invitationId: String) {
        request("POST", "/api/calls/invitations/$invitationId/decline", authToken, JSONObject())
    }

    suspend fun cancel(authToken: String, invitationId: String) {
        request("POST", "/api/calls/invitations/$invitationId/cancel", authToken, JSONObject())
    }

    suspend fun end(authToken: String, invitationId: String) {
        request("POST", "/api/calls/invitations/$invitationId/end", authToken, JSONObject())
    }

    suspend fun heartbeat(authToken: String, invitationId: String) {
        request(
            "POST",
            "/api/calls/invitations/$invitationId/heartbeat",
            authToken,
            JSONObject(),
            timeoutMs = 10_000,
        )
    }

    private fun parseInvitations(array: JSONArray?, isIncoming: Boolean): List<CallInvitation> {
        if (array == null) return emptyList()
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                add(
                    CallInvitation(
                        id = item.getString("id"),
                        roomName = item.getString("roomName"),
                        username = if (isIncoming) {
                            item.optString("callerUsername")
                        } else {
                            item.optString("recipientUsername")
                        },
                        status = item.optString("status", "pending"),
                    ),
                )
            }
        }
    }

    private suspend fun request(
        method: String,
        path: String,
        authToken: String,
        payload: JSONObject? = null,
        timeoutMs: Int = 90_000,
    ): JSONObject = withContext(Dispatchers.IO) {
        val baseUrl = BuildConfig.CALL_API_URL.trimEnd('/')
        require(!baseUrl.contains(".example")) {
            "آدرس سرور Pars Call هنوز در تنظیمات Android تعریف نشده است."
        }
        require(authToken.isNotBlank()) { "نشست Pars Call معتبر نیست؛ دوباره وارد حساب شوید." }

        val connection = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("Authorization", "Bearer $authToken")
            if (payload != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
        }

        try {
            if (payload != null) {
                connection.outputStream.use { output ->
                    output.write(payload.toString().toByteArray(Charsets.UTF_8))
                }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val message = runCatching { JSONObject(body).optString("error") }.getOrNull()
                throw IOException(message?.takeIf { it.isNotBlank() } ?: "Call API returned HTTP $status")
            }
            if (body.isBlank()) JSONObject() else JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }
}
