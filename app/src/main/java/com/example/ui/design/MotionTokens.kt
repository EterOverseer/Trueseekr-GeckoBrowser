package com.example.ui.design

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.compositionLocalOf

// ─────────────────────────────────────────────────────────────
// Timing tokens (milliseconds)
// ─────────────────────────────────────────────────────────────

object TsDuration {
    const val pressDown:      Int = 90
    const val pressRelease:   Int = 180
    const val stateCrossfade: Int = 160
    const val seekLineLerp:   Int = 220
    const val sheetEnter:     Int = 260
    const val sheetExit:      Int = 200
    const val cardExpand:     Int = 220
    const val themeReveal:    Int = 420
    const val successHold:    Int = 3000
    const val successFade:    Int = 200
    /** Used in place of all animated durations when Reduced Motion is active. */
    const val instant:        Int = 0
    const val instantFade:    Int = 60
}

// ─────────────────────────────────────────────────────────────
// Easing tokens
// ─────────────────────────────────────────────────────────────

object TsEasing {
    val pressDown     = FastOutLinearInEasing
    val pressRelease  = spring<Float>(
        dampingRatio  = 0.65f,
        stiffness     = 500f,
    )
    val stateCross    = FastOutSlowInEasing
    val seekLine      = LinearOutSlowInEasing
    val sheetEnter    = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)
    val sheetExit     = CubicBezierEasing(0.4f, 0.0f, 1.0f, 1.0f)
    val cardExpand    = spring<Float>(dampingRatio = 0.85f, stiffness = 420f)
    val themeReveal   = FastOutSlowInEasing
}

// ─────────────────────────────────────────────────────────────
// Convenience spec builders that respect Reduced Motion
// ─────────────────────────────────────────────────────────────

/** Tween spec that collapses to [TsDuration.instantFade] when [reducedMotion] is true. */
fun <T> tsMotionTween(
    durationMs: Int,
    reducedMotion: Boolean,
) = if (reducedMotion) {
    tween<T>(durationMillis = TsDuration.instantFade)
} else {
    tween<T>(durationMillis = durationMs)
}

/** Spring spec that collapses to a snappy 0-ms tween when [reducedMotion] is true. */
fun <T> tsMotionSpring(
    dampingRatio: Float = Spring.DampingRatioMediumBouncy,
    stiffness: Float    = Spring.StiffnessMedium,
    reducedMotion: Boolean,
) = if (reducedMotion) {
    tween<T>(durationMillis = TsDuration.instantFade)
} else {
    spring<T>(dampingRatio = dampingRatio, stiffness = stiffness)
}

// ─────────────────────────────────────────────────────────────
// CompositionLocal — set by TrueSeekrBrowserTheme
// ─────────────────────────────────────────────────────────────

/**
 * True when the user has enabled "Reduce motion" in app settings OR
 * the system-level animator duration scale is 0.
 */
val LocalReducedMotion = compositionLocalOf { false }
