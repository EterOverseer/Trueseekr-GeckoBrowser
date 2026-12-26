package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.browser.MediaTabManager
import com.example.browser.UrlUtils
import com.example.data.db.TabEntity
import com.example.ui.design.LocalReducedMotion
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** Approved drop/expand overshoot easing matching youtube-player.html */
val MediaDropOvershootEasing = CubicBezierEasing(0.25f, 1.25f, 0.4f, 1f)

const val MEDIA_DROP_TARGET_SIZE_DP = 64
const val MEDIA_DROP_MAGNET_RADIUS_DP = 95
const val MEDIA_DRAG_CARD_WIDTH_DP = 150
const val MEDIA_DRAG_CARD_HEIGHT_DP = 84
const val MEDIA_DRAG_CARD_NEAR_WIDTH_DP = 104
const val MEDIA_DRAG_CARD_NEAR_HEIGHT_DP = 58
const val MEDIA_DROP_ANIMATION_MS = 420
const val MEDIA_RETURN_ANIMATION_MS = 380

/** Active drag-to-player session state owned by MainActivity. */
data class TabMediaDragState(
    val tab: TabEntity,
    val pointerInWindow: Offset,
    val lastDeltaX: Float = 0f,
    val snapshot: Bitmap? = null,
) {
    val isMovableWeb: Boolean get() = MediaTabManager.isMovableWebUrl(tab.url)
}

/** One-shot flying card animation state for drop-into-circle or return-to-strip. */
sealed interface MediaCardFlightState {
    val flightId: Long

    data class DropIntoTarget(
        val tab: TabEntity,
        val snapshot: Bitmap?,
        val startCenter: Offset,
        val targetCenter: Offset,
        override val flightId: Long = System.nanoTime(),
    ) : MediaCardFlightState

    data class ReturnToStrip(
        val snapshot: Bitmap?,
        val title: String,
        val startRect: Rect,
        val targetCenter: Offset,
        override val flightId: Long = System.nanoTime(),
    ) : MediaCardFlightState
}

/** Checks whether [pointer] lies within [magnetRadiusPx] of [targetBounds] center. */
fun isWithinMediaDropZone(
    pointer: Offset,
    targetBounds: Rect,
    magnetRadiusPx: Float,
): Boolean {
    if (targetBounds == Rect.Zero || targetBounds.width <= 0f) return false
    val center = targetBounds.center
    return hypot(pointer.x - center.x, pointer.y - center.y) <= magnetRadiusPx
}

/**
 * Full-screen overlay rendering:
 * - The rising 64dp circular drop target with rotating dashed ring + Thai hint pill
 * - The tilted snapshot video card following the user's finger
 * - Shake feedback when a non-YouTube tab is dropped on the target
 * - Drop-spin-shrink transition (~420ms) and return-to-strip flight (~380ms)
 */
