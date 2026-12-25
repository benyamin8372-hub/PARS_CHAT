package com.bentech.parscall.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween

/** Motion timings and easing shared by Pars Call animations. */
object ParsCallMotion {
    const val FastMillis = 150
    const val BaseMillis = 250
    const val SlowMillis = 400
    const val RingPulseMillis = 1_800
    const val WaveformMillis = 400

    val expressiveEasing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
    val standardEasing = FastOutSlowInEasing

    fun fastTween() = tween<Float>(durationMillis = FastMillis, easing = standardEasing)
    fun baseTween() = tween<Float>(durationMillis = BaseMillis, easing = expressiveEasing)
    fun slowTween() = tween<Float>(durationMillis = SlowMillis, easing = standardEasing)
}
