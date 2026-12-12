package com.crazylabs.localsendplus.ui.components

import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crazylabs.localsendplus.ui.theme.AppTheme

/**
 * Clean, flat sonar visual (zero gradients, zero blur passes) indicating active waiting.
 */
@Composable
fun WaitingVisual(
    icon: AppIconKind,
    modifier: Modifier = Modifier,
    size: Dp = 168.dp,
    searching: Boolean = true,
) {
    val colors = AppTheme.colors
    val rings: List<Float> = if (AppTheme.simpleUi) {
        listOf(0.18f, 0.52f, 0.85f)
    } else {
        val transition = rememberInfiniteTransition(label = "waiting")
        fun ringSpec(offsetMs: Int): InfiniteRepeatableSpec<Float> = infiniteRepeatable(
            animation = tween(durationMillis = 2600, delayMillis = offsetMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        )
        val r0 by transition.animateFloat(0f, 1f, ringSpec(0), label = "ring0")
        val r1 by transition.animateFloat(0f, 1f, ringSpec(870), label = "ring1")
        val r2 by transition.animateFloat(0f, 1f, ringSpec(1740), label = "ring2")
        listOf(r0, r1, r2)
    }

    val accent = colors.accent
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        if (searching) {
            rings.forEach { phase ->
                Box(
                    modifier = Modifier
                        .size(size * (0.42f + 0.55f * phase))
                        .graphicsLayer { alpha = (1f - phase) * 0.45f }
                        .border(width = 1.5.dp, color = accent, shape = CircleShape),
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .size(size * 0.62f)
                    .border(width = 1.5.dp, color = colors.cardBorder, shape = CircleShape),
            )
        }

        Box(
            modifier = Modifier
                .size(size * 0.42f)
                .clip(CircleShape)
                .background(colors.surface)
                .border(width = 1.5.dp, color = accent.copy(alpha = 0.6f), shape = CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(kind = icon, tint = accent, size = size * 0.19f)
        }
    }
}
