package com.crazylabs.localsendplus.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.crazylabs.localsendplus.ui.theme.AppTheme

/**
 * The app's backdrop: a soft vertical gradient plus two large, translucent
 * accent blooms. It gives every screen depth and identity instead of a flat
 * black rectangle, and because it is static it costs nothing to render on a
 * low-end TV.
 *
 * Colours animate, so switching between light and dark (or changing the accent)
 * glides rather than flashes.
 */
@Composable
fun AppBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = AppTheme.colors

    val top by animateColorAsState(colors.background, tween(420), label = "bgTop")
    val bottom by animateColorAsState(colors.backgroundAlt, tween(420), label = "bgBottom")
    val glow by animateColorAsState(
        targetValue = colors.accent.copy(alpha = if (colors.isLight) 0.10f else 0.20f),
        animationSpec = tween(420),
        label = "glow",
    )
    // Fade to the same hue at zero alpha rather than to transparent black, so
    // the bloom never picks up a grey fringe.
    val glowFade = glow.copy(alpha = 0f)
    val glowSoft = glow.copy(alpha = glow.alpha * 0.65f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(top, bottom))),
    ) {
        Box(
            modifier = Modifier
                .size(560.dp)
                .align(Alignment.TopEnd)
                .offset(x = 180.dp, y = (-220).dp)
                .background(Brush.radialGradient(listOf(glow, glowFade)), CircleShape),
        )
        Box(
            modifier = Modifier
                .size(460.dp)
                .align(Alignment.BottomStart)
                .offset(x = (-180).dp, y = 200.dp)
                .background(Brush.radialGradient(listOf(glowSoft, glowFade)), CircleShape),
        )
        content()
    }
}
