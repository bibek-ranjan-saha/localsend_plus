package com.crazylabs.localsendplus.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.FocusStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MorphDurationMs = 95
private const val FadeInDurationMs = 70
private const val FadeOutDelayMs = 20L
private const val FadeOutDurationMs = 65

internal data class FocusRingTarget(
    val id: Any,
    val rect: Rect,
    val cornerRadiusPx: Float,
    val color: Color,
)

class FocusRingController {
    internal var activeId by mutableStateOf<Any?>(null)
        private set
    internal var target by mutableStateOf<FocusRingTarget?>(null)
        private set

    internal fun report(id: Any, rect: Rect, cornerRadiusPx: Float, color: Color) {
        if (rect.width <= 0f || rect.height <= 0f) return
        target = FocusRingTarget(id, rect, cornerRadiusPx, color)
        if (activeId != id) activeId = id
    }

    internal fun clear(id: Any) {
        if (activeId == id) {
            activeId = null
            target = null
        }
    }
}

private class RenderedRing {
    var left = 0f
    var top = 0f
    var width = 0f
    var height = 0f
    var radius = 0f
    var hasPlaced = false
}

val LocalFocusRingController = compositionLocalOf<FocusRingController?> { null }

@Composable
fun FocusRingHost(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val morphEnabled = AppTheme.focusStyle == FocusStyle.RING && AppTheme.morphFocusRing
    val controller = remember(morphEnabled) { if (morphEnabled) FocusRingController() else null }
    val hostOrigin = remember { mutableStateOf(Offset.Zero) }
    CompositionLocalProvider(LocalFocusRingController provides controller) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .then(
                    if (morphEnabled) {
                        Modifier.onGloballyPositioned { if (it.isAttached) hostOrigin.value = it.positionInRoot() }
                    } else Modifier,
                ),
        ) {
            content()
            if (controller != null) {
                MorphFocusOverlay(controller = controller, hostOriginState = hostOrigin)
            }
        }
    }
}

@Composable
private fun MorphFocusOverlay(controller: FocusRingController, hostOriginState: State<Offset>) {
    val targetId = controller.activeId
    val simpleUi = AppTheme.simpleUi
    val dx = remember { Animatable(0f) }
    val dy = remember { Animatable(0f) }
    val dw = remember { Animatable(0f) }
    val dh = remember { Animatable(0f) }
    val dr = remember { Animatable(0f) }
    val alpha = remember { Animatable(0f) }
    var lastColor by remember { mutableStateOf(Color.Transparent) }
    val last = remember { RenderedRing() }
    var committedId by remember { mutableStateOf<Any?>(null) }

    LaunchedEffect(targetId, simpleUi) {
        val next = controller.target
        if (next == null) {
            delay(FadeOutDelayMs)
            alpha.animateTo(0f, if (simpleUi) snap() else tween(FadeOutDurationMs))
            last.hasPlaced = false
            committedId = null
            return@LaunchedEffect
        }
        lastColor = next.color
        val origin = hostOriginState.value
        val nextW = next.rect.width
        val nextH = next.rect.height
        val nextLeft = next.rect.left - origin.x
        val nextTop = next.rect.top - origin.y
        val nextRadius = next.cornerRadiusPx

        if (!last.hasPlaced || alpha.value < 0.05f || simpleUi) {
            dx.snapTo(0f); dy.snapTo(0f); dw.snapTo(0f); dh.snapTo(0f); dr.snapTo(0f)
            last.hasPlaced = true
            committedId = next.id
            alpha.animateTo(1f, if (simpleUi) snap() else tween(FadeInDurationMs))
        } else {
            dx.snapTo(last.left - nextLeft)
            dy.snapTo(last.top - nextTop)
            dw.snapTo(last.width - nextW)
            dh.snapTo(last.height - nextH)
            dr.snapTo(last.radius - nextRadius)
            committedId = next.id

            val spec = tween<Float>(durationMillis = MorphDurationMs, easing = FastOutSlowInEasing)
            launch { dx.animateTo(0f, spec) }
            launch { dy.animateTo(0f, spec) }
            launch { dw.animateTo(0f, spec) }
            launch { dh.animateTo(0f, spec) }
            launch { dr.animateTo(0f, spec) }
            if (alpha.value < 1f) launch { alpha.animateTo(1f, tween(FadeInDurationMs)) }
        }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val a = alpha.value
        val current = controller.target
        val drawLeft: Float
        val drawTop: Float
        val drawW: Float
        val drawH: Float
        val drawR: Float

        if (current != null && current.id == committedId) {
            val origin = hostOriginState.value
            drawLeft = current.rect.left - origin.x + dx.value
            drawTop = current.rect.top - origin.y + dy.value
            drawW = current.rect.width + dw.value
            drawH = current.rect.height + dh.value
            drawR = current.cornerRadiusPx + dr.value
            last.left = drawLeft
            last.top = drawTop
            last.width = drawW
            last.height = drawH
            last.radius = drawR
            last.hasPlaced = true
        } else if (last.hasPlaced) {
            drawLeft = last.left
            drawTop = last.top
            drawW = last.width
            drawH = last.height
            drawR = last.radius
        } else {
            return@Canvas
        }

        if (a <= 0.01f || drawW <= 0f || drawH <= 0f) return@Canvas
        val bounds = Rect(Offset(drawLeft, drawTop), Size(drawW, drawH))
        drawFocusRing(bounds, drawR, (current?.color ?: lastColor).copy(alpha = a))
    }
}
