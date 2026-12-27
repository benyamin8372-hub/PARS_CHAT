package com.bentech.parscall.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import com.bentech.parscall.ui.theme.ParsCallColors
import com.bentech.parscall.ui.theme.ParsCallTheme
import com.bentech.parscall.ui.theme.ParsCallTypography

@Composable
fun CallTimer(
    seconds: Long,
    modifier: Modifier = Modifier,
    color: Color = ParsCallColors.textPrimary,
) {
    val safeSeconds = seconds.coerceAtLeast(0)
    val hours = safeSeconds / 3_600
    val minutes = (safeSeconds % 3_600) / 60
    val remainingSeconds = safeSeconds % 60
    val value = if (hours > 0) {
        "%02d:%02d:%02d".format(hours, minutes, remainingSeconds)
    } else {
        "%02d:%02d".format(minutes, remainingSeconds)
    }

    Text(
        text = value,
        modifier = modifier,
        style = ParsCallTypography.mono.copy(color = color),
    )
}

@Preview(showBackground = true)
@Composable
private fun CallTimerPreview() {
    ParsCallTheme {
        CallTimer(seconds = 1_245)
    }
}
