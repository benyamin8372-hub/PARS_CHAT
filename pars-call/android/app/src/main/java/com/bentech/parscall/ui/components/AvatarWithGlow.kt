package com.bentech.parscall.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.tooling.preview.Preview
import com.bentech.parscall.ui.theme.ParsCallColors
import com.bentech.parscall.ui.theme.ParsCallTheme

@Composable
fun AvatarWithGlow(
    initials: String,
    modifier: Modifier = Modifier,
    size: Dp = 120.dp,
    tint: Color = ParsCallColors.purple1,
    contentDescription: String = "تصویر مخاطب",
) {
    Box(
        modifier = modifier
            .size(size)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        RingPulse(
            modifier = Modifier.fillMaxSize(),
            tint = tint,
        )
        Surface(
            modifier = Modifier.size(size * 0.72f),
            shape = CircleShape,
            color = ParsCallColors.bgElevated,
        ) {
            Box(
                modifier = Modifier.background(
                    Brush.linearGradient(listOf(tint, ParsCallColors.purple2)),
                ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = initials.take(2).uppercase().ifBlank { "PC" },
                    color = Color.White,
                    fontSize = (size.value * 0.22f).sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun AvatarWithGlowPreview() {
    ParsCallTheme {
        AvatarWithGlow(initials = "PC")
    }
}
