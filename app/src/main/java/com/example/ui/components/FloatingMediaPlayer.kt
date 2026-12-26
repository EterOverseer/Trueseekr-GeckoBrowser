package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.media.BrowserMediaController
import com.example.media.BrowserMediaUiState
import com.example.media.MediaPlaybackStatus
import com.example.media.SoundSourceItem
import com.example.ui.design.LocalReducedMotion
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

enum class FloatingMediaState {
    NONE,
    CIRCLE,
    CAPSULE,
    DECK,
    HIDDEN,
}

/**
 * Pure session-aware reducer for [FloatingMediaState] transitions.
 * Extracted so unit tests can verify auto-expand-once, hide, and restore behaviors deterministically.
 */
data class FloatingMediaControllerState(
    val displayState: FloatingMediaState = FloatingMediaState.NONE,
    val lastSessionKey: String? = null,
    val autoExpandedSessionKey: String? = null,
) {
    fun onMediaChanged(isActive: Boolean, sessionKey: String?): FloatingMediaControllerState {
        if (!isActive || sessionKey.isNullOrBlank()) {
            return copy(displayState = FloatingMediaState.NONE, lastSessionKey = null)
        }
        val isNewSession = sessionKey != lastSessionKey
        if (isNewSession) {
            // New session always rises to CIRCLE (even if previous session was HIDDEN)
            return copy(
                displayState = FloatingMediaState.CIRCLE,
                lastSessionKey = sessionKey,
            )
        }
        if (displayState == FloatingMediaState.NONE) {
            return copy(displayState = FloatingMediaState.CIRCLE)
        }
        return this
    }

    fun shouldAutoExpandToCapsule(): Boolean =
        displayState == FloatingMediaState.CIRCLE &&
            !lastSessionKey.isNullOrBlank() &&
            autoExpandedSessionKey != lastSessionKey

    fun onAutoExpandCompleted(): FloatingMediaControllerState =
        if (shouldAutoExpandToCapsule()) {
            copy(
                displayState = FloatingMediaState.CAPSULE,
                autoExpandedSessionKey = lastSessionKey,
            )
        } else {
            this
        }

    fun onTapCircle(): FloatingMediaControllerState =
        if (displayState == FloatingMediaState.CIRCLE) {
            copy(displayState = FloatingMediaState.CAPSULE, autoExpandedSessionKey = lastSessionKey)
        } else {
            this
        }

    fun onHideFromCircle(): FloatingMediaControllerState =
        if (displayState == FloatingMediaState.CIRCLE) {
            copy(displayState = FloatingMediaState.HIDDEN, autoExpandedSessionKey = lastSessionKey)
        } else {
            this
        }

    fun onRestoreFromHidden(): FloatingMediaControllerState =
        if (displayState == FloatingMediaState.HIDDEN) {
            // Restores to CIRCLE without auto-expanding again for the same session
            copy(displayState = FloatingMediaState.CIRCLE, autoExpandedSessionKey = lastSessionKey)
        } else {
            this
        }

    fun onExpandToDeck(): FloatingMediaControllerState =
        if (displayState == FloatingMediaState.CAPSULE || displayState == FloatingMediaState.CIRCLE) {
            copy(displayState = FloatingMediaState.DECK, autoExpandedSessionKey = lastSessionKey)
        } else {
            this
        }

    fun onCollapse(): FloatingMediaControllerState = when (displayState) {
        FloatingMediaState.DECK -> copy(displayState = FloatingMediaState.CAPSULE)
        FloatingMediaState.CAPSULE -> copy(displayState = FloatingMediaState.CIRCLE)
        else -> this
    }

    fun onBack(): Pair<FloatingMediaControllerState, Boolean> = when (displayState) {
        FloatingMediaState.DECK -> copy(displayState = FloatingMediaState.CAPSULE) to true
        FloatingMediaState.CAPSULE -> copy(displayState = FloatingMediaState.CIRCLE) to true
        else -> this to false
    }
}

fun mediaSessionKeyFor(state: BrowserMediaUiState): String? {
    if (!state.isActive) return null
    val tab = state.sourceTabId?.toString() ?: "none"
    val url = state.sourceUrl.ifBlank { state.title.ifBlank { "active" } }
    return "$tab|$url"
}

