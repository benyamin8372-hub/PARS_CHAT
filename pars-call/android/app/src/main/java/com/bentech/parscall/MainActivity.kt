package com.bentech.parscall

import android.Manifest
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ParsCallTheme {
                var authToken by remember {
                    mutableStateOf(AuthTokenStore.read(this@MainActivity))
                }

                if (authToken.isNullOrBlank()) {
                    AuthScreen(
                        onAuthenticated = { token -> authToken = token },
                    )
                } else {
                    HomeScreen(
                        authToken = authToken.orEmpty(),
                        onJoin = { roomName, displayName, bearerToken ->
                            TokenApi.requestToken(
                                roomName = roomName,
                                displayName = displayName,
                                authToken = bearerToken,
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
                        onLogout = {
                            AuthTokenStore.clear(this@MainActivity)
                            authToken = null
                        },
                    )
                }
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
private fun AuthScreen(onAuthenticated: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isRegister by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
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
                text = if (isRegister) "ساخت حساب مستقل Pars Call" else "ورود به حساب Pars Call",
                style = MaterialTheme.typography.titleMedium,
                color = Color(0xFF9BAAC5),
            )
            Spacer(Modifier.height(26.dp))

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("آیدی یکتا") },
                supportingText = {
                    Text("۴ تا ۲۰ نویسه؛ فقط حروف انگلیسی، عدد و زیرخط")
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
            )
            if (isRegister) {
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("ایمیل") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        keyboardType = KeyboardType.Email,
                    ),
                )
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("رمز عبور") },
                supportingText = if (isRegister) {
                    { Text("حداقل ۱۰ نویسه") }
                } else {
                    null
                },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
            Spacer(Modifier.height(18.dp))

            Button(
                onClick = {
                    error = null
                    scope.launch {
                        busy = true
                        try {
                            val result = if (isRegister) {
                                AuthApi.register(
                                    username = username.trim(),
                                    email = email.trim(),
                                    password = password,
                                )
                            } else {
                                AuthApi.login(
                                    username = username.trim(),
                                    password = password,
                                )
                            }
                            AuthTokenStore.save(context, result.accessToken)
                            onAuthenticated(result.accessToken)
                        } catch (exception: Exception) {
                            error = exception.message ?: "ارتباط با سرور برقرار نشد."
                        } finally {
                            busy = false
                        }
                    }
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
                    Text(if (isRegister) "ساخت حساب" else "ورود")
                }
            }

            TextButton(
                onClick = {
                    isRegister = !isRegister
                    error = null
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    if (isRegister) "از قبل حساب داری؟ ورود"
                    else "حساب نداری؟ ثبت‌نام رایگان",
                )
            }

            if (error != null) {
                Text(
                    text = error.orEmpty(),
                    color = Color(0xFFFF9A9A),
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else if (isRegister) {
                Text(
                    text = "آیدی پس از ثبت‌نام برای همیشه به همان حساب اختصاص داده می‌شود و تکراری نخواهد بود.",
                    color = Color(0xFF8190AA),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun HomeScreen(
    authToken: String,
    onJoin: suspend (String, String, String) -> JoinTokenResponse,
    onCallReady: (JoinTokenResponse, String) -> Unit,
    onLogout: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var roomName by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var pendingRoom by remember { mutableStateOf("") }
    var pendingName by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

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
                val response = onJoin(room, name, authToken)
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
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
            TextButton(onClick = onLogout) {
                Text("خروج از حساب")
            }
            Spacer(Modifier.height(20.dp))

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("نام نمایشی در تماس") },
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
                    text = "حساب مستقل Pars Call فعال است. برای برقراری تماس، سرور تماس و سازوکار دعوت کاربران نیز باید راه‌اندازی شوند.",
                    color = Color(0xFF8190AA),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
