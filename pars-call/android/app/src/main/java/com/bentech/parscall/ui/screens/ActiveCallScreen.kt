package com.bentech.parscall.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.bentech.parscall.ui.components.AvatarWithGlow
import com.bentech.parscall.ui.components.CallTimer
import com.bentech.parscall.ui.components.GlowButton
import com.bentech.parscall.ui.components.NetworkQuality
import com.bentech.parscall.ui.components.NetworkQualityChip
import com.bentech.parscall.ui.components.VoiceWaveform
import com.bentech.parscall.ui.theme.ParsCallColors
import com.bentech.parscall.ui.theme.ParsCallMotion
import com.bentech.parscall.ui.theme.ParsCallSpacing
import com.bentech.parscall.ui.theme.ParsCallTheme
import com.bentech.parscall.ui.theme.ParsCallTypography

sealed interface CallUiState {
    data object Idle : CallUiState
    data object Connecting : CallUiState
    data object Ringing : CallUiState
    data object Outgoing : CallUiState
    data class Connected(
        val durationSec: Long,
        val quality: NetworkQuality,
    ) : CallUiState
    data class Reconnecting(val attempt: Int) : CallUiState
    data class Failed(val reason: String) : CallUiState
    data class Ended(val durationSec: Long) : CallUiState
}

@Composable
fun ActiveCallScreen(
    state: CallUiState,
    displayName: String,
    username: String,
    modifier: Modifier = Modifier,
    isMuted: Boolean = false,
    isSpeakerOn: Boolean = false,
    isOnHold: Boolean = false,
    isRecording: Boolean = false,
    onMuteToggle: () -> Unit = {},
    onSpeakerToggle: () -> Unit = {},
    onKeypad: () -> Unit = {},
    onHoldToggle: () -> Unit = {},
    onRecordToggle: () -> Unit = {},
    onAddParticipant: () -> Unit = {},
    onDecline: () -> Unit = {},
    onEnd: () -> Unit = {},
    onRetry: () -> Unit = {},
) {
    val elapsedSeconds = when (state) {
        is CallUiState.Connected -> state.durationSec
        is CallUiState.Ended -> state.durationSec
        else -> 0L
    }
    val quality = (state as? CallUiState.Connected)?.quality ?: NetworkQuality.Unknown
    val statusText = when (state) {
        CallUiState.Idle -> "آمادهٔ تماس"
        CallUiState.Connecting -> "در حال اتصال…"
        CallUiState.Ringing -> "در حال زنگ خوردن…"
        CallUiState.Outgoing -> "تماس خروجی"
        is CallUiState.Connected -> "تماس برقرار است"
        is CallUiState.Reconnecting -> "در حال بازیابی ارتباط"
        is CallUiState.Failed -> "اتصال ناموفق بود"
        is CallUiState.Ended -> "تماس پایان یافت"
    }
    var showFailure by remember(state) { mutableStateOf(state is CallUiState.Failed) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ParsCallColors.bgBase),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-110).dp)
                .size(340.dp)
                .blur(80.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(ParsCallColors.purple1.copy(alpha = 0.38f), Color.Transparent),
                    ),
                    CircleShape,
                ),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ParsCallSpacing.x6, vertical = ParsCallSpacing.x5),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(ParsCallSpacing.x3),
        ) {
            Spacer(Modifier.height(ParsCallSpacing.x2))
            AvatarWithGlow(
                initials = displayName.split(" ").firstOrNull().orEmpty().take(2),
                size = 120.dp,
                contentDescription = "تصویر $displayName",
            )
            Text(
                text = displayName,
                style = ParsCallTypography.headlineLarge,
                color = ParsCallColors.textPrimary,
            )
            Text(
                text = "@$username",
                style = ParsCallTypography.bodyMedium,
                color = ParsCallColors.textSecondary,
            )
            CallTimer(seconds = elapsedSeconds)
            NetworkQualityChip(quality = quality)
            Text(
                text = statusText,
                style = ParsCallTypography.bodyMedium,
                color = ParsCallColors.textSecondary,
            )

            if (state is CallUiState.Reconnecting) {
                ReconnectingBanner(attempt = state.attempt)
            }

            VoiceWaveform(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
                    .padding(horizontal = ParsCallSpacing.x2),
                bars = 40,
                color = ParsCallColors.gold,
                maximumHeight = 24.dp,
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(ParsCallSpacing.x3),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    CallControl("میکروفون", "◖", isMuted, onMuteToggle)
                    CallControl("بلندگو", "◉", isSpeakerOn, onSpeakerToggle)
                    CallControl("صفحه‌کلید", "⌗", false, onKeypad)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    CallControl("نگه‌داشتن", "Ⅱ", isOnHold, onHoldToggle)
                    CallControl("ضبط", "●", isRecording, onRecordToggle)
                    CallControl("افزودن", "+", false, onAddParticipant)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = ParsCallSpacing.x2, bottom = ParsCallSpacing.x3),
                horizontalArrangement = Arrangement.spacedBy(ParsCallSpacing.x6, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlowButton(
                    label = "رد تماس",
                    icon = "×",
                    onClick = onDecline,
                    tint = ParsCallColors.danger,
                    diameter = 88.dp,
                )
                GlowButton(
                    label = "پایان تماس",
                    icon = "☎",
                    onClick = onEnd,
                    tint = ParsCallColors.success,
                    diameter = 88.dp,
                )
            }
        }
    }

    if (state is CallUiState.Failed && showFailure) {
        AlertDialog(
            onDismissRequest = { showFailure = false },
            title = { Text("تماس برقرار نشد") },
            text = { Text(state.reason) },
            confirmButton = {
                TextButton(onClick = onRetry) {
                    Text("تلاش دوباره", color = ParsCallColors.purple2)
                }
            },
            dismissButton = {
                TextButton(onClick = { showFailure = false }) {
                    Text("بستن", color = ParsCallColors.textSecondary)
                }
            },
            containerColor = ParsCallColors.bgElevated,
            titleContentColor = ParsCallColors.textPrimary,
            textContentColor = ParsCallColors.textSecondary,
        )
    }
}

@Composable
private fun CallControl(
    label: String,
    glyph: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(
                    if (active) {
                        Brush.linearGradient(listOf(ParsCallColors.purple1, ParsCallColors.purple2))
                    } else {
                        Brush.linearGradient(listOf(ParsCallColors.bgGlass, ParsCallColors.bgElevated))
                    },
                )
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = glyph,
                color = ParsCallColors.textPrimary,
                style = ParsCallTypography.headlineMed,
            )
        }
        Text(
            text = label,
            color = if (active) ParsCallColors.textPrimary else ParsCallColors.textSecondary,
            style = ParsCallTypography.labelSmall,
        )
    }
}

@Composable
private fun ReconnectingBanner(attempt: Int) {
    val transition = rememberInfiniteTransition(label = "reconnecting-dots")
    val dotAlpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(ParsCallMotion.BaseMillis, easing = ParsCallMotion.standardEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "reconnecting-alpha",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(ParsCallColors.warning.copy(alpha = 0.12f), CircleShape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "ارتباط ناپایدار است · تلاش ${attempt.coerceAtLeast(1)}",
            color = ParsCallColors.warning,
            style = ParsCallTypography.bodyMedium,
        )
        Text(
            text = "   • • •",
            color = ParsCallColors.warning.copy(alpha = dotAlpha),
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun ActiveCallScreenPreview() {
    ParsCallTheme {
        ActiveCallScreen(
            state = CallUiState.Connected(125, NetworkQuality.Good),
            displayName = "آرمان رضایی",
            username = "arman_01",
        )
    }
}
