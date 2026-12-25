package com.bentech.parscall.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.consume
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.bentech.parscall.ui.theme.ParsCallColors
import com.bentech.parscall.ui.theme.ParsCallTheme
import kotlin.math.roundToInt

@Composable
fun SwipeToConfirm(
    label: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = ParsCallColors.success,
    threshold: Float = 0.70f,
) {
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val thumbSize = 56.dp
    val sidePadding = 8.dp
    val thumbPx = with(density) { thumbSize.toPx() }
    val paddingPx = with(density) { sidePadding.toPx() }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(72.dp)
            .clip(CircleShape)
            .background(ParsCallColors.bgElevated)
            .border(1.dp, ParsCallColors.borderSubtle, CircleShape),
    ) {
        val maxTravel = (with(density) { maxWidth.toPx() } - thumbPx - (paddingPx * 2))
            .coerceAtLeast(0f)
        var draggedDistance by remember { mutableFloatStateOf(0f) }
        val animatedDistance by animateFloatAsState(
            targetValue = draggedDistance,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
            label = "swipe-confirm-offset",
        )
        val directionSign = if (isRtl) -1f else 1f

        Box(
            modifier = Modifier
                .fillMaxSize()
                .semantics {
                    contentDescription = label
                    role = Role.Button
                    onClick(label = label) {
                        onConfirm()
                        true
                    }
                }
                .pointerInput(maxTravel, directionSign, threshold, onConfirm) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            draggedDistance = (draggedDistance + (dragAmount * directionSign))
                                .coerceIn(0f, maxTravel)
                        },
                        onDragEnd = {
                            if (maxTravel > 0f && draggedDistance >= maxTravel * threshold.coerceIn(0.1f, 0.95f)) {
                                onConfirm()
                            }
                            draggedDistance = 0f
                        },
                        onDragCancel = { draggedDistance = 0f },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = ParsCallColors.textSecondary,
                textAlign = TextAlign.Center,
            )
            val thumbX = if (isRtl) maxTravel - animatedDistance else animatedDistance
            Box(
                modifier = Modifier
                    .absoluteOffset {
                        IntOffset((paddingPx + thumbX).roundToInt(), 0)
                    }
                    .size(thumbSize)
                    .clip(CircleShape)
                    .background(tint),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (isRtl) "‹" else "›",
                    color = Color.White,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SwipeToConfirmPreview() {
    ParsCallTheme {
        SwipeToConfirm(label = "برای پاسخ بکشید", onConfirm = {})
    }
}
