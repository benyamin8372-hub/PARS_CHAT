package com.bentech.parscall.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
fun ParsCallTheme(content: @Composable () -> Unit) {
    val colorScheme = darkColorScheme(
        primary = ParsCallColors.purple1,
        secondary = ParsCallColors.purple2,
        tertiary = ParsCallColors.gold,
        background = ParsCallColors.bgBase,
        surface = ParsCallColors.bgElevated,
        error = ParsCallColors.danger,
        onPrimary = ParsCallColors.textPrimary,
        onSecondary = Color.White,
        onBackground = ParsCallColors.textPrimary,
        onSurface = ParsCallColors.textPrimary,
        onError = Color.White,
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ParsCallTypography.material,
        shapes = androidx.compose.material3.Shapes(
            extraSmall = RoundedCornerShape(ParsCallSpacing.radiusSmall),
            small = RoundedCornerShape(ParsCallSpacing.radiusSmall),
            medium = RoundedCornerShape(ParsCallSpacing.radiusMedium),
            large = RoundedCornerShape(ParsCallSpacing.radiusLarge),
            extraLarge = RoundedCornerShape(ParsCallSpacing.radiusXLarge),
        ),
        content = content,
    )
}
