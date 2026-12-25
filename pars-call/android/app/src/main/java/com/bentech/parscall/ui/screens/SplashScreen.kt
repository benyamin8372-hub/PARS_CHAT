package com.bentech.parscall.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.bentech.parscall.ui.components.RingPulse
import com.bentech.parscall.ui.theme.ParsCallColors
import com.bentech.parscall.ui.theme.ParsCallTheme
import com.bentech.parscall.ui.theme.ParsCallTypography
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    autoNavigate: Boolean = true,
) {
    val transition = rememberInfiniteTransition(label = "splash-gradient-drift")
    val drift by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(3_200),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "splash-drift",
    )

    LaunchedEffect(autoNavigate) {
        if (autoNavigate) {
            delay(1_500)
            onFinished()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ParsCallColors.bgBase),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .offset(x = (-96).dp, y = (-150).dp)
                .size(300.dp)
                .graphicsLayer(scaleX = drift, scaleY = drift)
                .blur(90.dp)
                .background(
                    Brush.radialGradient(
                        listOf(ParsCallColors.purple1.copy(alpha = 0.45f), Color.Transparent),
                    ),
                    CircleShape,
                ),
        )
        Box(
            modifier = Modifier
                .offset(x = 120.dp, y = 180.dp)
                .size(250.dp)
                .blur(90.dp)
                .background(
                    Brush.radialGradient(
                        listOf(ParsCallColors.purple2.copy(alpha = 0.28f), Color.Transparent),
                    ),
                    CircleShape,
                ),
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            RingPulse(
                modifier = Modifier.size(124.dp),
                tint = ParsCallColors.purple2,
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .background(
                            Brush.linearGradient(
                                listOf(ParsCallColors.purple1, ParsCallColors.purple2),
                            ),
                            CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("PC", color = Color.White, style = ParsCallTypography.headlineMed)
                }
            }
            Spacer(Modifier.height(ParsCallColorsSpacing))
            Text(
                text = "Pars Call",
                style = TextStyle(
                    fontFamily = ParsCallTypography.latinFamily,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    fontSize = 34.sp,
                    brush = Brush.linearGradient(
                        listOf(ParsCallColors.textPrimary, ParsCallColors.purple2),
                    ),
                ),
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "تماس شفاف، ساده و پایدار",
                color = ParsCallColors.textSecondary,
                style = ParsCallTypography.bodyMedium,
            )
        }
    }
}

private val ParsCallColorsSpacing = 24.dp

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SplashScreenPreview() {
    ParsCallTheme {
        SplashScreen(onFinished = {}, autoNavigate = false)
    }
}
