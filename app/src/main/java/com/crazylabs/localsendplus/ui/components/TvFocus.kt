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
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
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

@Composable
internal fun rememberFocusScale(focused: Boolean): Float =
    animateFloatAsState(
        targetValue = if (focused && showFocusIndication()) FocusScale else 1f,
        animationSpec = if (AppTheme.simpleUi) snap() else spring(
            dampingRatio = MotionTokens.FocusDampingRatio,
            stiffness = MotionTokens.FocusStiffness,
        ),
        label = "focusScale",
    ).value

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

@Composable
fun TvFocusFrame(
    focused: Boolean,
    cornerRadius: Dp,
    ringColor: Color,
    modifier: Modifier = Modifier,
    ringGap: Dp = RingContentInset,
    ringEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val animatedRing by animateColorAsState(
        targetValue = if (focused && ringEnabled && showFocusIndication()) ringColor else Color.Transparent,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(MotionTokens.ControlColorDurationMs, easing = FastOutSlowInEasing),
        label = "focusRing",
    )
    Box(
        modifier = modifier
            .border(width = RingWidth, color = animatedRing, shape = RoundedCornerShape(cornerRadius + ringGap))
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