const val FLOATING_MEDIA_DECK_HEIGHT_DP = 216
const val FLOATING_MEDIA_SOURCES_HEIGHT_DP = 264
const val FLOATING_MEDIA_AUTO_EXPAND_MS = 620L
private const val CIRCLE_SIZE_DP = 58
private const val CIRCLE_RING_WIDTH_DP = 5
private const val CIRCLE_ABOVE_BAR_DP = 3
private const val HIDE_DRAG_THRESHOLD_DP = 40
private const val CAPSULE_HEIGHT_DP = 64
private const val CAPSULE_GAP_ABOVE_BAR_DP = 11

/**
 * Floating circle (with API 31+ goo rise) and capsule overlays positioned strictly above the bar.
 * Never resizes GeckoView and never blocks touches outside its own shape.
 */
@Composable
fun FloatingMediaCircleAndCapsuleOverlay(
    mediaState: BrowserMediaUiState,
    displayState: FloatingMediaState,
    barHeightDp: Int,
    mediaSlotCenterXFraction: Float,
    hapticsEnabled: Boolean,
    hasLongPressAction: Boolean,
    onTapCircle: () -> Unit,
    onLongPressCircle: () -> Unit,
    onHideCircle: () -> Unit,
    onExpandToDeck: () -> Unit,
    onCollapseToCircle: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onStopMedia: () -> Unit,
    thumbnailBitmap: Bitmap? = null,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    val showCircle = displayState == FloatingMediaState.CIRCLE && mediaState.isActive
    val showCapsule = displayState == FloatingMediaState.CAPSULE && mediaState.isActive

    if (!showCircle && !showCapsule) return

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        if (showCircle) {
            FloatingMediaCircle(
                mediaState = mediaState,
                barHeightDp = barHeightDp,
                slotCenterXFraction = mediaSlotCenterXFraction,
                reducedMotion = reducedMotion,
                hapticsEnabled = hapticsEnabled,
                hasLongPressAction = hasLongPressAction,
                thumbnailBitmap = thumbnailBitmap ?: mediaState.artworkBitmap,
                onTap = onTapCircle,
                onLongPress = onLongPressCircle,
                onHide = onHideCircle,
            )
        }

        AnimatedVisibility(
            visible = showCapsule,
            enter = if (reducedMotion) fadeIn(tween(60)) else fadeIn(spring(dampingRatio = 0.78f, stiffness = 420f)),
            exit = if (reducedMotion) fadeOut(tween(60)) else fadeOut(tween(130)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = (barHeightDp + CAPSULE_GAP_ABOVE_BAR_DP).dp),
        ) {
            FloatingMediaCapsule(
                mediaState = mediaState,
                reducedMotion = reducedMotion,
                onExpandToDeck = onExpandToDeck,
                onTogglePlayPause = onTogglePlayPause,
                onSkipPrevious = onSkipPrevious,
                onSkipNext = onSkipNext,
                onCollapseToCircle = onCollapseToCircle,
                onStopMedia = onStopMedia,
            )
        }
    }
}

