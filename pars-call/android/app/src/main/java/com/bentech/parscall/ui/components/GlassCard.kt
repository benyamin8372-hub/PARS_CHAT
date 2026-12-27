package com.bentech.parscall.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.bentech.parscall.ui.theme.ParsCallColors
import com.bentech.parscall.ui.theme.ParsCallSpacing
import com.bentech.parscall.ui.theme.ParsCallTheme

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(ParsCallSpacing.radiusLarge),
    contentPadding: Dp = ParsCallSpacing.x4,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .clip(shape)
            .background(ParsCallColors.bgGlass, shape)
            .border(1.dp, ParsCallColors.borderSubtle, shape)
            .padding(contentPadding),
        content = content,
    )
}

@Preview(showBackground = true)
@Composable
private fun GlassCardPreview() {
    ParsCallTheme {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            androidx.compose.material3.Text(
                text = "Glass surface",
                color = ParsCallColors.textPrimary,
            )
        }
    }
}
