package com.example.ui.components

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.browser.UrlUtils
import com.example.browser.engine.BrowserEngineSession
import com.example.data.db.TabEntity
import com.example.ui.design.LocalReducedMotion
import org.mozilla.geckoview.GeckoView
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
    val isYouTube: Boolean get() = UrlUtils.isYouTubeUrl(tab.url)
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
    val isInvalidNear = isNearTarget && dragState?.isYouTube == false
    val isValidNear = isNearTarget && dragState?.isYouTube == true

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
                dragState != null && !dragState.isYouTube && (isNearTarget || shakeAnim.value > 0f) ->
                    stringResource(R.string.media_drag_hint_youtube_only)
                shakeAnim.value > 0f ->
                    stringResource(R.string.media_drag_hint_youtube_only)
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
                    isYouTube = dragState.isYouTube,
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
                        isYouTube = true,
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
                        isYouTube = true,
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
    isYouTube: Boolean,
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
                color = if (isYouTube) colorScheme.primary.copy(alpha = 0.85f) else colorScheme.outline,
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

/**
 * Live TextureView-backed GeckoView hosting the media tab's exact existing GeckoSession.
 * Uses [GeckoView.BACKEND_TEXTURE_VIEW] so it can be clipped and animated smoothly.
 * Detaches only the exact [GeckoView] instance owned by this composable so a disposed
 * view never releases a newer view attached to the same session.
 */
@Composable
fun MediaTabGeckoPlayerView(
    session: BrowserEngineSession,
    snapshotFallback: Bitmap?,
    showSnapshotOnly: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val attachedViewRef = remember(session) { mutableStateOf<GeckoView?>(null) }

    Box(
        modifier = modifier
            .background(Color.Black),
    ) {
        if (showSnapshotOnly && snapshotFallback != null) {
            Image(
                bitmap = snapshotFallback.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            AndroidView(
                factory = { ctx ->
                    GeckoView(ctx).apply {
                        setViewBackend(GeckoView.BACKEND_TEXTURE_VIEW)
                        attachedViewRef.value = this
                        session.attachToPlayerView(this)
                    }
                },
                update = { geckoView ->
                    attachedViewRef.value = geckoView
                    session.attachToPlayerView(geckoView)
                },
                onRelease = { geckoView ->
                    if (attachedViewRef.value === geckoView) {
                        attachedViewRef.value = null
                    }
                    session.detachFromView(geckoView)
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    DisposableEffect(session, showSnapshotOnly) {
        onDispose {
            if (!showSnapshotOnly) {
                val ownedView = attachedViewRef.value
                attachedViewRef.value = null
                if (ownedView != null) {
                    session.detachFromView(ownedView)
                }
            }
        }
    }
}

/**
 * UI state for the separate temporary YouTube browse session.
 */
data class MediaBrowseUiState(
    val isLoading: Boolean = true,
    val hasLoadedFirstPaint: Boolean = false,
    val errorMessage: String? = null,
    val canGoBack: Boolean = false,
    val url: String = YOUTUBE_BROWSE_HOME_URL,
) {
    companion object {
        const val YOUTUBE_BROWSE_HOME_URL = "https://m.youtube.com/"
    }
}

/**
 * Full-height YouTube browse overlay positioned between the status bar and navbar.
 * Hosts a separate temporary [GeckoSession] while the media session keeps playing uninterrupted.
 */
@Composable
fun MediaTabBrowseOverlay(
    session: BrowserEngineSession,
    browseState: MediaBrowseUiState,
    currentMediaTitle: String,
    isPlaying: Boolean,
    supportsPrevious: Boolean,
    supportsNext: Boolean,
    onBackToMedia: () -> Unit,
    onRetry: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val canNavigateBack = browseState.canGoBack || session.canGoBack

    BackHandler(enabled = true) {
        if (canNavigateBack) {
            session.goBack()
        } else {
            onBackToMedia()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colorScheme.surface)
            .testTag("media_tab_browse_overlay"),
    ) {
        Surface(
            color = colorScheme.surfaceContainerHigh,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 8.dp),
            ) {
                TextButton(
                    onClick = onBackToMedia,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("media_tab_browse_done_button"),
                ) {
                    Text(
                        text = stringResource(R.string.media_browse_back_to_media),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.media_browse_title_youtube),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(colorScheme.background),
        ) {
            MediaTabGeckoPlayerView(
                session = session,
                snapshotFallback = null,
                showSnapshotOnly = false,
                modifier = Modifier.fillMaxSize(),
            )

            if (browseState.errorMessage != null) {
                Surface(
                    color = colorScheme.background,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("media_browse_error_state"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudOff,
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(44.dp),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.media_browse_error_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = colorScheme.onBackground,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = browseState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = onRetry,
                            modifier = Modifier.testTag("media_browse_retry_button"),
                        ) {
                            Text(text = stringResource(R.string.media_browse_retry))
                        }
                    }
                }
            } else if (!browseState.hasLoadedFirstPaint) {
                Surface(
                    color = colorScheme.background,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("media_browse_loading_state"),
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(
                            color = colorScheme.primary,
                            modifier = Modifier.size(36.dp),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.media_browse_loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Mini playback bar keeping the background media tab controllable while browsing YouTube
        Surface(
            color = colorScheme.surfaceContainerHigh,
            tonalElevation = 3.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("media_browse_mini_bar"),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(start = 14.dp, end = 4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = currentMediaTitle.ifBlank { stringResource(R.string.media_browse_title_youtube) },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onSkipPrevious,
                    enabled = supportsPrevious,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("media_browse_prev_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = stringResource(R.string.media_player_prev),
                    )
                }
                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("media_browse_play_pause_button"),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(
                            if (isPlaying) R.string.media_player_pause else R.string.media_player_play,
                        ),
                    )
                }
                IconButton(
                    onClick = onSkipNext,
                    enabled = supportsNext,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("media_browse_next_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = stringResource(R.string.media_player_next),
                    )
                }
            }
        }
    }
}
