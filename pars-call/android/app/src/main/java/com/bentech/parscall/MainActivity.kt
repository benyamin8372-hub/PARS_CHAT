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
import kotlinx.coroutines.delay
import com.bentech.parscall.ui.components.AvatarWithGlow
import com.bentech.parscall.ui.components.GlassCard
import com.bentech.parscall.ui.components.GlowButton
import com.bentech.parscall.ui.screens.SplashScreen
import com.bentech.parscall.ui.theme.ParsCallColors
import com.bentech.parscall.ui.theme.ParsCallTheme
import com.bentech.parscall.ui.theme.ParsCallTypography
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ParsCallTheme {
                var splashFinished by remember { mutableStateOf(false) }
                var authToken by remember {
                    mutableStateOf(AuthTokenStore.read(this@MainActivity))
                }

                if (!splashFinished) {
                    SplashScreen(onFinished = { splashFinished = true })
                } else if (authToken.isNullOrBlank()) {
                    AuthScreen(onAuthenticated = { token -> authToken = token })
                } else {
                    HomeScreen(
                        authToken = authToken.orEmpty(),
                        onCallReady = { response, roomName, invitationId ->
                            startActivity(
                                Intent(this, CallActivity::class.java).apply {
                                    putExtra(CallActivity.EXTRA_SERVER_URL, response.serverUrl)
                                    putExtra(CallActivity.EXTRA_TOKEN, response.token)
                                    putExtra(CallActivity.EXTRA_ROOM_NAME, roomName)
                                    putExtra(CallActivity.EXTRA_INVITATION_ID, invitationId)
                                    putExtra(CallActivity.EXTRA_AUTH_TOKEN, authToken)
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
private fun AuthScreen(onAuthenticated: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf("login") }
    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    val isRegister = mode == "register"
    val needsUsername = mode == "login" || mode == "register" || mode == "verify"
    val needsEmail = isRegister || mode == "forgot"
    val needsPassword = mode == "login" || isRegister || mode == "reset" || mode == "verify"

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = ParsCallColors.bgBase,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AvatarWithGlow(initials = "PC", size = 88.dp, tint = ParsCallColors.purple2)
            Spacer(Modifier.height(16.dp))
            Text(
                text = "PARS CALL",
                style = ParsCallTypography.headlineLarge,
                fontWeight = FontWeight.Black,
                color = ParsCallColors.textPrimary,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = when (mode) {
                    "register" -> "ساخت حساب مستقل Pars Call"
                    "verify" -> "تأیید ایمیل"
                    "forgot" -> "بازیابی رمز عبور"
                    "reset" -> "انتخاب رمز عبور جدید"
                    else -> "ورود به حساب Pars Call"
                },
                style = MaterialTheme.typography.titleMedium,
                color = ParsCallColors.textSecondary,
            )
            Spacer(Modifier.height(26.dp))

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (needsUsername) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("آیدی یکتا") },
                    supportingText = {
                        if (isRegister || mode == "login") {
                            Text("۴ تا ۲۰ نویسه؛ حروف انگلیسی، عدد و زیرخط")
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                )
                Spacer(Modifier.height(12.dp))
            }

            if (needsEmail) {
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
                Spacer(Modifier.height(12.dp))
            }

            if (mode == "verify" || mode == "reset") {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("کد ارسال‌شده به ایمیل") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                )
                Spacer(Modifier.height(12.dp))
            }

            if (needsPassword) {
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text(
                            when (mode) {
                                "reset" -> "رمز عبور جدید"
                                "verify" -> "رمز عبور حساب (برای ارسال مجدد کد)"
                                else -> "رمز عبور"
                            },
                        )
                    },
                    supportingText = {
                        if (mode == "register" || mode == "reset") Text("حداقل ۱۰ نویسه")
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                Spacer(Modifier.height(18.dp))
            }

            Button(
                onClick = {
                    error = null
                    notice = null
                    scope.launch {
                        busy = true
                        try {
                            when (mode) {
                                "register" -> {
                                    try {
                                        AuthApi.register(username.trim(), email.trim(), password)
                                        notice = "حساب ساخته شد. کد تأیید را از ایمیل بردار و وارد کن."
                                    } catch (exception: Exception) {
                                        val message = exception.message.orEmpty()
                                        if (message.contains("verification email", ignoreCase = true) ||
                                            message.contains("email service", ignoreCase = true) ||
                                            message.contains("email delivery", ignoreCase = true)
                                        ) {
                                            mode = "verify"
                                            notice = "حساب احتمالاً ساخته شده، اما ارسال ایمیل مشکل دارد. پس از تنظیم سرویس ایمیل، کد را دوباره درخواست کن."
                                            error = null
                                        } else {
                                            throw exception
                                        }
                                    }
                                    mode = "verify"
                                }
                                "verify" -> {
                                    if (code.isNotBlank()) {
                                        AuthApi.verifyEmail(code.trim())
                                        mode = "login"
                                        password = ""
                                        code = ""
                                        notice = "ایمیل تأیید شد. حالا با آیدی و رمز عبور وارد شو."
                                    } else {
                                        AuthApi.resendVerification(username.trim(), password)
                                        notice = "کد تأیید تازه ارسال شد. ایمیل را بررسی کن."
                                    }
                                }
                                "forgot" -> {
                                    AuthApi.requestPasswordReset(email.trim())
                                    mode = "reset"
                                    notice = "در صورت وجود حساب تأییدشده، کد بازیابی به ایمیل ارسال می‌شود."
                                }
                                "reset" -> {
                                    AuthApi.resetPassword(code.trim(), password)
                                    mode = "login"
                                    password = ""
                                    code = ""
                                    notice = "رمز عبور تغییر کرد. با رمز جدید وارد شو."
                                }
                                else -> {
                                    val result = AuthApi.login(username.trim(), password)
                                    AuthTokenStore.save(context, result.accessToken)
                                    onAuthenticated(result.accessToken)
                                }
                            }
                        } catch (exception: Exception) {
                            val message = exception.message ?: "ارتباط با سرور برقرار نشد."
                            if (mode == "login" && message.contains("Verify your email", ignoreCase = true)) {
                                mode = "verify"
                                code = ""
                                notice = "ایمیل این حساب هنوز تأیید نشده است. برای دریافت کد تازه، دکمهٔ ارسال دوبارهٔ کد را بزن."
                                error = null
                            } else {
                                error = message
                            }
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
                    Text(
                        when (mode) {
                            "register" -> "ساخت حساب"
                            "verify" -> if (code.isBlank()) "ارسال دوبارهٔ کد" else "تأیید ایمیل"
                            "forgot" -> "ارسال کد بازیابی"
                            "reset" -> "تغییر رمز عبور"
                            else -> "ورود"
                        },
                    )
                }
            }

            if (mode == "verify" && code.isNotBlank()) {
                TextButton(
                    onClick = {
                        code = ""
                        error = null
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("ارسال دوبارهٔ کد") }
            }

            TextButton(
                onClick = {
                    mode = when (mode) {
                        "login" -> "register"
                        "register", "verify" -> "login"
                        else -> "login"
                    }
                    code = ""
                    password = ""
                    error = null
                    notice = null
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    when (mode) {
                        "login" -> "حساب نداری؟ ثبت‌نام رایگان"
                        "register", "verify" -> "بازگشت به ورود"
                        else -> "بازگشت به ورود"
                    },
                )
            }

            if (mode == "login") {
                TextButton(
                    onClick = {
                        mode = "forgot"
                        error = null
                        notice = null
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("رمز عبور را فراموش کرده‌ام") }
            }

            if (error != null) {
                Text(
                    text = error.orEmpty(),
                    color = ParsCallColors.danger,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (notice != null) {
                Text(
                    text = notice.orEmpty(),
                    color = ParsCallColors.success,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (mode == "register") {
                Text(
                    text = "آیدی یکتا است و پس از ساخت حساب به همان کاربر اختصاص داده می‌شود. برای ورود، ایمیل باید تأیید شده باشد.",
                    color = ParsCallColors.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
                }
            }
        }
    }
}

@Composable
private fun HomeScreen(
    authToken: String,
    onCallReady: (JoinTokenResponse, String, String) -> Unit,
    onLogout: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var recipientUsername by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("کاربر") }
    var incomingInvitations by remember { mutableStateOf<List<CallInvitation>>(emptyList()) }
    var outgoingInvitation by remember { mutableStateOf<CallInvitation?>(null) }
    var recentCalls by remember { mutableStateOf<List<CallHistoryItem>>(emptyList()) }
    var blockedUsers by remember { mutableStateOf<List<String>>(emptyList()) }
    var reportDetails by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var pendingAction by remember { mutableStateOf("none") }
    var selectedIncoming by remember { mutableStateOf<CallInvitation?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val granted = result.values.all { it }
        if (!granted) {
            val rejectedAction = pendingAction
            val rejectedIncoming = selectedIncoming.takeIf { rejectedAction == "incoming" }
            val rejectedAcceptedOutgoing = outgoingInvitation.takeIf { rejectedAction == "outgoingAccepted" }
            error = "برای تماس، دسترسی میکروفون و دوربین لازم است."
            pendingAction = "none"
            selectedIncoming = null
            outgoingInvitation = null
            if (rejectedIncoming != null || rejectedAcceptedOutgoing != null) {
                scope.launch {
                    if (rejectedIncoming != null) {
                        runCatching { CallApi.decline(authToken, rejectedIncoming.id) }
                        incomingInvitations = incomingInvitations.filterNot { it.id == rejectedIncoming.id }
                    }
                    if (rejectedAcceptedOutgoing != null) {
                        runCatching { CallApi.end(authToken, rejectedAcceptedOutgoing.id) }
                    }
                }
            }
            return@rememberLauncherForActivityResult
        }

        scope.launch {
            busy = true
            error = null
            val actionBeingHandled = pendingAction
            var acceptedInvitationId: String? = null
            try {
                when (actionBeingHandled) {
                    "incoming" -> {
                        val invite = selectedIncoming ?: return@launch
                        val roomName = CallApi.accept(authToken, invite.id)
                        acceptedInvitationId = invite.id
                        val tokenResponse = TokenApi.requestToken(
                            roomName = roomName,
                            displayName = displayName.trim().ifBlank { "کاربر" },
                            authToken = authToken,
                        )
                        incomingInvitations = incomingInvitations.filterNot { it.id == invite.id }
                        onCallReady(tokenResponse, roomName, invite.id)
                    }
                    "outgoingAccepted" -> {
                        val invite = outgoingInvitation ?: return@launch
                        acceptedInvitationId = invite.id
                        val tokenResponse = TokenApi.requestToken(
                            roomName = invite.roomName,
                            displayName = displayName.trim().ifBlank { "کاربر" },
                            authToken = authToken,
                        )
                        outgoingInvitation = null
                        notice = null
                        onCallReady(tokenResponse, invite.roomName, invite.id)
                    }
                }
            } catch (exception: Exception) {
                acceptedInvitationId?.let { id ->
                    runCatching { CallApi.end(authToken, id) }
                }
                when (actionBeingHandled) {
                    "incoming" -> selectedIncoming?.let { invite ->
                        incomingInvitations = incomingInvitations.filterNot { it.id == invite.id }
                    }
                    "outgoingAccepted" -> outgoingInvitation = null
                }
                error = exception.message ?: "عملیات تماس انجام نشد."
            } finally {
                pendingAction = "none"
                selectedIncoming = null
                busy = false
            }
        }
    }

    LaunchedEffect(authToken) {
        while (true) {
            try {
                incomingInvitations = CallApi.incoming(authToken)
            } catch (_: Exception) {
                // A transient poll failure should not close the signed-in screen.
            }
            delay(4_000)
        }
    }

    LaunchedEffect(authToken) {
        while (true) {
            runCatching { blockedUsers = CallApi.blockedUsers(authToken) }
            delay(30_000)
        }
    }

    LaunchedEffect(authToken) {
        while (true) {
            runCatching { recentCalls = CallApi.history(authToken) }
            delay(20_000)
        }
    }
    LaunchedEffect(authToken, outgoingInvitation?.id) {
        val invitation = outgoingInvitation ?: return@LaunchedEffect
        var permissionRequested = false
        while (true) {
            try {
                val latest = CallApi.outgoing(authToken).firstOrNull { it.id == invitation.id }
                when (latest?.status) {
                    "accepted" -> {
                        if (!permissionRequested) {
                            permissionRequested = true
                            pendingAction = "outgoingAccepted"
                            permissionLauncher.launch(
                                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA),
                            )
                        }
                        return@LaunchedEffect
                    }
                    "declined" -> {
                        notice = "${invitation.username} تماس را نپذیرفت."
                        outgoingInvitation = null
                        return@LaunchedEffect
                    }
                    "expired" -> {
                        notice = "مهلت پاسخ به تماس تمام شد."
                        outgoingInvitation = null
                        return@LaunchedEffect
                    }
                    "cancelled", "ended" -> {
                        notice = "درخواست تماس بسته شد."
                        outgoingInvitation = null
                        return@LaunchedEffect
                    }
                }
            } catch (_: Exception) {
                // Retry on the next poll while the invitation remains valid.
            }
            delay(3_000)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = ParsCallColors.bgBase,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AvatarWithGlow(initials = "PC", size = 82.dp, tint = ParsCallColors.purple2)
                Spacer(Modifier.height(10.dp))
                Text("Pars Call", color = ParsCallColors.textPrimary, style = ParsCallTypography.headlineLarge)
                Text(
                    "تماس صوتی و تصویری مستقیم",
                    color = ParsCallColors.textSecondary,
                    style = ParsCallTypography.bodyMedium,
                )
                TextButton(onClick = onLogout) { Text("خروج از حساب") }
            }

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("تماس جدید", color = ParsCallColors.textPrimary, style = ParsCallTypography.headlineMed)
                    Text(
                        "برای شروع تماس، آیدی یکتای مخاطب را وارد کن.",
                        color = ParsCallColors.textSecondary,
                        style = ParsCallTypography.bodyMedium,
                    )
                    OutlinedTextField(
                        value = recipientUsername,
                        onValueChange = { recipientUsername = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("آیدی مخاطب") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                    )
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("نام نمایشی تماس") },
                        singleLine = true,
                    )
                    GlowButton(
                        label = if (busy) "در حال ارسال…" else "ارسال درخواست تماس",
                        icon = "☎",
                        onClick = {
                            error = null
                            notice = null
                            if (!recipientUsername.trim().matches(Regex("^[A-Za-z0-9_]{4,20}$"))) {
                                error = "آیدی مخاطب باید ۴ تا ۲۰ نویسه و شامل حروف انگلیسی، عدد یا زیرخط باشد."
                            } else {
                                scope.launch {
                                    busy = true
                                    try {
                                        outgoingInvitation = CallApi.invite(authToken, recipientUsername.trim())
                                        notice = "درخواست تماس ارسال شد. منتظر پاسخ کاربر هستیم."
                                    } catch (exception: Exception) {
                                        error = exception.message ?: "ارسال درخواست تماس انجام نشد."
                                    } finally {
                                        busy = false
                                    }
                                }
                            }
                        },
                        enabled = !busy && outgoingInvitation == null,
                        modifier = Modifier.fillMaxWidth(),
                        tint = ParsCallColors.success,
                    )

                    val normalizedRecipient = recipientUsername.trim().lowercase()
                    if (normalizedRecipient.matches(Regex("^[a-z0-9_]{4,20}$"))) {
                        val isBlocked = normalizedRecipient in blockedUsers
                        TextButton(
                            onClick = {
                                scope.launch {
                                    try {
                                        if (isBlocked) {
                                            CallApi.unblock(authToken, normalizedRecipient)
                                            blockedUsers = blockedUsers - normalizedRecipient
                                            notice = "مسدودی کاربر برداشته شد."
                                        } else {
                                            CallApi.block(authToken, normalizedRecipient)
                                            blockedUsers = blockedUsers + normalizedRecipient
                                            incomingInvitations = incomingInvitations.filterNot {
                                                it.username.equals(normalizedRecipient, true)
                                            }
                                            notice = "کاربر مسدود شد و تماس‌های معلق او بسته شدند."
                                        }
                                    } catch (exception: Exception) {
                                        error = exception.message ?: "تغییر وضعیت مسدودی انجام نشد."
                                    }
                                }
                            },
                            enabled = !busy,
                        ) { Text(if (isBlocked) "رفع مسدودی این آیدی" else "مسدود کردن این آیدی") }

                        OutlinedTextField(
                            value = reportDetails,
                            onValueChange = { reportDetails = it.take(500) },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("توضیح گزارش (حداقل ۵ نویسه)") },
                            singleLine = false,
                            minLines = 2,
                        )
                        TextButton(
                            onClick = {
                                scope.launch {
                                    try {
                                        CallApi.report(authToken, normalizedRecipient, null, reportDetails.trim())
                                        reportDetails = ""
                                        notice = "گزارش ثبت شد."
                                    } catch (exception: Exception) {
                                        error = exception.message ?: "گزارش ثبت نشد."
                                    }
                                }
                            },
                            enabled = !busy && reportDetails.trim().length >= 5,
                        ) { Text("گزارش این کاربر") }
                    }
                }
            }

            if (outgoingInvitation != null) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "در انتظار پاسخ ${outgoingInvitation?.username}…",
                            color = ParsCallColors.success,
                            style = ParsCallTypography.titleLarge,
                        )
                        TextButton(
                            onClick = {
                                val active = outgoingInvitation ?: return@TextButton
                                scope.launch {
                                    val latest = runCatching {
                                        CallApi.outgoing(authToken).firstOrNull { it.id == active.id }
                                    }.getOrNull()
                                    val result = if (latest?.status == "accepted") {
                                        runCatching { CallApi.end(authToken, active.id) }
                                    } else {
                                        runCatching { CallApi.cancel(authToken, active.id) }
                                    }
                                    outgoingInvitation = null
                                    notice = if (result.isSuccess) {
                                        "درخواست تماس لغو شد."
                                    } else {
                                        "بستن تماس ناموفق بود؛ دوباره تلاش کن."
                                    }
                                }
                            },
                            enabled = !busy,
                        ) { Text("لغو درخواست") }
                    }
                }
            }

            Text("تماس‌های ورودی", color = ParsCallColors.textPrimary, style = ParsCallTypography.headlineMed)
            if (incomingInvitations.isEmpty()) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "در حال بررسی تماس‌های ورودی…",
                        color = ParsCallColors.textSecondary,
                        style = ParsCallTypography.bodyMedium,
                    )
                }
            } else {
                incomingInvitations.forEach { invite ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "${invite.username} با شما تماس می‌گیرد",
                                color = ParsCallColors.textPrimary,
                                style = ParsCallTypography.titleLarge,
                            )
                            GlowButton(
                                label = "پاسخ به تماس",
                                icon = "✓",
                                onClick = {
                                    selectedIncoming = invite
                                    pendingAction = "incoming"
                                    permissionLauncher.launch(
                                        arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA),
                                    )
                                },
                                enabled = !busy,
                                modifier = Modifier.fillMaxWidth(),
                                tint = ParsCallColors.success,
                            )
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        runCatching { CallApi.decline(authToken, invite.id) }
                                        incomingInvitations = incomingInvitations.filterNot { it.id == invite.id }
                                    }
                                },
                                enabled = !busy,
                            ) { Text("رد تماس") }
                        }
                    }
                }
            }

            Text("تماس‌های اخیر", color = ParsCallColors.textPrimary, style = ParsCallTypography.headlineMed)
            if (recentCalls.isEmpty()) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "هنوز سابقهٔ تماسی ثبت نشده است.",
                        color = ParsCallColors.textSecondary,
                        style = ParsCallTypography.bodyMedium,
                    )
                }
            } else {
                recentCalls.take(8).forEach { call ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "${call.username}  •  ${call.status.toPersianCallStatus()}",
                            color = ParsCallColors.textSecondary,
                            style = ParsCallTypography.bodyMedium,
                        )
                    }
                }
            }

            if (error != null) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(error.orEmpty(), color = ParsCallColors.danger, style = ParsCallTypography.bodyMedium)
                }
            }
            if (notice != null) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(notice.orEmpty(), color = ParsCallColors.success, style = ParsCallTypography.bodyMedium)
                }
            }
            Text(
                "تماس ورودی در حال حاضر با بررسی دوره‌ای داخل برنامه دریافت می‌شود؛ اعلان تماس در پس‌زمینه هنوز نیاز به راه‌اندازی Firebase و Push دارد.",
                color = ParsCallColors.textSecondary,
                style = ParsCallTypography.bodyMedium,
            )
        }
    }
}

private fun String.toPersianCallStatus(): String = when (this) {
    "accepted" -> "پذیرفته‌شده"
    "declined" -> "ردشده"
    "cancelled" -> "لغوشده"
    "expired" -> "بی‌پاسخ"
    "ended" -> "پایان‌یافته"
    "pending" -> "در انتظار"
    else -> this
}