@Composable
fun MediaTabDragOverlay(
    dragState: TabMediaDragState?,
    flightState: MediaCardFlightState?,
    mediaButtonBoundsInWindow: Rect,
    shakeTriggerKey: Int,
    onFlightFinished: (MediaCardFlightState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val reducedMotion = LocalReducedMotion.current
    val colorScheme = MaterialTheme.colorScheme
    val magnetRadiusPx = with(density) { MEDIA_DROP_MAGNET_RADIUS_DP.dp.toPx() }
    val targetSizeDp = MEDIA_DROP_TARGET_SIZE_DP.dp
    val targetCenter = remember(mediaButtonBoundsInWindow, density) {
        if (mediaButtonBoundsInWindow != Rect.Zero) {
            mediaButtonBoundsInWindow.center
        } else {
            Offset.Zero
        }
    }

    // Horizontal shake animation when a non-YouTube tab hits the drop target
    val shakeAnim = remember { Animatable(0f) }
    LaunchedEffect(shakeTriggerKey) {
        if (shakeTriggerKey > 0 && !reducedMotion) {
            shakeAnim.snapTo(0f)
            shakeAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 360, easing = LinearEasing),
            )
            shakeAnim.snapTo(0f)
        }
    }
    val shakeOffsetPx = if (shakeAnim.value > 0f) {
        sin(shakeAnim.value * Math.PI.toFloat() * 5f) * (1f - shakeAnim.value) * with(density) { 10.dp.toPx() }
    } else {
        0f
    }

    // Show drop target while dragging below strip OR shaking after invalid drop
    val showTarget = (dragState != null || shakeAnim.value > 0f) && targetCenter != Offset.Zero
    val isNearTarget = dragState != null && isWithinMediaDropZone(
        pointer = dragState.pointerInWindow,
        targetBounds = mediaButtonBoundsInWindow,
        magnetRadiusPx = magnetRadiusPx,
    )
    val isInvalidNear = isNearTarget && dragState?.isMovableWeb == false
    val isValidNear = isNearTarget && dragState?.isMovableWeb == true

    // Rotating dashed ring animation
    val infinite = if (showTarget && !reducedMotion) {
        rememberInfiniteTransition(label = "media_drop_ring")
    } else {
        null
    }
    val ringRotation by if (infinite != null) {
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "drop_ring_rot",
        )
    } else {
        remember { mutableStateOf(0f) }
    }
    val ringPulse by if (infinite != null && isValidNear) {
        infinite.animateFloat(
            initialValue = 1f,
            targetValue = 1.14f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 480, easing = MediaDropOvershootEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "drop_ring_pulse",
        )
    } else {
        remember { mutableStateOf(1f) }
    }

    // Flight animation progress (0f -> 1f), keyed on flightId so snapshot updates never restart/cancel it
    val activeFlightId = flightState?.flightId
    val latestFlight by androidx.compose.runtime.rememberUpdatedState(flightState)
    val latestOnFlightFinished by androidx.compose.runtime.rememberUpdatedState(onFlightFinished)
    val flightProgress = remember(activeFlightId) { Animatable(0f) }
    LaunchedEffect(activeFlightId, reducedMotion) {
        val activeFlight = latestFlight ?: return@LaunchedEffect
        com.example.media.MediaEventLog.record(
            "FLIGHT",
            "start id=$activeFlightId type=${activeFlight.javaClass.simpleName} reduced=$reducedMotion",
        )
        if (reducedMotion) {
            flightProgress.snapTo(1f)
            latestOnFlightFinished(latestFlight ?: activeFlight)
        } else {
            val duration = when (activeFlight) {
                is MediaCardFlightState.DropIntoTarget -> MEDIA_DROP_ANIMATION_MS
                is MediaCardFlightState.ReturnToStrip -> MEDIA_RETURN_ANIMATION_MS
            }
            flightProgress.snapTo(0f)
            try {
                flightProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = duration, easing = MediaDropOvershootEasing),
                )
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (err: Throwable) {
                com.example.media.MediaEventLog.record(
                    "FLIGHT",
                    "error id=$activeFlightId err=${err.javaClass.simpleName}",
                )
            }
            com.example.media.MediaEventLog.record("FLIGHT", "finish id=$activeFlightId")
            latestOnFlightFinished(latestFlight ?: activeFlight)
        }
    }

    if (!showTarget && flightState == null) return

    Box(modifier = modifier.fillMaxSize()) {
        // Rising 64dp circular drop target + rotating dashed ring + hint pill
        if (showTarget) {
            val targetColor = when {
                isInvalidNear || shakeAnim.value > 0f -> colorScheme.error
                else -> colorScheme.primary
            }
            val onTargetColor = when {
                isInvalidNear || shakeAnim.value > 0f -> colorScheme.onError
                else -> colorScheme.onPrimary
            }
            val targetRiseDp = with(density) { (targetSizeDp.toPx() * 0.6f).roundToInt() }
            val centerX = targetCenter.x + shakeOffsetPx
            val centerY = targetCenter.y - targetRiseDp

            val hintText = when {
                dragState != null && !dragState.isMovableWeb && (isNearTarget || shakeAnim.value > 0f) ->
                    stringResource(R.string.media_drag_hint_web_only)
                shakeAnim.value > 0f ->
                    stringResource(R.string.media_drag_hint_web_only)
                isValidNear ->
                    stringResource(R.string.media_drag_hint_ready)
                else ->
                    stringResource(R.string.media_drag_hint_default)
            }

            // Hint pill above drop target
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (centerX - with(density) { 120.dp.toPx() }).roundToInt(),
                            y = (centerY - with(density) { 86.dp.toPx() }).roundToInt(),
                        )
                    }
                    .width(240.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isInvalidNear || shakeAnim.value > 0f) {
                        colorScheme.errorContainer
                    } else {
                        colorScheme.surfaceContainerHighest
                    },
                    shadowElevation = 6.dp,
                ) {
                    Text(
                        text = hintText,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isInvalidNear || shakeAnim.value > 0f) {
                            colorScheme.onErrorContainer
                        } else {
                            colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }

            // 64dp circular drop target + rotating dashed ring
            val dropTargetCd = stringResource(R.string.media_tab_drop_target_cd)
            val outerSizeDp = 82.dp
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset {
                        val half = with(density) { outerSizeDp.toPx() / 2f }
                        IntOffset(
                            x = (centerX - half).roundToInt(),
                            y = (centerY - half).roundToInt(),
                        )
                    }
                    .size(outerSizeDp)
                    .graphicsLayer {
                        scaleX = ringPulse
                        scaleY = ringPulse
                    }
                    .semantics { contentDescription = dropTargetCd }
                    .testTag("media_player_drop_target"),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = 2.5.dp.toPx()
                    val dashLen = 8.dp.toPx()
                    val gapLen = 6.dp.toPx()
                    drawCircle(
                        color = targetColor,
                        radius = (size.minDimension - strokePx) / 2f,
                        style = Stroke(
                            width = strokePx,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashLen, gapLen), ringRotation * 0.4f),
                        ),
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(targetSizeDp)
                        .shadow(8.dp, CircleShape)
                        .clip(CircleShape)
                        .background(targetColor),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = onTargetColor,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }

            // Floating tilted snapshot card following finger (150x84dp -> 104x58dp near target)
            if (dragState != null) {
                val cardW by animateDpAsState(
                    targetValue = if (isNearTarget) MEDIA_DRAG_CARD_NEAR_WIDTH_DP.dp else MEDIA_DRAG_CARD_WIDTH_DP.dp,
                    animationSpec = if (reducedMotion) tween(0) else tween(160, easing = MediaDropOvershootEasing),
                    label = "drag_card_w",
                )
                val cardH by animateDpAsState(
                    targetValue = if (isNearTarget) MEDIA_DRAG_CARD_NEAR_HEIGHT_DP.dp else MEDIA_DRAG_CARD_HEIGHT_DP.dp,
                    animationSpec = if (reducedMotion) tween(0) else tween(160, easing = MediaDropOvershootEasing),
                    label = "drag_card_h",
                )
                val targetTilt = if (reducedMotion) 0f else (dragState.lastDeltaX * 0.45f).coerceIn(-9f, 9f)
                val tiltDeg by animateFloatAsState(
                    targetValue = targetTilt,
                    animationSpec = tween(90),
                    label = "drag_card_tilt",
                )
                val pullFactor = if (isValidNear) 0.55f else 0f
                val cardCenterX = dragState.pointerInWindow.x + (centerX - dragState.pointerInWindow.x) * pullFactor
                val cardCenterY = dragState.pointerInWindow.y + (centerY - dragState.pointerInWindow.y) * pullFactor

                MediaSnapshotCard(
                    snapshot = dragState.snapshot,
                    title = dragState.tab.title.ifBlank { UrlUtils.displayHostOrUrl(dragState.tab.url) },
                    isMovableWeb = dragState.isMovableWeb,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (cardCenterX - with(density) { cardW.toPx() / 2f }).roundToInt(),
                                y = (cardCenterY - with(density) { cardH.toPx() / 2f }).roundToInt(),
                            )
                        }
                        .size(width = cardW, height = cardH)
                        .graphicsLayer {
                            rotationZ = tiltDeg
                            shadowElevation = with(density) { 10.dp.toPx() }
                            shape = RoundedCornerShape(12.dp)
                            clip = true
                        }
                        .testTag("media_drag_snapshot_card"),
                )
            }
        }

        // One-shot drop-spin-shrink or return-to-strip flight card
        if (flightState != null && !reducedMotion) {
            val p = flightProgress.value.coerceIn(0f, 1.2f)
            val clamped = p.coerceIn(0f, 1f)
            when (flightState) {
                is MediaCardFlightState.DropIntoTarget -> {
                    val curX = flightState.startCenter.x + (flightState.targetCenter.x - flightState.startCenter.x) * clamped
                    val curY = flightState.startCenter.y + (flightState.targetCenter.y - flightState.startCenter.y) * clamped
                    val scale = (1f - 0.8f * clamped).coerceAtLeast(0.15f)
                    val spinDeg = clamped * 360f
                    val alpha = (1f - clamped * 0.4f).coerceIn(0f, 1f)

                    MediaSnapshotCard(
                        snapshot = flightState.snapshot,
                        title = flightState.tab.title.ifBlank { UrlUtils.displayHostOrUrl(flightState.tab.url) },
                        isMovableWeb = true,
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    x = (curX - with(density) { MEDIA_DRAG_CARD_NEAR_WIDTH_DP.dp.toPx() / 2f }).roundToInt(),
                                    y = (curY - with(density) { MEDIA_DRAG_CARD_NEAR_HEIGHT_DP.dp.toPx() / 2f }).roundToInt(),
                                )
                            }
                            .size(width = MEDIA_DRAG_CARD_NEAR_WIDTH_DP.dp, height = MEDIA_DRAG_CARD_NEAR_HEIGHT_DP.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                rotationZ = spinDeg
                                this.alpha = alpha
                                shape = RoundedCornerShape(12.dp)
                                clip = true
                            },
                    )
                }

                is MediaCardFlightState.ReturnToStrip -> {
                    val startCenter = flightState.startRect.center
                    val startW = flightState.startRect.width.takeIf { it > 0f } ?: with(density) { 180.dp.toPx() }
                    val startH = flightState.startRect.height.takeIf { it > 0f } ?: with(density) { 101.dp.toPx() }
                    val curX = startCenter.x + (flightState.targetCenter.x - startCenter.x) * clamped
                    val curY = startCenter.y + (flightState.targetCenter.y - startCenter.y) * clamped
                    val scale = (1f - 0.65f * clamped).coerceAtLeast(0.25f)
                    val alpha = (1f - clamped * 0.35f).coerceIn(0f, 1f)

                    MediaSnapshotCard(
                        snapshot = flightState.snapshot,
                        title = flightState.title,
                        isMovableWeb = true,
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    x = (curX - startW / 2f).roundToInt(),
                                    y = (curY - startH / 2f).roundToInt(),
                                )
                            }
                            .size(
                                width = with(density) { startW.toDp() },
                                height = with(density) { startH.toDp() },
                            )
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                this.alpha = alpha
                                shape = RoundedCornerShape(12.dp)
                                clip = true
                            },
                    )
                }
            }
        }
    }
}

