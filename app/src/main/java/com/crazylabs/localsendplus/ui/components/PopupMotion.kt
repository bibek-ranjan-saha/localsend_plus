package com.crazylabs.localsendplus.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.crazylabs.localsendplus.ui.theme.MotionTokens
import com.crazylabs.localsendplus.ui.theme.AppTheme

private val popupEnter: EnterTransition
    @Composable get() = fadeIn(tween(MotionTokens.PopupDurationMs, easing = FastOutSlowInEasing)) +
        scaleIn(
            initialScale = MotionTokens.PopupScale,
            animationSpec = tween(MotionTokens.PopupDurationMs, easing = FastOutSlowInEasing),
        )

private val popupExit: ExitTransition
    @Composable get() = fadeOut(tween(MotionTokens.PopupDurationMs, easing = FastOutSlowInEasing)) +
        scaleOut(
            targetScale = MotionTokens.PopupScale,
            animationSpec = tween(MotionTokens.PopupDurationMs, easing = FastOutSlowInEasing),
        )

/** Dialog lifecycle that keeps the window alive until its reverse animation ends. */
@Composable
fun AnimatedPopupDialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    val transition = remember { MutableTransitionState(false) }
    LaunchedEffect(visible) { transition.targetState = visible }

    if (transition.currentState || transition.targetState) {
        Dialog(onDismissRequest = onDismissRequest) {
            val simpleUi = AppTheme.simpleUi
            AnimatedVisibility(
                visibleState = transition,
                enter = if (simpleUi) EnterTransition.None else popupEnter,
                exit = if (simpleUi) ExitTransition.None else popupExit,
            ) {
                content()
            }
        }
    }
}

/** Same motion for custom scrim overlays that aren't platform Dialog windows. */
@Composable
fun PopupMotion(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val simpleUi = AppTheme.simpleUi
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = if (simpleUi) EnterTransition.None else popupEnter,
        exit = if (simpleUi) ExitTransition.None else popupExit,
    ) {
        content()
    }
}

/**
 * A full-screen dialog that fades its whole surface in and out.
 *
 * Celebration content needs the entire display for confetti, while the card
 * itself still uses [PopupMotion] for the familiar scale. Keeping this separate
 * from [AnimatedPopupDialog] avoids scaling the confetti field and clipping it
 * at the screen edges.
 */
@Composable
fun AnimatedFullscreenPopupDialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable () -> Unit,
) {
    val transition = remember { MutableTransitionState(false) }
    LaunchedEffect(visible) { transition.targetState = visible }

    if (transition.currentState || transition.targetState) {
        Dialog(
            onDismissRequest = onDismissRequest,
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            val simpleUi = AppTheme.simpleUi
            AnimatedVisibility(
                visibleState = transition,
                enter = if (simpleUi) EnterTransition.None else fadeIn(
                    tween(MotionTokens.PopupDurationMs, easing = FastOutSlowInEasing),
                ),
                exit = if (simpleUi) ExitTransition.None else fadeOut(
                    tween(MotionTokens.PopupDurationMs, easing = FastOutSlowInEasing),
                ),
            ) {
                Box(Modifier.fillMaxSize()) {
                    content()
                }
            }
        }
    }
}

const val POPUP_EXIT_DURATION_MS = MotionTokens.PopupDurationMs
