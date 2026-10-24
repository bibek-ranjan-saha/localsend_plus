package com.crazylabs.localsendplus.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crazylabs.localsendplus.ui.theme.AppTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

private const val BASKET_TWO_PI = (PI * 2.0).toFloat()
private val basketFileOffsets = floatArrayOf(0f, 0.34f, 0.67f)

/**
 * The receiving state's own picture: colourful file cards dropping into a
 * basket.
 *
 * It deliberately shares nothing with [ScanningVisual] except the ambient
 * accent bloom. A scan means the device is looking for a sender; this means a
 * sender has already been found and its files are arriving. That distinction
 * matters on a TV because the two states otherwise sit in the same banner.
 *
 * One infinite transition drives the canvas. The basket is a handful of paths,
 * the cards are rounded rectangles, and the impact ripple is arithmetic on the
 * card phase, so old TV boxes do not pay for blur, bitmaps, or a second
 * animation graph. Simple UI mode renders one still frame.
 */
@Composable
fun ReceivingBasketVisual(
    modifier: Modifier = Modifier,
    size: Dp = 108.dp,
) {
    val colors = AppTheme.colors
    val simple = AppTheme.simpleUi
    val progress: Float
    if (simple) {
        progress = 0.68f
    } else {
        val transition = rememberInfiniteTransition(label = "receive-basket")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2400, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "basket-drop",
        )
        progress = p
    }

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(size * 0.96f)
                .background(
                    brush = Brush.radialGradient(
                        listOf(
                            colors.accent.copy(alpha = if (colors.isLight) 0.15f else 0.22f),
                            Color.Transparent,
                        ),
                    ),
                    shape = CircleShape,
                ),
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawBasketScene(
                progress = progress,
                accent = colors.accent,
                accentSecondary = colors.accentSecondary,
                success = colors.success,
                card = colors.card,
                basketInside = colors.backgroundAlt,
            )
        }
    }
}

