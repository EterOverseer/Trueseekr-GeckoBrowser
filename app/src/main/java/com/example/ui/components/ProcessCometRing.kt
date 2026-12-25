package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.browser.ProcessCometRingState
import com.example.ui.theme.LocalTrueSeekrColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Design 1 — Comet Ring around the 24dp TrueSeekr app icon for the MENU ("Setting") button.
 * Outer box is 44dp with an 18dp ring radius and 3dp stroke.
 * All animations run in draw / graphicsLayer phases and respect [animationsEnabled].
 */
@Composable
fun ProcessCometRing(
    state: ProcessCometRingState,
    onSelectedPill: Boolean,
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier,
    ringContainerSize: Dp = 44.dp,
    iconSize: Dp = 24.dp,
    strokeWidth: Dp = 3.dp,
) {
    val extendedColors = LocalTrueSeekrColors.current
    val colorScheme = MaterialTheme.colorScheme

    val primaryRingColor = if (onSelectedPill) colorScheme.onPrimary else colorScheme.primary
    val trackColor = if (onSelectedPill) {
        colorScheme.onPrimary.copy(alpha = 0.24f)
    } else {
        colorScheme.outlineVariant.copy(alpha = 0.45f)
    }
    val warningColor = extendedColors.warning
    val errorColor = colorScheme.error
    val successColor = extendedColors.success

    // One-time 450ms horizontal shake on entering Error state
    val shakeOffsetPx = remember { Animatable(0f) }
    val isError = state is ProcessCometRingState.Error
    LaunchedEffect(isError, animationsEnabled) {
        if (isError && animationsEnabled) {
            shakeOffsetPx.snapTo(0f)
            val targets = listOf(-8f, 8f, -6f, 6f, -3f, 3f, 0f)
            val stepMs = 450 / targets.size
            for (target in targets) {
                shakeOffsetPx.animateTo(target, tween(durationMillis = stepMs, easing = LinearEasing))
            }
        } else {
            shakeOffsetPx.snapTo(0f)
        }
    }

    // One-time 800ms completion burst (green ring + icon pop + 8 sparks)
    val completionProgress = remember { Animatable(0f) }
    val isCompleted = state is ProcessCometRingState.Completed
    LaunchedEffect(isCompleted, animationsEnabled) {
        if (isCompleted) {
            if (animationsEnabled) {
                completionProgress.snapTo(0f)
                completionProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 800, easing = LinearEasing),
                )
            } else {
                completionProgress.snapTo(0.5f)
            }
        } else {
            completionProgress.snapTo(0f)
        }
    }

    val isRunning = state is ProcessCometRingState.SingleRunning ||
        state is ProcessCometRingState.MultiRunning
    val isIndeterminate = (state as? ProcessCometRingState.SingleRunning)?.isIndeterminate == true ||
        (state is ProcessCometRingState.MultiRunning && state.segmentFractions.any { it == null })

    // Run continuous animations only when running AND animations are enabled
    val infiniteTransition = if (isRunning && animationsEnabled) {
        rememberInfiniteTransition(label = "comet_ring")
    } else {
        null
    }
    // Indeterminate rotation: 0.8 turns/sec => 1250ms per turn
    val spinAngle by if (infiniteTransition != null && isIndeterminate) {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1250, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "comet_spin",
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    }

    val headPulse by if (infiniteTransition != null) {
        infiniteTransition.animateFloat(
            initialValue = 0.72f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 650),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "comet_pulse",
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    }

    val badgeSpec: Triple<String, Color, Color>? = when (state) {
        is ProcessCometRingState.MultiRunning -> Triple(
            if (state.activeCount > 9) "9+" else state.activeCount.toString(),
            if (onSelectedPill) colorScheme.onPrimary else colorScheme.primary,
            if (onSelectedPill) colorScheme.primary else colorScheme.onPrimary,
        )
        is ProcessCometRingState.Warning -> Triple("!", warningColor, extendedColors.onWarning)
        is ProcessCometRingState.Error -> Triple("×", errorColor, colorScheme.onError)
        else -> null
    }

    val iconPopScale: () -> Float = {
        if (isCompleted && animationsEnabled) {
            val t = completionProgress.value
            when {
                t < 0.25f -> 1f + (t / 0.25f) * 0.18f
                t < 0.6f -> 1.18f - ((t - 0.25f) / 0.35f) * 0.18f
                else -> 1f
            }
        } else {
            1f
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(ringContainerSize)
            .graphicsLayer {
                translationX = shakeOffsetPx.value
            }
            .testTag("process_comet_ring"),
    ) {
        if (state !is ProcessCometRingState.Idle) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = strokeWidth.toPx()
                // Spec: radius 18dp inside 44dp box (falls back gracefully if container scaled)
                val targetRadius = minOf(18.dp.toPx(), (size.minDimension - strokePx) / 2f)
                val topLeft = Offset(
                    x = (size.width - targetRadius * 2f) / 2f,
                    y = (size.height - targetRadius * 2f) / 2f,
                )
                val arcSize = Size(targetRadius * 2f, targetRadius * 2f)
                val center = Offset(size.width / 2f, size.height / 2f)

                when (state) {
                    ProcessCometRingState.Idle -> Unit

                    is ProcessCometRingState.SingleRunning -> {
                        drawCircle(
                            color = trackColor,
                            radius = targetRadius,
                            center = center,
                            style = Stroke(width = strokePx),
                        )
                        if (state.isIndeterminate) {
                            val headStart = -90f + spinAngle
                            drawCometArc(
                                topLeft = topLeft,
                                arcSize = arcSize,
                                center = center,
                                radius = targetRadius,
                                strokePx = strokePx,
                                startAngle = headStart,
                                sweepAngle = 78f,
                                color = primaryRingColor,
                                headColor = Color.White,
                                headPulse = headPulse,
                            )
                        } else {
                            val sweep = (state.progressFraction ?: 0f).coerceIn(0.02f, 1f) * 360f
                            drawCometArc(
                                topLeft = topLeft,
                                arcSize = arcSize,
                                center = center,
                                radius = targetRadius,
                                strokePx = strokePx,
                                startAngle = -90f,
                                sweepAngle = sweep,
                                color = primaryRingColor,
                                headColor = Color.White,
                                headPulse = headPulse,
                            )
                        }
                    }

                    is ProcessCometRingState.MultiRunning -> {
                        drawCircle(
                            color = trackColor,
                            radius = targetRadius,
                            center = center,
                            style = Stroke(width = strokePx),
                        )
                        val segments = state.segmentFractions
                        if (segments.size <= 1) {
                            val frac = segments.firstOrNull()
                            if (frac == null) {
                                drawCometArc(
                                    topLeft = topLeft,
                                    arcSize = arcSize,
                                    center = center,
                                    radius = targetRadius,
                                    strokePx = strokePx,
                                    startAngle = -90f + spinAngle,
                                    sweepAngle = 110f,
                                    color = primaryRingColor,
                                    headColor = Color.White,
                                    headPulse = headPulse,
                                )
                            } else {
                                drawCometArc(
                                    topLeft = topLeft,
                                    arcSize = arcSize,
                                    center = center,
                                    radius = targetRadius,
                                    strokePx = strokePx,
                                    startAngle = -90f,
                                    sweepAngle = frac.coerceIn(0.03f, 1f) * 360f,
                                    color = primaryRingColor,
                                    headColor = Color.White,
                                    headPulse = headPulse,
                                )
                            }
                        } else {
                            val gapDeg = 10f
                            val slotDeg = (360f / segments.size) - gapDeg
                            segments.forEachIndexed { idx, frac ->
                                val segStart = -90f + idx * (360f / segments.size) + gapDeg / 2f
                                drawArc(
                                    color = trackColor,
                                    startAngle = segStart,
                                    sweepAngle = slotDeg,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                                )
                                val fillSweep = if (frac != null) {
                                    (slotDeg * frac.coerceIn(0.12f, 1f))
                                } else {
                                    val wave = 0.35f + 0.5f * ((sin((spinAngle + idx * 60f) * PI / 180.0).toFloat() + 1f) / 2f)
                                    slotDeg * wave
                                }
                                drawArc(
                                    color = primaryRingColor,
                                    startAngle = segStart,
                                    sweepAngle = fillSweep,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                                )
                            }
                        }
                    }

                    is ProcessCometRingState.Warning -> {
                        drawCircle(
                            color = warningColor,
                            radius = targetRadius,
                            center = center,
                            style = Stroke(width = strokePx),
                        )
                    }

                    is ProcessCometRingState.Error -> {
                        drawCircle(
                            color = errorColor,
                            radius = targetRadius,
                            center = center,
                            style = Stroke(width = strokePx),
                        )
                    }

                    is ProcessCometRingState.Completed -> {
                        val t = completionProgress.value
                        val ringAlpha = if (animationsEnabled) (1f - (t - 0.55f).coerceAtLeast(0f) / 0.45f).coerceIn(0f, 1f) else 1f
                        drawCircle(
                            color = successColor.copy(alpha = ringAlpha),
                            radius = targetRadius,
                            center = center,
                            style = Stroke(width = strokePx),
                        )
                        if (animationsEnabled && t < 1f) {
                            val sparkAlpha = (1f - t).coerceIn(0f, 1f)
                            val baseRadius = targetRadius + 2.dp.toPx()
                            val burstDist = 7.dp.toPx() * t
                            val sparkLen = 3.5.dp.toPx() * (1f - t * 0.5f)
                            repeat(8) { i ->
                                val rad = (i * 45.0 - 90.0) * PI / 180.0
                                val inner = Offset(
                                    x = center.x + (baseRadius + burstDist) * cos(rad).toFloat(),
                                    y = center.y + (baseRadius + burstDist) * sin(rad).toFloat(),
                                )
                                val outer = Offset(
                                    x = center.x + (baseRadius + burstDist + sparkLen) * cos(rad).toFloat(),
                                    y = center.y + (baseRadius + burstDist + sparkLen) * sin(rad).toFloat(),
                                )
                                drawLine(
                                    color = successColor.copy(alpha = sparkAlpha),
                                    start = inner,
                                    end = outer,
                                    strokeWidth = 2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Actual 24dp TrueSeekr app icon centered inside the ring
        TrueSeekrAppIconNavBadge(
            size = iconSize,
            modifier = Modifier.graphicsLayer {
                val s = iconPopScale()
                scaleX = s
                scaleY = s
            },
        )

        if (badgeSpec != null) {
            val (label, bg, fg) = badgeSpec
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-1).dp, y = 1.dp)
                    .size(16.dp)
                    .background(bg, CircleShape)
                    .border(
                        width = 1.2.dp,
                        color = if (onSelectedPill) colorScheme.primary else colorScheme.surfaceContainer,
                        shape = CircleShape,
                    )
                    .testTag("process_comet_badge"),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        lineHeight = 9.sp,
                    ),
                    color = fg,
                    maxLines = 1,
                    modifier = Modifier.padding(0.dp),
                )
            }
        }
    }
}

