package com.crazylabs.localsendplus.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crazylabs.localsendplus.ui.theme.AppTheme

/**
 * The "alive while waiting" visual: soft blurry colour blooms drifting behind
 * an icon, with sonar rings expanding outwards.
 *
 * Used whenever the app is waiting on the network — waiting for a sender,
 * searching for devices — so an idle screen still tells the user at a glance
 * that discovery is running and which way data would flow.
 *
 * Everything runs on one shared [rememberInfiniteTransition] with slow
 * durations, and every layer is a plain gradient or border (no bitmaps, no
 * blur passes on old hardware — [Modifier.blur] simply applies where the
 * platform supports it).
 */
@Composable
fun WaitingVisual(
    icon: AppIconKind,
    modifier: Modifier = Modifier,
    size: Dp = 168.dp,
    /** When false the rings freeze — used for the "not discoverable" state. */
    searching: Boolean = true,
) {
    val colors = AppTheme.colors

    // Simple UI mode: no infinite transition is created at all — the visual
    // renders one calm static frame instead of re-drawing every frame forever.
    val simple = AppTheme.simpleUi
    val breathe: Float
    val rings: List<Float>
    if (simple) {
        breathe = 0.45f
        rings = listOf(0.15f, 0.50f, 0.85f)
    } else {
        val transition = rememberInfiniteTransition(label = "waiting")

        // Slow breathing for the blooms.
        val b by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "breathe",
        )
        breathe = b

        // Three sonar rings, staggered so a new one leaves as the last one fades.
        fun ringSpec(offsetMs: Int): InfiniteRepeatableSpec<Float> = infiniteRepeatable(
            animation = tween(
                durationMillis = 2600,
                delayMillis = offsetMs,
                easing = LinearEasing,
            ),
            repeatMode = RepeatMode.Restart,
        )
        val r0 by transition.animateFloat(0f, 1f, ringSpec(0), label = "ring0")
        val r1 by transition.animateFloat(0f, 1f, ringSpec(870), label = "ring1")
        val r2 by transition.animateFloat(0f, 1f, ringSpec(1740), label = "ring2")
        rings = listOf(r0, r1, r2)
    }

    val accent = colors.accent
    val bloomA = accent.copy(alpha = if (colors.isLight) 0.35f else 0.45f)
    val bloomB = colors.accentSecondary.copy(alpha = if (colors.isLight) 0.28f else 0.38f)
    val bloomFade = accent.copy(alpha = 0f)

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        // ── Blurry blooms ─────────────────────────────────────────────────
        Box(
            modifier = Modifier
                .size(size * 0.95f)
                .graphicsLayer {
                    scaleX = 1f + breathe * 0.10f
                    scaleY = 1f + breathe * 0.10f
                }
                .blur(28.dp)
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(bloomA, bloomFade))),
        )
        Box(
            modifier = Modifier
                .size(size * 0.7f)
                .graphicsLayer {
                    translationX = (1f - breathe) * 14f
                    translationY = breathe * -12f
                }
                .blur(24.dp)
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(bloomB, bloomFade))),
        )

        // ── Sonar rings ───────────────────────────────────────────────────
        if (searching) {
            rings.forEach { phase ->
                Box(
                    modifier = Modifier
                        .size(size * (0.42f + 0.55f * phase))
                        .graphicsLayer { alpha = (1f - phase) * 0.55f }
                        .border(
                            width = 2.dp,
                            color = accent,
                            shape = CircleShape,
                        ),
                )
            }
        } else {
            // Idle: a single calm outline instead of expanding rings.
            Box(
                modifier = Modifier
                    .size(size * 0.62f)
                    .border(width = 2.dp, color = colors.textMuted.copy(alpha = 0.5f), shape = CircleShape),
            )
        }

        // ── Core disc + glyph ─────────────────────────────────────────────
        Box(
            modifier = Modifier
                .size(size * 0.42f)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(
                            accent.copy(alpha = if (colors.isLight) 0.30f else 0.42f),
                            colors.card,
                        )
                    )
                )
                .border(width = 1.dp, color = accent.copy(alpha = 0.5f), shape = CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(kind = icon, tint = Color.White, size = size * 0.19f)
        }
    }
}
