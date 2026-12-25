package com.bentech.parscall.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.bentech.parscall.ui.theme.ParsCallColors
import com.bentech.parscall.ui.theme.ParsCallMotion
import com.bentech.parscall.ui.theme.ParsCallTheme

@Composable
fun VoiceWaveform(
    modifier: Modifier = Modifier,
    bars: Int = 40,
    color: Color = ParsCallColors.gold,
    minimumHeight: Dp = 5.dp,
    maximumHeight: Dp = 28.dp,
    barWidth: Dp = 2.dp,
) {
    val transition = rememberInfiniteTransition(label = "pars-call-waveform")
    Row(
        modifier = modifier.semantics { contentDescription = "موج بصری صدای تماس" },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(bars.coerceIn(1, 64)) { index ->
            val target = 0.36f + ((index * 17) % 61) / 100f
            val level by transition.animateFloat(
                initialValue = 0.16f,
                targetValue = target.coerceIn(0.25f, 0.95f),
                animationSpec = infiniteRepeatable(
                    animation = tween(
                        durationMillis = ParsCallMotion.WaveformMillis,
                        delayMillis = (index % 10) * 28,
                    ),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "wave-bar-$index",
            )
            val barHeight = minimumHeight + ((maximumHeight - minimumHeight) * level)
            Box(
                modifier = Modifier
                    .width(barWidth)
                    .height(barHeight)
                    .clip(RoundedCornerShape(ParsCallMotion.WaveformMillis.dp))
                    .background(color.copy(alpha = 0.72f + (level * 0.28f))),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun VoiceWaveformPreview() {
    ParsCallTheme {
        VoiceWaveform(modifier = Modifier.width(240.dp), bars = 40)
    }
}