private fun DrawScope.drawCometArc(
    topLeft: Offset,
    arcSize: Size,
    center: Offset,
    radius: Float,
    strokePx: Float,
    startAngle: Float,
    sweepAngle: Float,
    color: Color,
    headColor: Color,
    headPulse: Float,
) {
    val safeSweep = sweepAngle.coerceIn(1f, 360f)
    // 3-step opacity tail: 35%, 65%, 100%
    val stepSweep = safeSweep / 3f
    drawArc(
        color = color.copy(alpha = 0.35f),
        startAngle = startAngle,
        sweepAngle = stepSweep + 1.5f,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokePx, cap = StrokeCap.Round),
    )
    drawArc(
        color = color.copy(alpha = 0.65f),
        startAngle = startAngle + stepSweep,
        sweepAngle = stepSweep + 1.5f,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokePx, cap = StrokeCap.Round),
    )
    drawArc(
        color = color.copy(alpha = 1.0f),
        startAngle = startAngle + stepSweep * 2f,
        sweepAngle = stepSweep,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokePx, cap = StrokeCap.Round),
    )

    // Gently pulsing white comet head dot
    val headRad = (startAngle + safeSweep) * PI / 180.0
    val headPos = Offset(
        x = center.x + radius * cos(headRad).toFloat(),
        y = center.y + radius * sin(headRad).toFloat(),
    )
    drawCircle(
        color = headColor.copy(alpha = 0.45f * headPulse),
        radius = strokePx * 0.95f * headPulse,
        center = headPos,
    )
    drawCircle(
        color = headColor,
        radius = strokePx * 0.56f,
        center = headPos,
    )
}

@Composable
fun processCometRingSemanticsSuffix(state: ProcessCometRingState): String = when (state) {
    ProcessCometRingState.Idle -> ""
    is ProcessCometRingState.SingleRunning -> {
        val core = if (state.progressPercent != null) {
            stringResource(R.string.pc_widget_status_running, state.jobName, state.progressPercent)
        } else {
            stringResource(R.string.pc_widget_status_indeterminate, state.jobName)
        }
        ", $core"
    }
    is ProcessCometRingState.MultiRunning -> {
        val countText = stringResource(R.string.pc_badge_active_multi, state.activeCount)
        val pctText = state.primaryPercent?.let { ", $it%" }.orEmpty()
        ", $countText$pctText"
    }
    is ProcessCometRingState.Warning ->
        ", ${stringResource(R.string.pc_widget_status_warning)} (${state.count})"
    is ProcessCometRingState.Error ->
        ", ${stringResource(R.string.pc_widget_status_error)} (${state.count})"
    is ProcessCometRingState.Completed ->
        ", ${stringResource(R.string.pc_widget_status_completed, state.jobName)}"
}