@Composable
private fun FloatingMediaCircle(
    mediaState: BrowserMediaUiState,
    barHeightDp: Int,
    slotCenterXFraction: Float,
    reducedMotion: Boolean,
    hapticsEnabled: Boolean,
    hasLongPressAction: Boolean,
    thumbnailBitmap: Bitmap? = null,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onHide: () -> Unit,
) {
    val density = LocalDensity.current
    val viewConfig = LocalViewConfiguration.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme
    val hideThresholdPx = with(density) { HIDE_DRAG_THRESHOLD_DP.dp.toPx() }
    val circleDiameterDp = CIRCLE_SIZE_DP.dp
    val totalSizeDp = (CIRCLE_SIZE_DP + CIRCLE_RING_WIDTH_DP * 2).dp
    // Position the outer 68dp ring box so the circle CENTER sits exactly 3dp above the bar top edge.
    val circleBottomOffsetDp = barHeightDp + CIRCLE_ABOVE_BAR_DP - (CIRCLE_SIZE_DP + CIRCLE_RING_WIDTH_DP * 2) / 2f

    // Rise animation from bar edge: spring(230, 0.49)
    val riseProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val dragOffsetY = remember { Animatable(0f) }

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            riseProgress.snapTo(1f)
        } else {
            riseProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.49f, stiffness = 230f),
            )
        }
    }

    val hideActionLabel = stringResource(R.string.media_player_hide_circle_action)
    val circleCd = if (mediaState.title.isNotBlank()) {
        stringResource(R.string.media_player_circle_cd, mediaState.title)
    } else {
        stringResource(R.string.media_player_title)
    }

    // API 31+ goo blur + alpha threshold effect for the rising blob silhouette
    val gooEffect = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val blur = RenderEffect.createBlurEffect(18f, 18f, Shader.TileMode.CLAMP)
            val matrix = ColorMatrix(
                floatArrayOf(
                    1f, 0f, 0f, 0f, 0f,
                    0f, 1f, 0f, 0f, 0f,
                    0f, 0f, 1f, 0f, 0f,
                    0f, 0f, 0f, 18f, -1800f,
                ),
            )
            val threshold = RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(matrix))
            RenderEffect.createChainEffect(threshold, blur).asComposeRenderEffect()
        } else {
            null
        }
    }

    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height((barHeightDp + CIRCLE_ABOVE_BAR_DP + (CIRCLE_SIZE_DP + CIRCLE_RING_WIDTH_DP * 2) / 2 + 18).dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        val maxW = maxWidth
        val rawCenterX = maxW * slotCenterXFraction.coerceIn(0.12f, 0.88f)
        val xOffset = (rawCenterX - totalSizeDp / 2f).coerceIn(0.dp, (maxW - totalSizeDp).coerceAtLeast(0.dp))

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset {
                    val riseShift = with(density) { (28.dp.toPx() * (1f - riseProgress.value)) }
                    IntOffset(
                        x = with(density) { xOffset.roundToPx() },
                        y = (riseShift + dragOffsetY.value - with(density) { circleBottomOffsetDp.dp.toPx() }).roundToInt(),
                    )
                }
                .size(totalSizeDp)
                .graphicsLayer {
                    val scale = (0.45f + 0.55f * riseProgress.value).coerceAtLeast(0.1f)
                    scaleX = scale
                    scaleY = scale
                }
                .semantics(mergeDescendants = true) {
                    contentDescription = circleCd
                    customActions = listOf(
                        CustomAccessibilityAction(label = hideActionLabel) {
                            onHide()
                            true
                        },
                    )
                }
                .pointerInput(hasLongPressAction, hapticsEnabled, hideThresholdPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val touchSlop = viewConfig.touchSlop
                        var totalDx = 0f
                        var totalDy = 0f
                        var draggingDown = false
                        var longPressFired = false
                        val longPressMs = viewConfig.longPressTimeoutMillis

                        val startTime = System.currentTimeMillis()
                        var lastEventTime = startTime
                        var lastDy = 0f

                        while (true) {
                            val event = try {
                                if (!longPressFired && !draggingDown && hasLongPressAction) {
                                    val remaining = (longPressMs - (System.currentTimeMillis() - startTime)).coerceAtLeast(1L)
                                    withTimeout(remaining) { awaitPointerEvent() }
                                } else {
                                    awaitPointerEvent()
                                }
                            } catch (_: TimeoutCancellationException) {
                                if (!draggingDown && hasLongPressAction) {
                                    longPressFired = true
                                    if (hapticsEnabled) {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    onLongPress()
                                }
                                continue
                            }

                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                val velocityApprox = if (System.currentTimeMillis() > lastEventTime) {
                                    lastDy / ((System.currentTimeMillis() - lastEventTime).coerceAtLeast(1L) / 1000f)
                                } else {
                                    0f
                                }
                                if (draggingDown) {
                                    if (dragOffsetY.value >= hideThresholdPx || velocityApprox > 950f) {
                                        scope.launch {
                                            dragOffsetY.animateTo(
                                                targetValue = hideThresholdPx + 60f,
                                                animationSpec = if (reducedMotion) tween(60) else spring(stiffness = 500f, dampingRatio = 0.85f),
                                            )
                                            onHide()
                                        }
                                    } else {
                                        scope.launch {
                                            dragOffsetY.animateTo(
                                                targetValue = 0f,
                                                animationSpec = if (reducedMotion) tween(60) else spring(dampingRatio = 0.6f, stiffness = 360f),
                                            )
                                        }
                                    }
                                } else if (!longPressFired) {
                                    onTap()
                                }
                                break
                            }

                            val delta = change.positionChange()
                            totalDx += delta.x
                            totalDy += delta.y
                            lastDy = delta.y
                            lastEventTime = System.currentTimeMillis()

                            if (!draggingDown && (abs(totalDy) > touchSlop || abs(totalDx) > touchSlop)) {
                                if (totalDy > touchSlop && abs(totalDy) >= abs(totalDx)) {
                                    draggingDown = true
                                }
                            }
                            if (draggingDown) {
                                change.consume()
                                val clamped = totalDy.coerceIn(0f, hideThresholdPx * 2.2f)
                                scope.launch { dragOffsetY.snapTo(clamped) }
                            }
                        }
                    }
                }
                .testTag("floating_media_circle"),
        ) {
            // Optional API 31+ goo layer strictly behind sharp foreground
            if (gooEffect != null && !reducedMotion && riseProgress.value < 0.99f) {
                Box(
                    modifier = Modifier
                        .size(circleDiameterDp)
                        .graphicsLayer { renderEffect = gooEffect }
                        .background(colorScheme.primary, CircleShape),
                )
            }

            // Outer 5dp background cutout ring separating circle from navbar
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(totalSizeDp)
                    .background(colorScheme.background, CircleShape),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(circleDiameterDp)
                        .clip(CircleShape)
                        .background(colorScheme.primary, CircleShape),
                ) {
                    if (thumbnailBitmap != null) {
                        Image(
                            bitmap = thumbnailBitmap.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.36f)),
                        )
                    }

                    // Real progress ring around circle edge
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = 3.dp.toPx()
                        val inset = strokePx / 2f + 2.dp.toPx()
                        val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                        drawArc(
                            color = (if (thumbnailBitmap != null) Color.White else colorScheme.onPrimary).copy(alpha = 0.25f),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokePx),
                        )
                        if (mediaState.progressFraction > 0f) {
                            drawArc(
                                color = if (thumbnailBitmap != null) Color.White else colorScheme.onPrimary,
                                startAngle = -90f,
                                sweepAngle = mediaState.progressFraction * 360f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round),
                            )
                        }
                    }

                    // Decorative equalizer (pauses cleanly when paused or reduced motion)
                    MediaEqualizerBars(
                        isPlaying = mediaState.isPlaying,
                        animationsEnabled = !reducedMotion,
                        color = if (thumbnailBitmap != null) Color.White else colorScheme.onPrimary,
                        modifier = Modifier.size(width = 24.dp, height = 22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingMediaCapsule(
    mediaState: BrowserMediaUiState,
    reducedMotion: Boolean,
    onExpandToDeck: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onCollapseToCircle: () -> Unit,
    onStopMedia: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val displayTitle = mediaState.title.ifBlank { stringResource(R.string.media_player_title) }
    val timeText = BrowserMediaController.formatTimeMs(mediaState.positionMs)

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = colorScheme.primary,
        contentColor = colorScheme.onPrimary,
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .height(CAPSULE_HEIGHT_DP.dp)
            .testTag("floating_media_capsule"),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 12.dp, end = 4.dp),
            ) {
                // Tap artwork/equalizer/title to expand to Deck
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onExpandToDeck)
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                        .testTag("media_capsule_expand_area"),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(colorScheme.onPrimary.copy(alpha = 0.16f)),
                    ) {
                        MediaEqualizerBars(
                            isPlaying = mediaState.isPlaying,
                            animationsEnabled = !reducedMotion,
                            color = colorScheme.onPrimary,
                            modifier = Modifier.size(width = 18.dp, height = 16.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = displayTitle,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = timeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.onPrimary.copy(alpha = 0.8f),
                            maxLines = 1,
                        )
                    }
                }

                IconButton(
                    onClick = onSkipPrevious,
                    enabled = mediaState.canSkipPrevious,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("media_capsule_prev"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = stringResource(R.string.media_player_prev),
                        tint = if (mediaState.canSkipPrevious) colorScheme.onPrimary else colorScheme.onPrimary.copy(alpha = 0.35f),
                        modifier = Modifier.size(22.dp),
                    )
                }

                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("media_capsule_play_pause"),
                ) {
                    Icon(
                        imageVector = if (mediaState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(if (mediaState.isPlaying) R.string.media_player_pause else R.string.media_player_play),
                        tint = colorScheme.onPrimary,
                        modifier = Modifier.size(26.dp),
                    )
                }

                IconButton(
                    onClick = onSkipNext,
                    enabled = mediaState.canSkipNext,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("media_capsule_next"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = stringResource(R.string.media_player_next),
                        tint = if (mediaState.canSkipNext) colorScheme.onPrimary else colorScheme.onPrimary.copy(alpha = 0.35f),
                        modifier = Modifier.size(22.dp),
                    )
                }

                // When paused: becomes close (X) that stops media; otherwise collapses to CIRCLE
                val isPaused = !mediaState.isPlaying
                IconButton(
                    onClick = if (isPaused) onStopMedia else onCollapseToCircle,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("media_capsule_collapse_or_close"),
                ) {
                    Icon(
                        imageVector = if (isPaused) Icons.Rounded.Close else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = stringResource(if (isPaused) R.string.media_player_stop else R.string.media_player_collapse),
                        tint = colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Thin progress line along bottom edge
            Canvas(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .height(3.dp),
            ) {
                val trackH = 2.5.dp.toPx()
                val y = (size.height - trackH) / 2f
                drawRoundRect(
                    color = colorScheme.onPrimary.copy(alpha = 0.24f),
                    topLeft = Offset(0f, y),
                    size = Size(size.width, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
                )
                if (mediaState.progressFraction > 0f) {
                    drawRoundRect(
                        color = colorScheme.onPrimary,
                        topLeft = Offset(0f, y),
                        size = Size(size.width * mediaState.progressFraction, trackH),
                        cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
                    )
                }
            }
        }
    }
}

/**
 * Expanded audio deck panel mounted inside the unified floating navbar container above the button row.
 * Never embeds live video: shows cover art/placeholder, Sound Source chip, title/state,
 * seek bar, controls, and an inline Sound Source list opened from the chip.
 */
@Composable
fun FloatingMediaDeckSection(
    mediaState: BrowserMediaUiState,
    visible: Boolean,
    onCollapseToCapsule: () -> Unit,
    onStopMedia: () -> Unit,
    onOpenFullSheet: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    hasMediaTab: Boolean = false,
    mediaTabHost: String = "",
    thumbnailBitmap: Bitmap? = null,
    onBrowseMediaTab: (() -> Unit)? = null,
    onReturnMediaTab: (() -> Unit)? = null,
    onSelectSoundSourceTab: ((Long) -> Unit)? = null,
    onToggleMuteSource: ((Long) -> Unit)? = null,
    onStopSource: ((Long) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    val colorScheme = MaterialTheme.colorScheme
    var showSoundSources by remember { mutableStateOf(false) }

    LaunchedEffect(visible) {
        if (!visible) showSoundSources = false
    }

    val targetHeight = when {
        !visible -> 0.dp
        showSoundSources -> FLOATING_MEDIA_SOURCES_HEIGHT_DP.dp
        else -> FLOATING_MEDIA_DECK_HEIGHT_DP.dp
    }
    val animatedHeight by animateDpAsState(
        targetValue = targetHeight,
        animationSpec = if (reducedMotion) {
            tween(durationMillis = 0)
        } else {
            tween(durationMillis = 360, easing = MediaDropOvershootEasing)
        },
        label = "media_deck_height",
    )

    BackHandler(enabled = visible) {
        if (showSoundSources) {
            showSoundSources = false
        } else {
            onCollapseToCapsule()
        }
    }

    if (animatedHeight <= 1.dp && !visible) return

    // Spinning disc angle decelerates smoothly when paused
    var discAngle by remember { mutableFloatStateOf(0f) }
    val targetSpeedDegPerSec = if (mediaState.isPlaying && visible && !showSoundSources && !reducedMotion) 48f else 0f
    val discSpeed by animateFloatAsState(
        targetValue = targetSpeedDegPerSec,
        animationSpec = if (reducedMotion) tween(0) else tween(durationMillis = 650),
        label = "disc_speed",
    )
    LaunchedEffect(discSpeed > 0.5f) {
        if (discSpeed <= 0.5f) return@LaunchedEffect
        var lastNs = 0L
        while (discSpeed > 0.5f) {
            withFrameNanos { ns ->
                if (lastNs != 0L) {
                    val dtSec = ((ns - lastNs) / 1_000_000_000f).coerceAtMost(0.1f)
                    discAngle = (discAngle + discSpeed * dtSec) % 360f
                }
                lastNs = ns
            }
        }
    }

    val chipHost = mediaTabHost.ifBlank { mediaState.sourceHost }.ifBlank { stringResource(R.string.media_sound_sources_title) }
    val playStateLabel = when (mediaState.status) {
        MediaPlaybackStatus.PLAYING -> stringResource(R.string.media_state_playing)
        MediaPlaybackStatus.LOADING -> stringResource(R.string.media_state_loading)
        else -> stringResource(R.string.media_state_paused)
    }
    val coverBitmap = mediaState.artworkBitmap ?: thumbnailBitmap

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(animatedHeight)
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(colorScheme.primary)
            .testTag("floating_media_deck"),
    ) {
        if (showSoundSources) {
            SoundSourceListPanel(
                sources = mediaState.soundSources,
                onBack = { showSoundSources = false },
                onSelectSource = { item ->
                    showSoundSources = false
                    if (item.isMediaTab) {
                        onBrowseMediaTab?.invoke()
                    } else {
                        onSelectSoundSourceTab?.invoke(item.tabId)
                    }
                },
                onToggleMute = { tabId -> onToggleMuteSource?.invoke(tabId) },
                onStopSource = { tabId -> onStopSource?.invoke(tabId) },
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Header: Sound Source chip on top left + sheet/close/collapse on right
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val chipCd = stringResource(R.string.media_sound_source_chip_cd)
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colorScheme.onPrimary.copy(alpha = 0.16f),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { showSoundSources = true }
                            .semantics { contentDescription = chipCd }
                            .testTag("media_deck_source_chip"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (mediaState.isPlaying) {
                                            colorScheme.tertiaryContainer
                                        } else {
                                            colorScheme.onPrimary.copy(alpha = 0.55f)
                                        },
                                    ),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = chipHost,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = Icons.Rounded.ArrowDropDown,
                                contentDescription = null,
                                tint = colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    if (!hasMediaTab) {
                        IconButton(
                            onClick = onOpenFullSheet,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("media_deck_open_sheet"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInFull,
                                contentDescription = stringResource(R.string.media_player_open_sheet),
                                tint = colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(
                            onClick = onStopMedia,
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("media_deck_close"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.media_player_stop),
                                tint = colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }

                // Cover disc + title + play state
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(56.dp),
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokePx = 3.dp.toPx()
                            val inset = strokePx / 2f
                            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                            drawArc(
                                color = colorScheme.onPrimary.copy(alpha = 0.25f),
                                startAngle = -90f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokePx),
                            )
                            if (mediaState.progressFraction > 0f) {
                                drawArc(
                                    color = colorScheme.onPrimary,
                                    startAngle = -90f,
                                    sweepAngle = mediaState.progressFraction * 360f,
                                    useCenter = false,
                                    topLeft = Offset(inset, inset),
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                                )
                            }
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(46.dp)
                                .graphicsLayer { rotationZ = discAngle }
                                .clip(CircleShape)
                                .background(colorScheme.onPrimary.copy(alpha = 0.16f))
                                .border(1.dp, colorScheme.onPrimary.copy(alpha = 0.35f), CircleShape),
                        ) {
                            if (coverBitmap != null) {
                                Image(
                                    bitmap = coverBitmap.asImageBitmap(),
                                    contentDescription = mediaState.title.ifBlank { stringResource(R.string.media_player_title) },
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = colorScheme.onPrimary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = mediaState.title.ifBlank { chipHost },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.onPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = playStateLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.onPrimary.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // Seek bar + timestamps
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = BrowserMediaController.formatTimeMs(mediaState.positionMs),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = colorScheme.onPrimary.copy(alpha = 0.85f),
                        modifier = Modifier.width(38.dp),
                    )
                    WaveformSeekBar(
                        progressFraction = mediaState.progressFraction,
                        enabled = mediaState.supportsSeek && mediaState.durationMs > 0L,
                        activeColor = colorScheme.onPrimary,
                        inactiveColor = colorScheme.onPrimary.copy(alpha = 0.30f),
                        onSeekFraction = { frac ->
                            if (mediaState.durationMs > 0L) {
                                onSeekTo((frac * mediaState.durationMs).toLong())
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(26.dp)
                            .padding(horizontal = 4.dp)
                            .testTag("media_deck_waveform"),
                    )
                    Text(
                        text = BrowserMediaController.formatTimeMs(mediaState.durationMs),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = colorScheme.onPrimary.copy(alpha = 0.85f),
                        modifier = Modifier.width(38.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                    )
                }

                // Controls: magnifier (view tab), return to strip, previous, play/pause, next, collapse
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    IconButton(
                        onClick = { onBrowseMediaTab?.invoke() },
                        enabled = hasMediaTab && onBrowseMediaTab != null,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("media_deck_browse"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.media_tab_browse_cd),
                            tint = if (hasMediaTab && onBrowseMediaTab != null) colorScheme.onPrimary else colorScheme.onPrimary.copy(alpha = 0.35f),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    IconButton(
                        onClick = { onReturnMediaTab?.invoke() },
                        enabled = hasMediaTab && onReturnMediaTab != null,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("media_deck_return_tab"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInBrowser,
                            contentDescription = stringResource(R.string.media_tab_return_cd),
                            tint = if (hasMediaTab && onReturnMediaTab != null) colorScheme.onPrimary else colorScheme.onPrimary.copy(alpha = 0.35f),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    IconButton(
                        onClick = onSkipPrevious,
                        enabled = mediaState.canSkipPrevious || mediaState.supportsPrevious,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("media_deck_prev"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = stringResource(R.string.media_player_prev),
                            tint = if (mediaState.canSkipPrevious || mediaState.supportsPrevious) colorScheme.onPrimary else colorScheme.onPrimary.copy(alpha = 0.35f),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(colorScheme.onPrimary)
                            .clickable(onClick = onTogglePlayPause)
                            .testTag("media_deck_play_pause"),
                    ) {
                        Icon(
                            imageVector = if (mediaState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(if (mediaState.isPlaying) R.string.media_player_pause else R.string.media_player_play),
                            tint = colorScheme.primary,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    IconButton(
                        onClick = onSkipNext,
                        enabled = mediaState.canSkipNext || mediaState.supportsNext,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("media_deck_next"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = stringResource(R.string.media_player_next),
                            tint = if (mediaState.canSkipNext || mediaState.supportsNext) colorScheme.onPrimary else colorScheme.onPrimary.copy(alpha = 0.35f),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    IconButton(
                        onClick = onCollapseToCapsule,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("media_deck_collapse"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.media_player_collapse),
                            tint = colorScheme.onPrimary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SoundSourceListPanel(
    sources: List<SoundSourceItem>,
    onBack: () -> Unit,
    onSelectSource: (SoundSourceItem) -> Unit,
    onToggleMute: (Long) -> Unit,
    onStopSource: (Long) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("media_sound_source_list"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("media_sound_sources_back"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.media_sound_sources_back_cd),
                    tint = colorScheme.onPrimary,
                )
            }
            Text(
                text = stringResource(R.string.media_sound_sources_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colorScheme.onPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }

        if (sources.isEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            ) {
                Text(
                    text = stringResource(R.string.media_sound_sources_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onPrimary.copy(alpha = 0.8f),
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                items(sources, key = { it.tabId }) { item ->
                    val badgeText = stringResource(
                        if (item.isMediaTab) R.string.media_sound_source_in_media else R.string.media_sound_source_top_tab,
                    )
                    val muteLabel = stringResource(
                        if (item.isMuted) R.string.media_sound_source_unmute else R.string.media_sound_source_mute,
                    )
                    val stopLabel = stringResource(R.string.media_sound_source_stop)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colorScheme.onPrimary.copy(alpha = 0.14f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectSource(item) }
                            .testTag("media_sound_source_row_${item.tabId}"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (item.isPlaying) {
                                            colorScheme.tertiaryContainer
                                        } else {
                                            colorScheme.onPrimary.copy(alpha = 0.5f)
                                        },
                                    ),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = item.host.ifBlank { badgeText },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colorScheme.onPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = colorScheme.onPrimary.copy(alpha = 0.22f),
                                    ) {
                                        Text(
                                            text = badgeText,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = colorScheme.onPrimary,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = item.title.ifBlank { item.host },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colorScheme.onPrimary.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = { onToggleMute(item.tabId) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("media_sound_source_mute_${item.tabId}"),
                            ) {
                                Icon(
                                    imageVector = if (item.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = muteLabel,
                                    tint = colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = { onStopSource(item.tabId) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("media_sound_source_stop_${item.tabId}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = stopLabel,
                                    tint = colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WaveformSeekBar(
    progressFraction: Float,
    enabled: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    onSeekFraction: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val barCount = 34
    val barHeights = remember {
        List(barCount) { idx ->
            val wave = abs(sin(idx * 0.55f)) * 0.65f + abs(sin(idx * 1.25f)) * 0.25f + 0.16f
            wave.coerceIn(0.2f, 1f)
        }
    }
    var dragFraction by remember { mutableFloatStateOf(-1f) }
    val displayFraction = if (dragFraction >= 0f) dragFraction else progressFraction.coerceIn(0f, 1f)
    val seekCd = stringResource(R.string.media_player_seek_bar_cd)

    Box(
        modifier = modifier
            .semantics {
                contentDescription = seekCd
                progressBarRangeInfo = ProgressBarRangeInfo(displayFraction, 0f..1f)
            }
            .then(
                if (enabled) {
                    Modifier
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                onSeekFraction(frac)
                            }
                        }
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    if (dragFraction >= 0f) {
                                        onSeekFraction(dragFraction)
                                    }
                                    dragFraction = -1f
                                },
                                onDragCancel = { dragFraction = -1f },
                            ) { change, _ ->
                                change.consume()
                                dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            }
                        }
                } else {
                    Modifier
                },
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val totalSpacing = size.width * 0.35f
            val gap = totalSpacing / (barCount - 1)
            val barWidth = (size.width - totalSpacing) / barCount
            val midY = size.height / 2f
            val maxBarH = size.height * 0.85f
            val activeCutoff = displayFraction * size.width

            for (i in 0 until barCount) {
                val x = i * (barWidth + gap)
                val barH = maxBarH * barHeights[i]
                val isPlayed = (x + barWidth / 2f) <= activeCutoff
                drawRoundRect(
                    color = if (isPlayed) activeColor else inactiveColor,
                    topLeft = Offset(x, midY - barH / 2f),
                    size = Size(barWidth, barH),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                )
            }
        }
    }
}

@Composable
private fun MediaEqualizerBars(
    isPlaying: Boolean,
    animationsEnabled: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val shouldAnimate = isPlaying && animationsEnabled
    val infiniteTransition = if (shouldAnimate) {
        rememberInfiniteTransition(label = "media_eq")
    } else {
        null
    }
    val h1 by if (infiniteTransition != null) {
        infiniteTransition.animateFloat(
            initialValue = 0.28f,
            targetValue = 0.96f,
            animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
            label = "eq1",
        )
    } else {
        remember { mutableFloatStateOf(0.45f) }
    }
    val h2 by if (infiniteTransition != null) {
        infiniteTransition.animateFloat(
            initialValue = 0.92f,
            targetValue = 0.24f,
            animationSpec = infiniteRepeatable(tween(340), RepeatMode.Reverse),
            label = "eq2",
        )
    } else {
        remember { mutableFloatStateOf(0.75f) }
    }
    val h3 by if (infiniteTransition != null) {
        infiniteTransition.animateFloat(
            initialValue = 0.42f,
            targetValue = 0.88f,
            animationSpec = infiniteRepeatable(tween(510), RepeatMode.Reverse),
            label = "eq3",
        )
    } else {
        remember { mutableFloatStateOf(0.55f) }
    }

    Canvas(modifier = modifier) {
        val barWidth = size.width / 5f
        val gap = barWidth
        val heights = floatArrayOf(h1, h2, h3)
        for (i in 0..2) {
            val h = size.height * heights[i]
            drawRoundRect(
                color = color,
                topLeft = Offset(i * (barWidth + gap), (size.height - h) / 2f),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}