@Composable
fun MediaSnapshotCard(
    snapshot: Bitmap?,
    title: String,
    isMovableWeb: Boolean,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .background(
                if (snapshot != null) Color.Black else colorScheme.surfaceContainerHighest,
            )
            .border(
                width = 1.5.dp,
                color = if (isMovableWeb) colorScheme.primary.copy(alpha = 0.85f) else colorScheme.outline,
                shape = RoundedCornerShape(12.dp),
            ),
    ) {
        if (snapshot != null) {
            Image(
                bitmap = snapshot.asImageBitmap(),
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                colorScheme.primaryContainer,
                                colorScheme.surfaceContainerHigh,
                            ),
                        ),
                    ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))),
                )
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

const val MEDIA_VIEW_FRAME_MARGIN_DP = 8
const val MEDIA_VIEW_FRAME_BORDER_DP = 3
const val MEDIA_VIEW_FRAME_RADIUS_DP = 24
const val MEDIA_VIEW_FRAME_HEADER_HEIGHT_DP = 36
const val MEDIA_VIEW_FRAME_SIDE_INSET_DP = MEDIA_VIEW_FRAME_MARGIN_DP + MEDIA_VIEW_FRAME_BORDER_DP
const val MEDIA_VIEW_FRAME_TOP_INSET_DP =
    MEDIA_VIEW_FRAME_MARGIN_DP + MEDIA_VIEW_FRAME_BORDER_DP + MEDIA_VIEW_FRAME_HEADER_HEIGHT_DP
