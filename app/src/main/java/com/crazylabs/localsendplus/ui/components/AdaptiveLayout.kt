package com.crazylabs.localsendplus.ui.components

import android.content.Context
import android.content.res.Configuration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.MotionTokens
import kotlinx.coroutines.delay

/**
 * How much room the screen has. TVs report about 960dp wide whatever their
 * resolution, so they land in [EXPANDED]; phones in portrait are [COMPACT].
 */
enum class WindowClass { COMPACT, MEDIUM, EXPANDED }

fun windowClassFor(width: Dp): WindowClass = when {
    width < 600.dp -> WindowClass.COMPACT
    width < 900.dp -> WindowClass.MEDIUM
    else -> WindowClass.EXPANDED
}

fun isTelevisionContext(context: Context): Boolean =
    (context.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_TELEVISION

@Composable
fun isTelevisionDevice(): Boolean {
    val context = LocalContext.current
    return remember(context) { isTelevisionContext(context) }
}

/** Outer margins for a screen. */
@Immutable
data class ScreenInsets(val horizontal: Dp, val vertical: Dp)

/**
 * TVs get title-safe margins (5% of a 960×540dp screen), so nothing is cut
 * off by overscan on older sets. Smaller windows use ordinary phone margins.
 */
fun screenInsetsFor(width: Dp): ScreenInsets = when (windowClassFor(width)) {
    WindowClass.COMPACT -> ScreenInsets(horizontal = 16.dp, vertical = 12.dp)
    WindowClass.MEDIUM -> ScreenInsets(horizontal = 32.dp, vertical = 20.dp)
    WindowClass.EXPANDED -> ScreenInsets(horizontal = 48.dp, vertical = 27.dp)
}

/**
 * Text colour that stays readable on [background]. Light accents such as
 * amber or emerald get dark text; deep accents such as indigo get white.
 */
fun readableOn(background: Color): Color =
    if (background.luminance() > 0.2f) Color(0xFF111315) else Color.White

/**
 * Fades and lifts content into place, a little after the item before it, so
 * a row of tiles arrives in sequence instead of popping in at once. Shown
 * immediately in Simple UI mode.
 */
@Composable
fun StaggeredAppear(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val simple = AppTheme.simpleUi
    val progress = remember { Animatable(if (simple) 1f else 0f) }
    LaunchedEffect(simple) {
        if (simple) {
            progress.snapTo(1f)
        } else {
            delay(index.coerceIn(0, 8) * 42L)
            progress.animateTo(
                1f,
                spring(
                    dampingRatio = MotionTokens.ListItemSpringDamping,
                    stiffness = MotionTokens.ListItemSpringStiffness,
                ),
            )
        }
    }
    Box(
        modifier = modifier.graphicsLayer {
            alpha = progress.value
            translationY = (1f - progress.value) * 14.dp.toPx()
        },
    ) {
        content()
    }
}

/**
 * A slow 0→1→0 wave for small idle motion, such as the send icon drifting
 * while its card is focused. Returns 0 when [active] is false or in Simple
 * UI mode, so nothing animates and no frames are scheduled.
 */
@Composable
fun rememberIdleWave(active: Boolean, periodMs: Int = 1_400): Float {
    if (!active || AppTheme.simpleUi) return 0f
    val transition = rememberInfiniteTransition(label = "idleWave")
    val value by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(durationMillis = periodMs, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "idleWaveValue",
    )
    return value
}

/**
 * A status dot. While [active] it sends out a soft ring every couple of
 * seconds, so "receiving is on" reads as live from across the room. The ring
 * is skipped in Simple UI mode.
 */
@Composable
fun LiveDot(
    active: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 10.dp,
) {
    val animate = active && !AppTheme.simpleUi
    val phase = if (animate) {
        val transition = rememberInfiniteTransition(label = "liveDot")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(durationMillis = 2_000, easing = LinearEasing)),
            label = "liveDotPhase",
        )
        p
    } else {
        0f
    }
    Box(modifier = modifier.size(size * 2.4f), contentAlignment = Alignment.Center) {
        if (animate) {
            Box(
                modifier = Modifier
                    .size(size)
                    .graphicsLayer {
                        val s = 1f + phase * 1.4f
                        scaleX = s
                        scaleY = s
                        alpha = (1f - phase) * 0.6f
                    }
                    .background(color, CircleShape),
            )
        }
        Box(modifier = Modifier.size(size).background(color, CircleShape))
    }
}
