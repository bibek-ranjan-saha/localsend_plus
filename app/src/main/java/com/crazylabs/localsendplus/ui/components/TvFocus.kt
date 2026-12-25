package com.crazylabs.localsendplus.ui.components

import android.view.SoundEffectConstants
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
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
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.FocusStyle

private val RingWidth = 3.dp
private val RingGap = 2.dp
private val RingContentInset = RingWidth + RingGap

internal fun focusFillContentColor(fill: Color): Color =
    if (fill.luminance() > 0.179f) Color.Black else Color.White

// Draw inside the bounds so both the local and morphing rings stay visible at screen edges.
internal fun DrawScope.drawFocusRing(bounds: Rect, radius: Float, color: Color) {
    val width = RingWidth.toPx()
    val inset = (width + 1f) / 2f
    if (bounds.width <= inset * 2 || bounds.height <= inset * 2) return
    val origin = bounds.topLeft + Offset(inset, inset)
    val extent = Size(bounds.width - inset * 2, bounds.height - inset * 2)
    val corners = CornerRadius((radius - inset).coerceAtLeast(0f))
    drawRoundRect(color, origin, extent, corners, style = Stroke(width))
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
    val boundsRef = remember(controller) { BoundsRef() }
    val bringFrameIntoView = remember { BringIntoViewRequester() }

    LaunchedEffect(showRing, bringFrameIntoView) {
        // The focus target is inside the frame. Scroll to the full frame so its outer stroke fits.
        if (showRing) bringFrameIntoView.bringIntoView()
    }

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

    Box(
        modifier = modifier
            .bringIntoViewRequester(bringFrameIntoView)
            .then(
                if (controller != null) {
                    Modifier.onGloballyPositioned { coords ->
                        if (!coords.isAttached) return@onGloballyPositioned
                        val root = coords.findRootCoordinates()
                        val full = root.localBoundingBoxOf(coords, clipBounds = false)
                        val visible = root.localBoundingBoxOf(coords, clipBounds = true)
                        // A partially scrolled-out item must never produce a shortened morphing ring.
                        val bounds = if (visible.width >= full.width - 1f && visible.height >= full.height - 1f) full else Rect.Zero
                        if (bounds != boundsRef.value) {
                            boundsRef.value = bounds
                            if (showRing) {
                                if (bounds == Rect.Zero) controller.clear(id)
                                else controller.report(id, bounds, radiusPx, outlineColor)
                            }
                        }
                    }
                } else {
                    Modifier
                },
            )
            .drawWithContent {
                drawContent()
                // Keep the focused control marked until the animated overlay can draw its bounds.
                if (showRing && controller?.isDrawing(id) != true) {
                    drawFocusRing(Rect(Offset.Zero, size), radiusPx, outlineColor)
                }
            }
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
