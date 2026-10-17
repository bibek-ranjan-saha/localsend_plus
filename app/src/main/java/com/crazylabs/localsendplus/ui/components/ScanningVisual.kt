package com.crazylabs.localsendplus.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crazylabs.localsendplus.ui.theme.AppTheme
import kotlin.math.cos
import kotlin.math.sin

/**
 * The premium sibling of [WaitingVisual]: a radar scope that actually sweeps.
 *
 * A rotating beam drags a soft gradient around the dial while three fixed
 * "blips" light up the moment the beam passes them — the same trick real radar
 * displays use, and the reason this reads as *searching* rather than *loading*.
 * Under the dial sit the same slow colour blooms as the onboarding screens, so
 * the two animations feel like one family without being the same picture.
 *
 * Deliberately cheap for old TV boxes: one shared infinite transition drives
 * everything, every layer is a plain gradient, border or transform, and the
 * blip fade is pure arithmetic on the beam angle — no bitmaps, no blur passes,
 * no per-frame allocations.
 */
@Composable
fun ScanningVisual(
    modifier: Modifier = Modifier,
    size: Dp = 176.dp,
    /** False freezes the beam and dims the scope (idle, nothing to scan). */
    active: Boolean = true,
) {
    val colors = AppTheme.colors

    // Simple UI mode: the scope renders one still frame — the beam parks, the
    // blooms rest, the halo holds. No infinite transition is created, so the
    // radar costs nothing to display on old hardware.
    val simple = AppTheme.simpleUi
    val sweep: Float
    val breathe: Float
    val heartbeat: Float
    if (simple) {
        sweep = 0.09f
        breathe = 0.45f
        heartbeat = 0.35f
    } else {
        val transition = rememberInfiniteTransition(label = "scan")

        // One rotation per 2.8 s — fast enough to feel alive, slow enough that a
        // cheap GPU never shows tearing.
        val s by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "sweep",
        )
        sweep = s

        // Slow breathing for the ambient bloom.
        val b by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "breathe",
        )
        breathe = b

        // The centre dot's heartbeat.
        val h by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "heartbeat",
        )
        heartbeat = h
    }

    val accent = colors.accent
    val sweepAngle = sweep * 360f
    val sweepAlpha = if (active) 1f else 0f

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        // ── Ambient bloom: the onboarding colour language, kept subtle ────
        Box(
            modifier = Modifier
                .size(size * 0.98f)
                .graphicsLayer {
                    scaleX = 1f + breathe * 0.07f
                    scaleY = 1f + breathe * 0.07f
                }
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(
                            accent.copy(alpha = if (colors.isLight) 0.20f else 0.28f),
                            Color.Transparent,
                        )
                    )
                ),
        )
        Box(
            modifier = Modifier
                .size(size * 0.72f)
                .graphicsLayer {
                    translationX = (1f - breathe) * 10f
                    translationY = breathe * -9f
                }
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(
                            colors.accentSecondary.copy(
                                alpha = if (colors.isLight) 0.14f else 0.20f
                            ),
                            Color.Transparent,
                        )
                    )
                ),
        )

        // ── The scope dial ────────────────────────────────────────────────
        Box(
            modifier = Modifier
                .size(size * 0.86f)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(
                            accent.copy(alpha = if (colors.isLight) 0.10f else 0.16f),
                            colors.card,
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    color = accent.copy(alpha = 0.45f),
                    shape = CircleShape,
                ),
        ) {
            // Grid: two hairline crosshairs…
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(accent.copy(alpha = 0.14f)),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxHeight()
                    .width(1.dp)
                    .background(accent.copy(alpha = 0.14f)),
            )

            // …three range rings…
            listOf(0.34f, 0.60f, 0.86f).forEachIndexed { index, fraction ->
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(size * 0.86f * fraction)
                        .border(
                            width = 1.dp,
                            color = accent.copy(alpha = 0.16f - index * 0.04f),
                            shape = CircleShape,
                        ),
                )
            }

            // …and the rotating beam: a sweep gradient that fades right behind
            // its own leading edge.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        rotationZ = sweepAngle
                        alpha = sweepAlpha
                    }
                    .background(
                        Brush.sweepGradient(
                            0f to accent.copy(alpha = 0.34f),
                            0.05f to accent.copy(alpha = 0.16f),
                            0.13f to Color.Transparent,
                            1f to Color.Transparent,
                        )
                    ),
            )

            // Blips: fixed contacts that flare as the beam crosses their
            // bearing, then fade — the detail that makes it feel premium.
            Blip(bearing = 34f, radiusFraction = 0.58f, scope = size * 0.86f, sweep = sweepAngle, active = active)
            Blip(bearing = 152f, radiusFraction = 0.40f, scope = size * 0.86f, sweep = sweepAngle, active = active)
            Blip(bearing = 246f, radiusFraction = 0.74f, scope = size * 0.86f, sweep = sweepAngle, active = active)
        }

        // ── Centre: a heartbeat dot with an expanding halo ────────────────
        if (active) {
            Box(
                modifier = Modifier
                    .size(size * 0.30f)
                    .graphicsLayer {
                        scaleX = 1f + heartbeat * 0.45f
                        scaleY = 1f + heartbeat * 0.45f
                        alpha = (1f - heartbeat) * 0.35f
                    }
                    .border(width = 1.5.dp, color = accent, shape = CircleShape),
            )
        }
        Box(
            modifier = Modifier
                .size(size * 0.13f)
                .graphicsLayer { alpha = if (active) 0.9f else 0.4f }
                .background(accent, CircleShape),
        )
    }
}

/**
 * One radar contact. Lights up for 80° of beam travel after the sweep crosses
 * its bearing, with a halo ring that expands as the dot fades — all computed
 * from the shared sweep value, so the whole thing stays allocation-free.
 */
@Composable
private fun BoxScope.Blip(
    bearing: Float,
    radiusFraction: Float,
    scope: Dp,
    sweep: Float,
    active: Boolean,
) {
    val colors = AppTheme.colors
    val radius = scope.value / 2f * radiusFraction
    val radians = Math.toRadians(bearing.toDouble())
    val x = (radius * cos(radians)).toFloat()
    val y = (radius * sin(radians)).toFloat()

    // Angular distance since the beam last passed this bearing.
    val distance = ((sweep - bearing) % 360f + 360f) % 360f
    val glow = if (!active) 0f else (1f - (distance / 80f)).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .align(Alignment.Center)
            .offset(x = x.dp, y = y.dp)
            .size(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (glow > 0f) {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .graphicsLayer {
                        scaleX = 0.5f + (1f - glow) * 1.1f
                        scaleY = 0.5f + (1f - glow) * 1.1f
                        alpha = glow * 0.5f
                    }
                    .border(width = 1.dp, color = colors.accent, shape = CircleShape),
            )
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .graphicsLayer { alpha = glow }
                    .background(colors.accentSecondary, CircleShape),
            )
        }
    }
}
