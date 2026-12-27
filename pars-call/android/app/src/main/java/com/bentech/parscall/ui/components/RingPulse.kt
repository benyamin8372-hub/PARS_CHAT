package com.bentech.parscall.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.bentech.parscall.ui.theme.ParsCallColors
import com.bentech.parscall.ui.theme.ParsCallMotion
import com.bentech.parscall.ui.theme.ParsCallTheme

@Composable
fun RingPulse(
    modifier: Modifier = Modifier,
    tint: Color = ParsCallColors.purple1,
    ringCount: Int = 3,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val transition = rememberInfiniteTransition(label = "pars-call-ring-pulse")

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        repeat(ringCount.coerceIn(1, 5)) { index ->
            val progress by transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(
                        durationMillis = ParsCallMotion.RingPulseMillis,
                        delayMillis = index * (ParsCallMotion.RingPulseMillis / ringCount.coerceAtLeast(1)),
                    ),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "ring-$index",
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val scale = 0.66f + (progress * 0.38f)
                        scaleX = scale
                        scaleY = scale
                        alpha = (1f - progress) * 0.64f
                    }
                    .clip(CircleShape)
                    .border(1.dp, tint, CircleShape),
            )
        }
        content()
    }
}

@Preview(showBackground = true)
@Composable
private fun RingPulsePreview() {
    ParsCallTheme {
        RingPulse(modifier = Modifier.fillMaxSize().then(Modifier)) {
            androidx.compose.material3.Text("PC", color = ParsCallColors.textPrimary)
        }
    }
}
