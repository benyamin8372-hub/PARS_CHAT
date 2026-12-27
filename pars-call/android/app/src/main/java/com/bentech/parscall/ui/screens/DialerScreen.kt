package com.bentech.parscall.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.bentech.parscall.ui.components.Dialpad
import com.bentech.parscall.ui.components.GlowButton
import com.bentech.parscall.ui.theme.ParsCallColors
import com.bentech.parscall.ui.theme.ParsCallSpacing
import com.bentech.parscall.ui.theme.ParsCallTheme
import com.bentech.parscall.ui.theme.ParsCallTypography

@Composable
fun DialerScreen(
    onStartCall: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenContacts: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var number by remember { mutableStateOf("") }
    val bounce = remember { Animatable(1f) }

    LaunchedEffect(number) {
        if (number.isNotEmpty()) {
            bounce.animateTo(1.07f, spring(dampingRatio = 0.42f, stiffness = 520f))
            bounce.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 520f))
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ParsCallColors.bgBase)
            .padding(horizontal = ParsCallSpacing.x6, vertical = ParsCallSpacing.x4),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(ParsCallSpacing.x3),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Pars Call",
                style = ParsCallTypography.headlineLarge.copy(
                    brush = Brush.linearGradient(
                        listOf(ParsCallColors.purple1, ParsCallColors.purple2),
                    ),
                ),
            )
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.semantics { contentDescription = "تنظیمات" },
            ) {
                Text("⚙", color = ParsCallColors.textSecondary)
            }
        }

        Spacer(Modifier.height(ParsCallSpacing.x2))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .graphicsLayer {
                    scaleX = bounce.value
                    scaleY = bounce.value
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = number.ifBlank { "—" },
                color = if (number.isBlank()) ParsCallColors.textMuted else ParsCallColors.textPrimary,
                style = ParsCallTypography.mono,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { contentDescription = "شماره یا شناسهٔ واردشده: $number" },
            )
        }

        Dialpad(
            onDigit = { digit -> number = (number + digit).take(24) },
            modifier = Modifier.padding(vertical = ParsCallSpacing.x2),
            keySize = 72.dp,
        )

        Spacer(Modifier.weight(1f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = { number = number.dropLast(1) },
                enabled = number.isNotEmpty(),
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .semantics { contentDescription = "حذف رقم آخر" },
            ) {
                Text("⌫", color = if (number.isEmpty()) ParsCallColors.textMuted else ParsCallColors.textPrimary)
            }

            GlowButton(
                label = "تماس",
                icon = "☎",
                onClick = { if (number.isNotBlank()) onStartCall(number) },
                tint = ParsCallColors.success,
                diameter = 88.dp,
                enabled = number.isNotBlank(),
            )

            TextButton(
                onClick = onOpenContacts,
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .semantics { contentDescription = "مخاطبان" },
            ) {
                Text("◉", color = ParsCallColors.textPrimary)
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun DialerScreenPreview() {
    ParsCallTheme {
        DialerScreen(
            onStartCall = {},
            onOpenSettings = {},
            onOpenContacts = {},
        )
    }
}
