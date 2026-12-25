package com.bentech.parscall.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.bentech.parscall.ui.components.AvatarWithGlow
import com.bentech.parscall.ui.components.SwipeToConfirm
import com.bentech.parscall.ui.components.VoiceWaveform
import com.bentech.parscall.ui.theme.ParsCallColors
import com.bentech.parscall.ui.theme.ParsCallMotion
import com.bentech.parscall.ui.theme.ParsCallSpacing
import com.bentech.parscall.ui.theme.ParsCallTheme
import com.bentech.parscall.ui.theme.ParsCallTypography

@Composable
fun IncomingCallScreen(
    callerName: String,
    callerUsername: String,
    modifier: Modifier = Modifier,
    ringtoneName: String = "Aurora Ring",
    onAnswer: () -> Unit,
    onDecline: () -> Unit,
    onRemindMe: () -> Unit = {},
    onContactInfo: () -> Unit = {},
) {
    val transition = rememberInfiniteTransition(label = "incoming-avatar-breathing")
    val breathingScale by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(2_000, easing = ParsCallMotion.standardEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "avatar-breathe",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ParsCallColors.bgBase),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-90).dp)
                .size(340.dp)
                .blur(80.dp)
                .background(
                    Brush.radialGradient(
                        listOf(ParsCallColors.purple2.copy(alpha = 0.32f), Color.Transparent),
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
            verticalArrangement = Arrangement.spacedBy(ParsCallSpacing.x4),
        ) {
            Spacer(Modifier.height(ParsCallSpacing.x2))
            Text(
                text = "تماس ورودی · Pars Mobile",
                color = ParsCallColors.textSecondary,
                style = ParsCallTypography.labelSmall,
            )
            AvatarWithGlow(
                initials = callerName.split(" ").firstOrNull().orEmpty().take(2),
                size = 148.dp,
                modifier = Modifier.graphicsLayer {
                    scaleX = breathingScale
                    scaleY = breathingScale
                },
                tint = ParsCallColors.purple2,
                contentDescription = "تماس ورودی از $callerName",
            )
            Text(
                text = callerName,
                color = ParsCallColors.textPrimary,
                style = ParsCallTypography.headlineLarge,
            )
            Text(
                text = "@$callerUsername",
                color = ParsCallColors.textSecondary,
                style = ParsCallTypography.bodyMedium,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ParsCallSpacing.x3),
            ) {
                Text("♫", color = ParsCallColors.gold, style = ParsCallTypography.headlineMed)
                Column {
                    Text(
                        text = ringtoneName,
                        color = ParsCallColors.textPrimary,
                        style = ParsCallTypography.titleLarge,
                    )
                    Text(
                        text = "آهنگ زنگ انتخاب‌شده",
                        color = ParsCallColors.textSecondary,
                        style = ParsCallTypography.labelSmall,
                    )
                }
                VoiceWaveform(
                    modifier = Modifier.size(width = 84.dp, height = 28.dp),
                    bars = 12,
                    maximumHeight = 18.dp,
                    color = ParsCallColors.gold,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ParsCallSpacing.x3, Alignment.CenterHorizontally),
            ) {
                AssistChip(
                    onClick = onRemindMe,
                    label = { Text("یادآوری") },
                )
                AssistChip(
                    onClick = onContactInfo,
                    label = { Text("اطلاعات تماس") },
                )
            }

            Spacer(Modifier.height(ParsCallSpacing.x2))
            SwipeToConfirm(
                label = "برای پاسخ، به سمت انتها بکشید",
                onConfirm = onAnswer,
                tint = ParsCallColors.success,
            )
            SwipeToConfirm(
                label = "برای رد تماس، به سمت انتها بکشید",
                onConfirm = onDecline,
                tint = ParsCallColors.danger,
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun IncomingCallScreenPreview() {
    ParsCallTheme {
        IncomingCallScreen(
            callerName = "آرمان رضایی",
            callerUsername = "arman_01",
            onAnswer = {},
            onDecline = {},
        )
    }
}
