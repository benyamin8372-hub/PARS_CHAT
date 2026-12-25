package com.bentech.parscall.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.bentech.parscall.ui.theme.ParsCallColors
import com.bentech.parscall.ui.theme.ParsCallTheme

enum class NetworkQuality {
    Excellent,
    Good,
    Fair,
    Poor,
    Unknown,
}

@Composable
fun NetworkQualityChip(
    quality: NetworkQuality,
    modifier: Modifier = Modifier,
) {
    val (label, tint) = when (quality) {
        NetworkQuality.Excellent -> "اتصال عالی" to ParsCallColors.success
        NetworkQuality.Good -> "اتصال خوب" to ParsCallColors.success
        NetworkQuality.Fair -> "اتصال متوسط" to ParsCallColors.warning
        NetworkQuality.Poor -> "اتصال ضعیف" to ParsCallColors.danger
        NetworkQuality.Unknown -> "در حال سنجش" to ParsCallColors.textSecondary
    }

    Row(
        modifier = modifier
            .background(tint.copy(alpha = 0.10f), RoundedCornerShape(999.dp))
            .border(1.dp, tint.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "●",
            color = tint,
            modifier = Modifier.padding(end = 7.dp),
        )
        Text(
            text = label,
            color = ParsCallColors.textPrimary,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun NetworkQualityChipPreview() {
    ParsCallTheme {
        NetworkQualityChip(quality = NetworkQuality.Good)
    }
}
