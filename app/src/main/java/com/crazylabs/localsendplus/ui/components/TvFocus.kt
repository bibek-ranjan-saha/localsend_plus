package com.crazylabs.localsendplus.ui.components

import android.view.SoundEffectConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.MotionTokens

private val RingWidth = 3.dp
private val RingGap = 2.dp
private val RingContentInset = RingWidth + RingGap

internal const val FocusScale = MotionTokens.FocusScale

val LocalControlsFocusable = compositionLocalOf { true }

private val UnscaledFocusState: State<Float> = mutableFloatStateOf(1f)

@Composable
private fun rememberFocusScaleState(focused: Boolean): State<Float> =
    animateFloatAsState(
        targetValue = if (focused && showFocusIndication()) FocusScale else 1f,
        animationSpec = if (AppTheme.simpleUi) snap() else spring(
            dampingRatio = MotionTokens.FocusDampingRatio,
            stiffness = MotionTokens.FocusStiffness,
        ),
        label = "focusScale",
    )

@Composable
fun rememberClickSound(): () -> Unit {
    val view = LocalView.current
    return remember(view) { { view.playSoundEffect(SoundEffectConstants.CLICK) } }
}

internal fun focusFill(color: Color, isLight: Boolean): Color =
    lerp(color, if (isLight) Color.Black else Color.White, if (isLight) 0.10f else 0.20f)

internal fun contrastLabel(background: Color): Color = when {
    background.alpha < 0.5f -> Color.White
    background.luminance() > 0.45f -> Color(0xFF101427)
    else -> Color.White
}

private class BoundsRef {
    var value: Rect = Rect.Zero
}

@Composable
fun TvFocusFrame(
    focused: Boolean,
    cornerRadius: Dp,
    ringColor: Color,
    modifier: Modifier = Modifier,
    ringGap: Dp = RingContentInset,
    ringEnabled: Boolean = true,
    scaleOnFocus: Boolean = true,
    content: @Composable () -> Unit,
) {
    val controller = LocalFocusRingController.current
    val active = focused && ringEnabled && showFocusIndication()
    val id = remember { Any() }
    val radiusPx = with(LocalDensity.current) { (cornerRadius + ringGap).toPx() }
    val boundsRef = remember { BoundsRef() }
    val scaleState = if (scaleOnFocus) rememberFocusScaleState(focused) else UnscaledFocusState

    SideEffect {
        if (controller != null) {
            if (active && boundsRef.value.width > 0f && boundsRef.value.height > 0f) {
                controller.report(id, boundsRef.value, radiusPx, ringColor, scaleState)
            } else if (!active) {
                controller.clear(id)
            }
        }
    }
    DisposableEffect(controller) {
        onDispose { controller?.clear(id) }
    }

    val fallbackRing by animateColorAsState(
        targetValue = if (controller == null && active) ringColor else Color.Transparent,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(MotionTokens.ControlColorDurationMs, easing = FastOutSlowInEasing),
        label = "focusRing",
    )
    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                if (!coords.isAttached) return@onGloballyPositioned
                val b = coords.boundsInRoot()
                if (b != boundsRef.value) {
                    boundsRef.value = b
                    if (active) controller?.report(id, b, radiusPx, ringColor, scaleState)
                }
            }
            .then(
                if (scaleOnFocus) {
                    Modifier.graphicsLayer {
                        val s = scaleState.value
                        scaleX = s
                        scaleY = s
                    }
                } else Modifier,
            )
            .then(
                if (controller == null) Modifier.border(width = RingWidth, color = fallbackRing, shape = RoundedCornerShape(cornerRadius + ringGap))
                else Modifier,
            )
            .padding(ringGap),
    ) {
        content()
    }
}

/** Prevents focus from entering or sitting on an obscured screen while an overlay or modal is visible. */
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.blockFocusWhen(blocked: Boolean): Modifier =
    if (!blocked) this else focusProperties {
        canFocus = false
        onEnter = { cancelFocusChange() }
    }
