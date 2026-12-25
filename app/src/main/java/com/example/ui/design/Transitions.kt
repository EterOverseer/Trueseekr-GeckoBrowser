package com.example.ui.design

import androidx.compose.animation.AnimatedVisibility as MaterialAnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkOut
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * App-wide visibility transition that respects the reduced-motion preference.
 * Existing enter/exit animations are preserved unless reduced motion is enabled.
 */
@Composable
fun TsAnimatedVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    enter: EnterTransition = fadeIn() + expandIn(),
    exit: ExitTransition = fadeOut() + shrinkOut(),
    label: String = "TsAnimatedVisibility",
    content: @Composable AnimatedVisibilityScope.() -> Unit,
) {
    val reducedMotion = LocalReducedMotion.current
    MaterialAnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (reducedMotion) EnterTransition.None else enter,
        exit = if (reducedMotion) ExitTransition.None else exit,
        label = label,
        content = content,
    )
}

@Composable
fun TsAnimatedVisibility(
    visibleState: MutableTransitionState<Boolean>,
    modifier: Modifier = Modifier,
    enter: EnterTransition = fadeIn() + expandIn(),
    exit: ExitTransition = fadeOut() + shrinkOut(),
    label: String = "TsAnimatedVisibility",
    content: @Composable AnimatedVisibilityScope.() -> Unit,
) {
    val reducedMotion = LocalReducedMotion.current
    MaterialAnimatedVisibility(
        visibleState = visibleState,
        modifier = modifier,
        enter = if (reducedMotion) EnterTransition.None else enter,
        exit = if (reducedMotion) ExitTransition.None else exit,
        label = label,
        content = content,
    )
}
