package com.crazylabs.localsendplus.ui.components

import android.view.SoundEffectConstants
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.tv.material3.Border
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.ui.theme.AppTheme

/** A focusable colour dot used to pick the app's accent. */
@Composable
fun AccentSwatch(
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusable: Boolean = true,
) {
    val colors = AppTheme.colors
    val gate = LocalControlsFocusable.current
    val shape = CircleShape
    var focused by remember { mutableStateOf(false) }
    val clickSound = rememberClickSound()
    // Same pop as everything else — the ring and the swatch's own colour do
    // the rest of the talking.
    val scale = rememberFocusScale(focused)
    val ring by animateColorAsState(
        targetValue = when {
            focused -> colors.accent
            selected -> color
            else -> Color.Transparent
        },
        animationSpec = if (AppTheme.simpleUi) snap() else tween(140, easing = FastOutSlowInEasing),
        label = "swatchRing",
    )

    Box(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .border(width = RingWidth, color = ring, shape = shape)
            .padding(RingContentInset),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            onClick = {
                clickSound()
                onClick()
            },
            modifier = Modifier
                .focusProperties { canFocus = focusable && gate }
                .onFocusChanged { focused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(shape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = color,
                focusedContainerColor = color,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.985f),
        ) {
            Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                if (selected) {
                    Text("\u2713", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

/** Small uppercase section heading. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        modifier = modifier,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = AppTheme.colors.accentSecondary,
        letterSpacing = 1.2.sp,
    )
}

/** Slim progress bar that eases to new values instead of jumping. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvProgressBar(progress: Float, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = if (AppTheme.simpleUi) snap() else tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "progress",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(colors.track),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(animated)
                .fillMaxHeight()
                .background(colors.accent),
        )
    }
}

/** Status dot + label with a smoothly cross-fading colour. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun StatusPill(text: String, active: Boolean, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val color by animateColorAsState(
        targetValue = if (active) colors.success else colors.textMuted,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(180, easing = FastOutSlowInEasing),
        label = "statusColor",
    )
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color = color, shape = CircleShape),
        )
        Text(text = text, fontSize = 14.sp, color = color)
    }
}

/**
 * Fades and lifts its content into place on first composition. Used sparingly —
 * once per screen or section — so the whole UI "arrives" instead of popping in,
 * without spending frames on long lists.
 *
 * In Simple UI mode the content is simply shown: the fade is skipped and no
 * animation frames are scheduled at all.
 */
@Composable
fun AnimatedAppear(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val simple = AppTheme.simpleUi
    val progress = remember { Animatable(if (simple) 1f else 0f) }
    LaunchedEffect(simple) {
        if (simple) {
            progress.snapTo(1f)
        } else {
            progress.animateTo(
                1f,
                spring(dampingRatio = 0.92f, stiffness = 360f),
            )
        }
    }
    Box(
        modifier = modifier.graphicsLayer {
            alpha = progress.value
            translationY = (1f - progress.value) * 10f
        },
    ) {
        content()
    }
}
