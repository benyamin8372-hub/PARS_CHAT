package com.bentech.parscall.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.tooling.preview.Preview
import com.bentech.parscall.ui.theme.ParsCallColors
import com.bentech.parscall.ui.theme.ParsCallTheme

@Composable
fun GlowButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = ParsCallColors.purple1,
    icon: String? = null,
    diameter: Dp? = null,
    minHeight: Dp = 56.dp,
) {
    val shape = if (diameter != null) CircleShape else RoundedCornerShape(18.dp)
    val sizeModifier = if (diameter != null) {
        Modifier.size(diameter)
    } else {
        Modifier.defaultMinSize(minHeight = minHeight).height(minHeight)
    }
    val gradient = Brush.linearGradient(
        colors = listOf(tint, ParsCallColors.purple2),
    )

    Box(
        modifier = modifier
            .then(sizeModifier)
            .shadow(
                elevation = if (enabled) 18.dp else 0.dp,
                shape = shape,
                clip = false,
                ambientColor = tint.copy(alpha = 0.30f),
                spotColor = tint.copy(alpha = 0.24f),
            )
            .background(if (enabled) gradient else Brush.linearGradient(
                listOf(ParsCallColors.textMuted, ParsCallColors.textMuted),
            ), shape)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics {
                contentDescription = label
                role = Role.Button
            }
            .padding(horizontal = if (diameter == null) 18.dp else 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Text(
                    text = icon,
                    color = ParsCallColors.textPrimary,
                    fontSize = if (diameter != null) 18.sp else 20.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (diameter == null) {
                Text(
                    text = label,
                    color = ParsCallColors.textPrimary.copy(alpha = if (enabled) 1f else 0.55f),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(start = if (icon == null) 0.dp else 8.dp),
                )
            } else {
                Text(
                    text = label,
                    color = ParsCallColors.textPrimary.copy(alpha = if (enabled) 1f else 0.55f),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun GlowButtonPreview() {
    ParsCallTheme {
        GlowButton(
            label = "تماس",
            icon = "☎",
            onClick = {},
            tint = ParsCallColors.success,
            diameter = 88.dp,
        )
    }
}
