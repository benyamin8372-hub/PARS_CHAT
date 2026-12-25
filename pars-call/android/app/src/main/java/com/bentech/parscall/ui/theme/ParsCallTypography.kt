package com.bentech.parscall.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Type scale for Pars Call.
 *
 * The Android resource font files are intentionally not fabricated here. Until
 * Vazirmatn and Inter assets are added under res/font, Android uses its native
 * sans-serif fallback; the numeric timer uses a tabular-friendly monospace face.
 */
object ParsCallTypography {
    val persianFamily: FontFamily = FontFamily.SansSerif
    val latinFamily: FontFamily = FontFamily.SansSerif
    val monoFamily: FontFamily = FontFamily.Monospace

    val display = TextStyle(
        fontFamily = persianFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 37.4.sp,
    )

    val headlineLarge = TextStyle(
        fontFamily = persianFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 33.6.sp,
    )

    val headlineMed = TextStyle(
        fontFamily = persianFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.6.sp,
    )

    val titleLarge = TextStyle(
        fontFamily = persianFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 23.8.sp,
    )

    val bodyLarge = TextStyle(
        fontFamily = persianFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.5.sp,
    )

    val bodyMedium = TextStyle(
        fontFamily = persianFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.5.sp,
    )

    val labelSmall = TextStyle(
        fontFamily = persianFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.4.sp,
    )

    val mono = TextStyle(
        fontFamily = monoFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 32.sp,
        lineHeight = 32.sp,
        fontFeatureSettings = "tnum",
    )

    val material = Typography(
        displayLarge = display,
        headlineLarge = headlineLarge,
        headlineMedium = headlineMed,
        titleLarge = titleLarge,
        bodyLarge = bodyLarge,
        bodyMedium = bodyMedium,
        labelSmall = labelSmall,
    )
}
