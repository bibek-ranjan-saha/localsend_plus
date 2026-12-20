package com.crazylabs.localsendplus.ui.components

import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.MotionTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

private const val SIMPLE_POPUP_DURATION_MS = 120

internal fun popupDuration(simpleUi: Boolean) =
    if (simpleUi) SIMPLE_POPUP_DURATION_MS else MotionTokens.PopupDurationMs

private fun popupEnter(simpleUi: Boolean): EnterTransition {
    val fade = fadeIn(tween(popupDuration(simpleUi), easing = LinearEasing))
    return if (simpleUi) fade else fade + scaleIn(
        animationSpec = tween(MotionTokens.PopupDurationMs, easing = FastOutSlowInEasing),
        initialScale = MotionTokens.PopupScale,
    )
}

private fun popupExit(simpleUi: Boolean): ExitTransition {
    val fade = fadeOut(tween(popupDuration(simpleUi), easing = LinearEasing))
    return if (simpleUi) fade else fade + scaleOut(
        animationSpec = tween(MotionTokens.PopupDurationMs, easing = FastOutSlowInEasing),
        targetScale = MotionTokens.PopupScale,
    )
}

@Composable
fun RequestInitialFocus(target: FocusRequester?, key: Any? = Unit, onFocused: () -> Unit = {}) {
    if (target == null) return
    val windowInfo = LocalWindowInfo.current
    val focusedCallback by rememberUpdatedState(onFocused)
    val controlsAllowed by rememberUpdatedState(LocalControlsFocusable.current)
    LaunchedEffect(target, key) {
        repeat(16) {
            snapshotFlow { windowInfo.isWindowFocused && controlsAllowed }.first { it }
            if (runCatching { target.requestFocus() }.getOrDefault(false)) {
                focusedCallback()
                return@LaunchedEffect
            }
            withFrameNanos { }
        }
    }
}

@Composable
fun AnimatedPopupDialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    initialFocus: FocusRequester? = null,
    dismissOnBackPress: Boolean = true,
    content: @Composable () -> Unit,
) {
    val transition = remember { MutableTransitionState(false) }
    LaunchedEffect(visible) { transition.targetState = visible }

    val simpleUi = AppTheme.simpleUi
    if (transition.currentState || transition.targetState || !transition.isIdle) {
        val scrimAlpha by animateFloatAsState(
            if (transition.targetState) DEFAULT_SCRIM_ALPHA else 0f,
            animationSpec = tween(popupDuration(simpleUi), easing = LinearEasing),
            label = "animPopupScrim",
        )
        Dialog(
            onDismissRequest = onDismissRequest,
            properties = DialogProperties(
                dismissOnBackPress = dismissOnBackPress,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            ClearDialogPlatformDim()
            CompositionLocalProvider(LocalControlsFocusable provides true) {
                FocusRingHost {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .focusGroup()
                            .background(Color.Black.copy(alpha = scrimAlpha)),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedVisibility(
                            visibleState = transition,
                            enter = popupEnter(simpleUi),
                            exit = popupExit(simpleUi),
                        ) {
                            if (transition.targetState) RequestInitialFocus(initialFocus)
                            content()
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ModalOverlayDialog(
    onDismiss: () -> Unit,
    initialFocus: FocusRequester? = null,
    scrimTargetAlpha: Float = DEFAULT_SCRIM_ALPHA,
    dismissOnScrimTap: Boolean = true,
    content: @Composable (closeThen: (afterClose: () -> Unit) -> Unit) -> Unit,
) {
    val simpleUi = AppTheme.simpleUi
    val scope = rememberCoroutineScope()
    var visible by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    val scrimAlpha by animateFloatAsState(
        if (visible) scrimTargetAlpha else 0f,
        animationSpec = tween(popupDuration(simpleUi), easing = LinearEasing),
        label = "modalScrim",
    )

    LaunchedEffect(Unit) { visible = true }
    fun closeThen(action: () -> Unit) {
        if (closing) return
        closing = true
        visible = false
        scope.launch {
            delay(popupDuration(simpleUi).toLong().milliseconds)
            action()
        }
    }

    Dialog(
        onDismissRequest = { if (!closing) closeThen(onDismiss) },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        ClearDialogPlatformDim()
        CompositionLocalProvider(LocalControlsFocusable provides true) {
            FocusRingHost {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .focusGroup()
                        .consumeTaps { if (dismissOnScrimTap) closeThen(onDismiss) }
                        .background(Color.Black.copy(alpha = scrimAlpha)),
                    contentAlignment = Alignment.Center,
                ) {
                    PopupMotion(visible = visible) {
                        if (visible) RequestInitialFocus(initialFocus)
                        Box(modifier = Modifier.consumeTaps()) {
                            content(::closeThen)
                        }
                    }
                }
            }
        }
    }
}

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
        enter = popupEnter(simpleUi),
        exit = popupExit(simpleUi),
    ) {
        content()
    }
}

private const val DEFAULT_SCRIM_ALPHA = 0.56f

@Composable
private fun ClearDialogPlatformDim() {
    val view = LocalView.current
    SideEffect {
        (view.parent as? DialogWindowProvider)?.window?.let { window ->
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            window.setDimAmount(0f)
            window.setBackgroundDrawableResource(android.R.color.transparent)
        }
    }
}
