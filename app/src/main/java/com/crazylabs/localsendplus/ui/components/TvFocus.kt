package com.crazylabs.localsendplus.ui.components

import android.view.SoundEffectConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.FocusStyle
import com.crazylabs.localsendplus.ui.theme.MotionTokens

private val RingWidth = 3.dp
private val RingGap = 2.dp
private val RingHaloWidth = RingWidth + 2.5.dp
private val RingContentInset = RingWidth + RingGap

internal fun focusFillContentColor(fill: Color): Color =
    if (fill.luminance() > 0.179f) Color.Black else Color.White

// Both ring renderers use the same inset and contrasting keyline, including
// on top of arbitrary video frames. Draw within the bounds to avoid clipping.
internal fun DrawScope.drawFocusRing(bounds: Rect, radius: Float, color: Color) {
    val halo = RingHaloWidth.toPx()
    val inset = halo / 2f
    val origin = bounds.topLeft + Offset(inset, inset)
    val extent = Size((bounds.width - halo).coerceAtLeast(1f), (bounds.height - halo).coerceAtLeast(1f))
    val corners = CornerRadius((radius - inset).coerceAtLeast(0f))
    val outline = if (color.luminance() > 0.45f) Color(0xFF071523) else Color.White
    drawRoundRect(outline.copy(alpha = color.alpha), origin, extent, corners, style = Stroke(halo))
    drawRoundRect(color, origin, extent, corners, style = Stroke(RingWidth.toPx()))
}

val LocalControlsFocusable = compositionLocalOf { true }

@Composable
fun rememberClickSound(): () -> Unit {
    val view = LocalView.current
    return remember(view) { { view.playSoundEffect(SoundEffectConstants.CLICK) } }
}

private class BoundsRef {
    var value: Rect = Rect.Zero
}

@Composable
fun TvFocusFrame(
    focused: Boolean,
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
    ringGap: Dp = RingContentInset,
    ringColor: Color = Color.Unspecified,
    content: @Composable (highlighted: Boolean) -> Unit,
) {
    val controller = LocalFocusRingController.current
    val ringStyle = AppTheme.focusStyle == FocusStyle.RING
    val outlineColor = if (ringColor == Color.Unspecified) AppTheme.colors.focusRing else ringColor
    val showIndication = showFocusIndication()
    val showRing = focused && showIndication && ringStyle
    val id = remember { Any() }
    val radiusPx = with(LocalDensity.current) { (cornerRadius + ringGap).toPx() }
    val boundsRef = remember { BoundsRef() }

    SideEffect {
        if (controller != null) {
            if (showRing && boundsRef.value.width > 0f && boundsRef.value.height > 0f) {
                controller.report(id, boundsRef.value, radiusPx, outlineColor)
            } else if (!showRing) {
                controller.clear(id)
            }
        }
    }
    DisposableEffect(controller) {
        onDispose { controller?.clear(id) }
    }

    val fallbackRing by animateColorAsState(
        targetValue = if (controller == null && showRing) outlineColor else Color.Transparent,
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
                    if (showRing) controller?.report(id, b, radiusPx, outlineColor)
                }
            }
            .then(
                if (ringStyle && controller == null) {
                    Modifier.drawWithContent {
                        drawContent()
                        if (fallbackRing.alpha > 0.01f) drawFocusRing(Rect(Offset.Zero, size), radiusPx, fallbackRing)
                    }
                } else {
                    Modifier
                },
            )
            .padding(ringGap),
    ) {
        content(focused && showIndication && !ringStyle)
    }
}

/** Prevents focus from entering or sitting on an obscured screen while an overlay or modal is visible. */
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.blockFocusWhen(blocked: Boolean): Modifier =
    if (!blocked) this else focusProperties {
        canFocus = false
        onEnter = { cancelFocusChange() }
    }