private fun DrawScope.drawBasketScene(
    progress: Float,
    accent: Color,
    accentSecondary: Color,
    success: Color,
    card: Color,
    basketInside: Color,
) {
    val w = size.width
    val h = size.height
    val cx = w / 2f

    var impact = 0f
    for (offset in basketFileOffsets) {
        val phase = (progress + offset) % 1f
        val distance = abs(phase - 0.79f)
        if (distance < 0.09f) impact = max(impact, 1f - distance / 0.09f)
    }
    val bob = h * 0.032f * impact
    val rimY = h * 0.625f + bob
    val bottomY = h * 0.865f + bob
    val topWidth = w * 0.55f
    val bottomWidth = w * 0.40f

    // Soft floor shadow, kept still while the basket squats into it.
    drawOval(
        color = Color.Black.copy(alpha = 0.16f),
        topLeft = Offset(cx - bottomWidth * 0.60f, h * 0.875f),
        size = Size(bottomWidth * 1.20f, h * 0.065f),
    )

    // The open mouth: the dark inside makes the cards read as falling *into*
    // the basket rather than stopping behind its front edge.
    val mouthTop = rimY - h * 0.037f
    val mouthSize = Size(topWidth, h * 0.090f)
    drawOval(
        color = basketInside,
        topLeft = Offset(cx - topWidth / 2f, mouthTop),
        size = mouthSize,
    )
    drawOval(
        color = accent.copy(alpha = 0.38f),
        topLeft = Offset(cx - topWidth / 2f, mouthTop),
        size = mouthSize,
        style = Stroke(width = 1.dp.toPx()),
    )

    if (impact > 0.01f) {
        val rippleWidth = topWidth * (1.04f + (1f - impact) * 0.10f)
        drawOval(
            color = accent.copy(alpha = 0.24f * impact),
            topLeft = Offset(cx - rippleWidth / 2f, rimY - h * 0.050f),
            size = Size(rippleWidth, h * 0.105f),
            style = Stroke(width = 1.2.dp.toPx()),
        )
    }

    // Cards are drawn after the mouth and before the front wall. The front wall
    // then hides the part that has already crossed the rim.
    for ((index, offset) in basketFileOffsets.withIndex()) {
        drawFallingFileCard(
            progress = progress,
            offset = offset,
            index = index,
            rimY = rimY,
            accent = accent,
            accentSecondary = accentSecondary,
            success = success,
        )
    }

    val body = Path().apply {
        moveTo(cx - topWidth / 2f, rimY)
        lineTo(cx + topWidth / 2f, rimY)
        lineTo(cx + bottomWidth / 2f, bottomY - h * 0.040f)
        quadraticBezierTo(
            x1 = cx + bottomWidth / 2f,
            y1 = bottomY,
            x2 = cx + bottomWidth / 2f - w * 0.038f,
            y2 = bottomY,
        )
        lineTo(cx - bottomWidth / 2f + w * 0.038f, bottomY)
        quadraticBezierTo(
            x1 = cx - bottomWidth / 2f,
            y1 = bottomY,
            x2 = cx - bottomWidth / 2f,
            y2 = bottomY - h * 0.040f,
        )
        close()
    }
    drawPath(body, card)
    drawPath(
        path = body,
        color = accent.copy(alpha = 0.58f),
        style = Stroke(width = 1.2.dp.toPx()),
    )

    // Woven lines, clipped so they follow the taper instead of spilling out.
    clipPath(body) {
        val weaveColor = accent.copy(alpha = 0.18f)
        listOf(0.065f, 0.130f, 0.195f).forEach { fraction ->
            val y = rimY + h * fraction
            drawLine(
                color = weaveColor,
                start = Offset(cx - topWidth / 2f, y),
                end = Offset(cx + topWidth / 2f, y),
                strokeWidth = 1.dp.toPx(),
            )
        }
        listOf(-0.23f, 0f, 0.23f).forEach { fraction ->
            drawLine(
                color = weaveColor.copy(alpha = 0.12f),
                start = Offset(cx + topWidth * fraction, rimY + h * 0.02f),
                end = Offset(cx + bottomWidth * fraction, bottomY - h * 0.035f),
                strokeWidth = 1.dp.toPx(),
            )
        }
    }

    // Front rim catches the light, matching the accent language of the app.
    val rimInset = w * 0.015f
    drawRoundRect(
        color = accentSecondary.copy(alpha = 0.88f),
        topLeft = Offset(cx - topWidth / 2f - rimInset, rimY - h * 0.020f),
        size = Size(topWidth + rimInset * 2f, h * 0.052f),
        cornerRadius = CornerRadius(h * 0.026f),
    )
    drawLine(
        color = Color.White.copy(alpha = 0.28f),
        start = Offset(cx - topWidth / 2f, rimY - h * 0.014f),
        end = Offset(cx + topWidth / 2f, rimY - h * 0.014f),
        strokeWidth = 1.dp.toPx(),
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawFallingFileCard(
    progress: Float,
    offset: Float,
    index: Int,
    rimY: Float,
    accent: Color,
    accentSecondary: Color,
    success: Color,
) {
    val phase = (progress + offset) % 1f
    val fadeIn = (phase / 0.08f).coerceAtMost(1f)
    val fadeOut = if (phase < 0.74f) 1f else ((1f - phase) / 0.26f).coerceIn(0f, 1f)
    val alpha = fadeIn * fadeOut
    if (alpha <= 0.01f) return

    val w = size.width
    val h = size.height
    val cx = w / 2f
    val fall = (phase / 0.80f).coerceIn(0f, 1f)
    val eased = fall * fall
    val cardWidth = w * 0.145f
    val cardHeight = cardWidth * 1.22f
    val startY = h * 0.10f
    val landY = rimY - cardHeight * 0.15f
    val y = startY + (landY - startY) * eased
    val lane = (index - 1) * w * 0.13f
    val x = cx + lane * (1f - eased * 0.65f) +
        sin((phase + index * 0.19f) * BASKET_TWO_PI) * w * 0.018f
    val rotation = -14f + phase * 26f + index * 3f
    val tint = when (index % 3) {
        0 -> accent
        1 -> accentSecondary
        else -> success
    }

    withTransform({
        translate(left = x - cardWidth / 2f, top = y - cardHeight / 2f)
        rotate(degrees = rotation, pivot = Offset(cardWidth / 2f, cardHeight / 2f))
    }) {
        drawRoundRect(
            color = tint.copy(alpha = alpha * 0.94f),
            topLeft = Offset.Zero,
            size = Size(cardWidth, cardHeight),
            cornerRadius = CornerRadius(cardWidth * 0.16f),
        )
        // Folded corner.
        val fold = cardWidth * 0.30f
        val folded = Path().apply {
            moveTo(cardWidth - fold, 0f)
            lineTo(cardWidth, fold)
            lineTo(cardWidth - fold, fold)
            close()
        }
        drawPath(folded, Color.White.copy(alpha = alpha * 0.32f))
        drawLine(
            color = Color.White.copy(alpha = alpha * 0.72f),
            start = Offset(cardWidth * 0.20f, cardHeight * 0.43f),
            end = Offset(cardWidth * 0.78f, cardHeight * 0.43f),
            strokeWidth = 1.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = Color.White.copy(alpha = alpha * 0.52f),
            start = Offset(cardWidth * 0.20f, cardHeight * 0.63f),
            end = Offset(cardWidth * 0.64f, cardHeight * 0.63f),
            strokeWidth = 1.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}
