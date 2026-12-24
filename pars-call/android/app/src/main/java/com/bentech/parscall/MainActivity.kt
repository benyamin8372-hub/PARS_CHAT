package com.bentech.parscall

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ParsCallTheme {
                HomeScreen(
                    onJoin = { roomName, displayName, sessionToken ->
                        TokenApi.requestToken(
                            roomName = roomName,
                            displayName = displayName,
                            sessionToken = sessionToken,
                        )
                    },
                    onCallReady = { response, roomName ->
                        startActivity(
                            Intent(this, CallActivity::class.java).apply {
                                putExtra(CallActivity.EXTRA_SERVER_URL, response.serverUrl)
                                putExtra(CallActivity.EXTRA_TOKEN, response.token)
                                putExtra(CallActivity.EXTRA_ROOM_NAME, roomName)
                            },
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun ParsCallTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color(0xFF75A9FF),
            secondary = Color(0xFF72D7CF),
            background = Color(0xFF080D18),
            surface = Color(0xFF111A2B),
        ),
        content = content,
    )
}

@Composable
private fun HomeScreen(
    onJoin: suspend (String, String, String) -> JoinTokenResponse,
    onCallReady: (JoinTokenResponse, String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var roomName by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var pendingRoom by remember { mutableStateOf("") }
    var pendingName by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun sessionToken(): String {
        val prefs = context.getSharedPreferences("pars_chat_session", Context.MODE_PRIVATE)
        return prefs.getString("access_token", null)
            ?: throw IllegalStateException("نشست ورود PARS CHAT هنوز به Pars Call متصل نشده است.")
    }

    fun connect() {
        val room = pendingRoom.trim()
        val name = pendingName.trim()
        if (!room.matches(Regex("^[A-Za-z0-9_-]{3,48}$"))) {
            error = "شناسهٔ اتاق باید ۳ تا ۴۸ نویسه و فقط شامل حروف انگلیسی، عدد، خط تیره یا زیرخط باشد."
            return
        }
        if (name.length !in 2..40) {
            error = "نام نمایشی باید بین ۲ تا ۴۰ نویسه باشد."
            return
        }

        scope.launch {
            busy = true
            error = null
            try {
                val token = sessionToken()
                val response = onJoin(room, name, token)
                onCallReady(response, room)
            } catch (exception: Exception) {
                error = exception.message ?: "اتصال برقرار نشد."
            } finally {
                busy = false
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val granted = result.values.all { it }
        if (granted) connect() else error = "برای تماس، دسترسی میکروفون و دوربین لازم است."
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start,
        ) {
            Text(
                text = "PARS CALL",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Black,
                color = Color(0xFFEAF1FF),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "تماس صوتی و تصویری با کیفیت تطبیقی",
                style = MaterialTheme.typography.titleMedium,
                color = Color(0xFF9BAAC5),
            )
            Spacer(Modifier.height(34.dp))

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("نام نمایشی") },
                singleLine = true,
            )
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = roomName,
                onValueChange = { roomName = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("شناسهٔ اتاق تماس") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
            )
            Spacer(Modifier.height(20.dp))

            Button(
                onClick = {
                    pendingRoom = roomName
                    pendingName = displayName
                    error = null
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.RECORD_AUDIO,
                            Manifest.permission.CAMERA,
                        ),
                    )
                },
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.height(22.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text("ورود به تماس")
                }
            }

            Spacer(Modifier.height(20.dp))
            if (error != null) {
                Text(
                    text = error.orEmpty(),
                    color = Color(0xFFFF9A9A),
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Text(
                    text = "برای اتصال، حساب PARS CHAT باید وارد شده باشد و سرور تماس پیکربندی شده باشد.",
                    color = Color(0xFF8190AA),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