const val MEDIA_VIEW_FRAME_BOTTOM_INSET_DP = MEDIA_VIEW_FRAME_MARGIN_DP + MEDIA_VIEW_FRAME_BORDER_DP
const val MEDIA_VIEW_RETURN_BUTTON_HEIGHT_DP = 52
private const val MEDIA_VIEW_SWIPE_DISMISS_THRESHOLD_DP = MEDIA_SWIPE_THRESHOLD_DP

/**
 * Lightweight popup frame rendered ON TOP of the stable WebContentViewport box when
 * viewing the hidden media tab. Animates the frame overlay itself (never scaling or
 * clipping the SurfaceView-backed GeckoView) and masks outer corners with the theme
 * background color to prevent black corners or flashes.
 */
@Composable
fun MediaTabPopupFrameOverlay(
    visible: Boolean,
    host: String,
    onSwipeDownToPlayer: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme
    val progress = remember { Animatable(if (visible) 1f else 0f) }
    val headerDragOffsetY = remember { Animatable(0f) }
    val swipeThresholdPx = with(density) { MEDIA_VIEW_SWIPE_DISMISS_THRESHOLD_DP.dp.toPx() }
    val latestOnSwipeDown by androidx.compose.runtime.rememberUpdatedState(onSwipeDownToPlayer)

    LaunchedEffect(visible, reducedMotion) {
        if (!visible) {
            headerDragOffsetY.snapTo(0f)
        }
        val target = if (visible) 1f else 0f
        if (reducedMotion) {
            progress.animateTo(
                targetValue = target,
                animationSpec = tween(durationMillis = if (visible) 160 else 130),
            )
        } else {
            progress.animateTo(
                targetValue = target,
                animationSpec = spring(
                    dampingRatio = if (visible) 0.78f else 0.92f,
                    stiffness = if (visible) 340f else 420f,
                ),
            )
        }
    }

    val currentProgress = progress.value
    if (!visible && currentProgress <= 0.01f) return

    val riseDistancePx = with(density) { 120.dp.toPx() }
    val clampedAlpha = currentProgress.coerceIn(0f, 1f)
    val headerText = if (host.isNotBlank()) {
        stringResource(R.string.media_view_frame_header, host)
    } else {
        stringResource(R.string.media_view_frame_header_no_host)
    }
    val swipeDownLabel = stringResource(R.string.media_view_header_swipe_down)
    val collapseActionLabel = stringResource(R.string.media_action_collapse)

    val backgroundColor = colorScheme.background
    val primaryColor = colorScheme.primary
    val onPrimaryColor = colorScheme.onPrimary

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = clampedAlpha
                translationY = if (reducedMotion) {
                    0f
                } else {
                    (1f - currentProgress) * riseDistancePx + headerDragOffsetY.value
                }
            }
            .testTag("media_tab_popup_frame"),
    ) {
        // Outer mask + soft primary glow + crisp 3dp primary rounded border.
        // Only apply the EvenOdd background cutout while actively viewing the media tab
        // so the normal tab underneath stays unobstructed during the exit glide.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val marginPx = MEDIA_VIEW_FRAME_MARGIN_DP.dp.toPx()
            val borderPx = MEDIA_VIEW_FRAME_BORDER_DP.dp.toPx()
            val radiusPx = MEDIA_VIEW_FRAME_RADIUS_DP.dp.toPx()
            val frameWidth = (size.width - marginPx * 2f).coerceAtLeast(0f)
            val frameHeight = (size.height - marginPx * 2f).coerceAtLeast(0f)
            if (frameWidth <= 0f || frameHeight <= 0f) return@Canvas

            val innerRect = RoundRect(
                left = marginPx,
                top = marginPx,
                right = size.width - marginPx,
                bottom = size.height - marginPx,
                cornerRadius = CornerRadius(radiusPx, radiusPx),
            )

            if (visible) {
                val maskPath = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(0f, 0f, size.width, size.height))
                    addRoundRect(innerRect)
                }
                drawPath(path = maskPath, color = backgroundColor)
            }

            val innerPath = Path().apply { addRoundRect(innerRect) }

            // Soft primary glow strictly outside the frame perimeter in the 8dp margin
            clipPath(path = innerPath, clipOp = ClipOp.Difference) {
                val glowStrokeWidths = floatArrayOf(12.dp.toPx(), 7.dp.toPx(), 3.dp.toPx())
                val glowAlphas = floatArrayOf(0.08f, 0.14f, 0.22f)
                for (i in glowStrokeWidths.indices) {
                    drawRoundRect(
                        color = primaryColor.copy(alpha = glowAlphas[i]),
                        topLeft = Offset(marginPx, marginPx),
                        size = Size(frameWidth, frameHeight),
                        cornerRadius = CornerRadius(radiusPx, radiusPx),
                        style = Stroke(width = glowStrokeWidths[i]),
                    )
                }
            }

            // Crisp 3dp primary border centered along the frame perimeter
            val halfBorder = borderPx / 2f
            val borderRadius = (radiusPx - halfBorder).coerceAtLeast(0f)
            drawRoundRect(
                color = primaryColor,
                topLeft = Offset(marginPx + halfBorder, marginPx + halfBorder),
                size = Size(
                    (frameWidth - borderPx).coerceAtLeast(0f),
                    (frameHeight - borderPx).coerceAtLeast(0f),
                ),
                cornerRadius = CornerRadius(borderRadius, borderRadius),
                style = Stroke(width = borderPx),
            )
        }

        // Solid primary header inside the top of the frame.
        // Vertical swipe-down is attached strictly to this header (never over web content).
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(
                    start = MEDIA_VIEW_FRAME_MARGIN_DP.dp,
                    end = MEDIA_VIEW_FRAME_MARGIN_DP.dp,
                    top = MEDIA_VIEW_FRAME_MARGIN_DP.dp,
                )
                .height((MEDIA_VIEW_FRAME_HEADER_HEIGHT_DP + MEDIA_VIEW_FRAME_BORDER_DP).dp)
                .clip(
                    RoundedCornerShape(
                        topStart = MEDIA_VIEW_FRAME_RADIUS_DP.dp,
                        topEnd = MEDIA_VIEW_FRAME_RADIUS_DP.dp,
                    ),
                )
                .background(primaryColor)
                .semantics {
                    val cb = latestOnSwipeDown
                    if (cb != null) {
                        customActions = listOf(
                            CustomAccessibilityAction(label = collapseActionLabel) {
                                cb()
                                true
                            },
                        )
                    }
                }
                .then(
                    if (onSwipeDownToPlayer != null) {
                        Modifier.pointerInput(swipeThresholdPx, reducedMotion) {
                            var totalDrag = 0f
                            var lastDy = 0f
                            var lastTime = 0L
                            detectVerticalDragGestures(
                                onDragStart = {
                                    totalDrag = 0f
                                    lastDy = 0f
                                    lastTime = System.currentTimeMillis()
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    totalDrag = (totalDrag + dragAmount).coerceAtLeast(0f)
                                    lastDy = dragAmount
                                    lastTime = System.currentTimeMillis()
                                    if (!reducedMotion) {
                                        scope.launch {
                                            headerDragOffsetY.snapTo(totalDrag.coerceAtMost(swipeThresholdPx * 2.5f))
                                        }
                                    }
                                },
                                onDragEnd = {
                                    val dtSec = (System.currentTimeMillis() - lastTime).coerceAtLeast(1L) / 1000f
                                    val velocity = lastDy / dtSec
                                    if (totalDrag >= swipeThresholdPx || velocity > MEDIA_SWIPE_FLING_VELOCITY_PX) {
                                        latestOnSwipeDown?.invoke()
                                    } else if (!reducedMotion) {
                                        scope.launch {
                                            headerDragOffsetY.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(dampingRatio = 0.72f, stiffness = 400f),
                                            )
                                        }
                                    }
                                    totalDrag = 0f
                                },
                                onDragCancel = {
                                    totalDrag = 0f
                                    if (!reducedMotion) {
                                        scope.launch {
                                            headerDragOffsetY.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(dampingRatio = 0.72f, stiffness = 400f),
                                            )
                                        }
                                    }
                                },
                            )
                        }
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = 16.dp)
                .testTag("media_tab_popup_frame_header"),
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = onPrimaryColor,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = headerText,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = onPrimaryColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (onSwipeDownToPlayer != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.testTag("media_tab_popup_frame_header_swipe_hint"),
                ) {
                    Text(
                        text = swipeDownLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = onPrimaryColor.copy(alpha = 0.9f),
                        maxLines = 1,
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = onPrimaryColor.copy(alpha = 0.9f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

/**
 * Prominent rounded return button placed strictly BETWEEN the media tab frame and the
 * bottom navbar (never overlapping the web page). Supports tap and swipe-down to leave
 * the media tab view, with animated equalizer bars while playing and a gentle 2s glow
 * pulse when motion is enabled.
 */
@Composable
fun MediaTabReturnButton(
    visible: Boolean,
    isPlaying: Boolean,
    onReturnToMediaMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val colorScheme = MaterialTheme.colorScheme
    val viewConfig = LocalViewConfiguration.current
    val buttonCd = stringResource(R.string.media_view_return_button_cd)
    val label = stringResource(R.string.media_view_return_button)
    val collapseActionLabel = stringResource(R.string.media_action_collapse)
    val latestOnReturn by androidx.compose.runtime.rememberUpdatedState(onReturnToMediaMode)

    val swipeThresholdPx = with(density) { MEDIA_VIEW_SWIPE_DISMISS_THRESHOLD_DP.dp.toPx() }
    val dragOffsetY = remember { Animatable(0f) }

    LaunchedEffect(visible) {
        if (!visible) dragOffsetY.snapTo(0f)
    }

    AnimatedVisibility(
        visible = visible,
        enter = if (reducedMotion) {
            fadeIn(tween(durationMillis = 150))
        } else {
            slideInVertically(
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 320f),
                initialOffsetY = { it / 2 },
            ) + fadeIn(tween(durationMillis = 180))
        },
        exit = if (reducedMotion) {
            fadeOut(tween(durationMillis = 120))
        } else {
            slideOutVertically(
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
                targetOffsetY = { it / 2 },
            ) + fadeOut(tween(durationMillis = 150))
        },
        modifier = modifier,
    ) {
        val pulseAlpha = if (!reducedMotion) {
            val infiniteTransition = rememberInfiniteTransition(label = "media_return_pulse")
            val animated by infiniteTransition.animateFloat(
                initialValue = 0.14f,
                targetValue = 0.34f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1000, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "media_return_pulse_alpha",
            )
            animated
        } else {
            0.14f
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 2.dp, bottom = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            // Gentle 2-second glow pulse ring behind the pill (disabled for reduced motion)
            if (!reducedMotion) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(MEDIA_VIEW_RETURN_BUTTON_HEIGHT_DP.dp)
                        .graphicsLayer { translationY = dragOffsetY.value }
                        .shadow(
                            elevation = 10.dp,
                            shape = CircleShape,
                            ambientColor = colorScheme.primary.copy(alpha = pulseAlpha),
                            spotColor = colorScheme.primary.copy(alpha = pulseAlpha),
                        )
                        .border(
                            width = 2.dp,
                            color = colorScheme.primary.copy(alpha = pulseAlpha),
                            shape = CircleShape,
                        ),
                )
            }

            Surface(
                shape = CircleShape,
                color = colorScheme.primary,
                contentColor = colorScheme.onPrimary,
                shadowElevation = if (reducedMotion) 2.dp else 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(MEDIA_VIEW_RETURN_BUTTON_HEIGHT_DP.dp)
                    .graphicsLayer { translationY = if (reducedMotion) 0f else dragOffsetY.value }
                    .clip(CircleShape)
                    .semantics {
                        role = Role.Button
                        contentDescription = buttonCd
                        onClick(label = label) {
                            latestOnReturn()
                            true
                        }
                        customActions = listOf(
                            CustomAccessibilityAction(label = collapseActionLabel) {
                                latestOnReturn()
                                true
                            },
                        )
                    }
                    .pointerInput(swipeThresholdPx, reducedMotion) {
                        val touchSlop = viewConfig.touchSlop
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var totalDx = 0f
                            var totalDy = 0f
                            var draggingDown = false
                            var movedOut = false
                            var lastDy = 0f
                            var lastTime = System.currentTimeMillis()
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    if (draggingDown) {
                                        val dtSec = (System.currentTimeMillis() - lastTime).coerceAtLeast(1L) / 1000f
                                        val velocity = lastDy / dtSec
                                        if (totalDy >= swipeThresholdPx || velocity > MEDIA_SWIPE_FLING_VELOCITY_PX) {
                                            latestOnReturn()
                                        } else if (!reducedMotion) {
                                            scope.launch {
                                                dragOffsetY.animateTo(
                                                    targetValue = 0f,
                                                    animationSpec = spring(dampingRatio = 0.7f, stiffness = 420f),
                                                )
                                            }
                                        }
                                    } else if (!movedOut) {
                                        latestOnReturn()
                                    }
                                    break
                                }
                                val delta = change.positionChange()
                                totalDx += delta.x
                                totalDy += delta.y
                                lastDy = delta.y
                                lastTime = System.currentTimeMillis()
                                if (!draggingDown && (abs(totalDx) > touchSlop || abs(totalDy) > touchSlop)) {
                                    if (totalDy > touchSlop && abs(totalDy) >= abs(totalDx)) {
                                        draggingDown = true
                                    } else {
                                        movedOut = true
                                    }
                                }
                                if (draggingDown) {
                                    change.consume()
                                    if (!reducedMotion) {
                                        val clamped = totalDy.coerceIn(0f, swipeThresholdPx * 2f)
                                        scope.launch { dragOffsetY.snapTo(clamped) }
                                    }
                                }
                            }
                        }
                    }
                    .testTag("media_tab_return_button"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp),
                ) {
                    MediaEqualizerBars(
                        isPlaying = isPlaying,
                        color = colorScheme.onPrimary,
                        reducedMotion = reducedMotion,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colorScheme.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaEqualizerBars(
    isPlaying: Boolean,
    color: Color,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val barFractions: List<Float> = if (isPlaying && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "media_return_eq")
        val b1 by transition.animateFloat(
            initialValue = 0.32f,
            targetValue = 0.95f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "eq_bar_1",
        )
        val b2 by transition.animateFloat(
            initialValue = 0.92f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 360, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "eq_bar_2",
        )
        val b3 by transition.animateFloat(
            initialValue = 0.48f,
            targetValue = 0.98f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "eq_bar_3",
        )
        listOf(b1, b2, b3)
    } else {
        listOf(0.42f, 0.72f, 0.50f)
    }

    Row(
        modifier = modifier
            .height(16.dp)
            .testTag("media_tab_return_equalizer"),
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        barFractions.forEach { fraction ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height((16f * fraction.coerceIn(0.25f, 1f)).dp)
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}


