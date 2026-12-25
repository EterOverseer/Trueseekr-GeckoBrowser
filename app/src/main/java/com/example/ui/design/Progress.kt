package com.example.ui.design

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator as MaterialCircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator as MaterialLinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalTrueSeekrColors

@Composable
fun TsLinearProgressIndicator(
    progress: (() -> Float)? = null,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    strokeCap: StrokeCap = StrokeCap.Round,
) {
    if (progress != null) {
        MaterialLinearProgressIndicator(
            progress = progress,
            modifier = modifier,
            color = color,
            trackColor = trackColor,
            strokeCap = strokeCap,
        )
    } else if (LocalReducedMotion.current) {
        Box(
            modifier = modifier
                .defaultMinSize(minHeight = 4.dp)
                .clip(CircleShape)
                .background(trackColor),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.24f)
                    .fillMaxHeight()
                    .background(color.copy(alpha = 0.72f), CircleShape),
            )
        }
    } else {
        MaterialLinearProgressIndicator(
            modifier = modifier,
            color = color,
            trackColor = trackColor,
            strokeCap = strokeCap,
        )
    }
}

@Composable
fun TsCircularProgressIndicator(
    progress: (() -> Float)? = null,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    strokeWidth: Dp = 4.dp,
    trackColor: Color = Color.Transparent,
    strokeCap: StrokeCap = StrokeCap.Round,
) {
    if (progress != null) {
        MaterialCircularProgressIndicator(
            progress = progress,
            modifier = modifier,
            color = color,
            strokeWidth = strokeWidth,
            trackColor = trackColor,
            strokeCap = strokeCap,
        )
    } else if (LocalReducedMotion.current) {
        Canvas(modifier = modifier.then(Modifier.size(40.dp))) {
            val stroke = strokeWidth.toPx()
            val ringColor = if (trackColor == Color.Transparent) color.copy(alpha = 0.72f) else trackColor
            drawCircle(
                color = ringColor,
                radius = (size.minDimension - stroke) / 2f,
                style = Stroke(width = stroke, cap = strokeCap),
            )
        }
    } else {
        MaterialCircularProgressIndicator(
            modifier = modifier,
            color = color,
            strokeWidth = strokeWidth,
            trackColor = trackColor,
            strokeCap = strokeCap,
        )
    }
}

/**
 * Seek-line — a thin 2dp progress bar shown on the top edge of the Navbar.
 *
 * @param progress  0..1 fraction. null = indeterminate.
 * @param visible   Whether to draw at all. When false renders nothing (alpha=0).
 */
@Composable
fun TsSeekLine(
    progress: Float?,
    visible: Boolean,
    modifier: Modifier = Modifier,
    reducedMotion: Boolean = LocalReducedMotion.current,
    color: Color = LocalTrueSeekrColors.current.seekLine,
    height: Dp = TsSeekLineHeight,
) {
    if (!visible) return

    val trackColor = color.copy(alpha = 0.18f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(trackColor),
    ) {
        if (progress != null) {
            // Determinate
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .height(height)
                    .background(color),
            )
        } else if (!reducedMotion) {
            // Indeterminate sweep animation
            IndeterminateSeekLine(color = color, height = height)
        } else {
            // Reduced motion — static mid-sweep indicator
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.4f)
                    .height(height)
                    .background(color.copy(alpha = 0.7f)),
            )
        }
    }
}

@Composable
private fun IndeterminateSeekLine(color: Color, height: Dp) {
    val transition = rememberInfiniteTransition(label = "seek_line_indeterminate")
    val offset by transition.animateFloat(
        initialValue = -0.6f,
        targetValue  = 1.6f,
        animationSpec = infiniteRepeatable(
            animation  = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "seek_line_offset",
    )

    BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(height)) {
        Box(
            modifier = Modifier
                .width(maxWidth * 0.4f)
                .height(height)
                .offset(x = maxWidth * (offset * 0.6f))
                .background(color.copy(alpha = 0.85f)),
        )
    }
}

/**
 * Determinate/indeterminate progress bar matching design tokens.
 * Use inside cards, sheets, or forms.
 *
 * @param progress  0..1 fraction. null = indeterminate.
 */
@Composable
fun TsProgressBar(
    progress: Float?,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    if (progress != null) {
        TsLinearProgressIndicator(
            progress     = { progress.coerceIn(0f, 1f) },
            modifier     = modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(TsRadius.pill)),
            color        = color,
            trackColor   = trackColor,
        )
    } else {
        TsLinearProgressIndicator(
            modifier  = modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(TsRadius.pill)),
            color     = color,
            trackColor = trackColor,
        )
    }
}
