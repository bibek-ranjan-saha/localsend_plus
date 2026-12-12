package com.crazylabs.localsendplus.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.ui.theme.AppTheme

private val fileOffsets = floatArrayOf(0f, 0.5f)

/**
 * Calm, monochrome-led inbox tray animation showing files arriving cleanly.
 */
@Composable
fun ReceivingBasketVisual(
    modifier: Modifier = Modifier,
    size: Dp = 108.dp,
) {
    val colors = AppTheme.colors
    val desc = stringResource(R.string.notif_incoming_title)
    val progress: Float = if (AppTheme.simpleUi) {
        0.55f
    } else {
        val transition = rememberInfiniteTransition(label = "receive-tray")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "tray-drop",
        )
        p
    }

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = desc },
    ) {
        drawInboxScene(
            progress = progress,
            accent = colors.accent,
            border = colors.textSecondary.copy(alpha = 0.65f),
            trayFill = colors.surface,
            line = colors.textMuted,
        )
    }
}

private fun DrawScope.drawInboxScene(
    progress: Float,
    accent: Color,
    border: Color,
    trayFill: Color,
    line: Color,
) {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)

    // Minimal descending document cards (single muted accent + neutral outline)
    for (offset in fileOffsets) {
        val phase = (progress + offset) % 1f
        val fadeIn = (phase / 0.14f).coerceAtMost(1f)
        val fadeOut = if (phase < 0.68f) 1f else ((1f - phase) / 0.32f).coerceIn(0f, 1f)
        val alpha = fadeIn * fadeOut
        if (alpha <= 0.01f) continue

        val eased = 1f - (1f - phase) * (1f - phase)
        val cardW = w * 0.22f
        val cardH = cardW * 1.24f
        val y = h * 0.14f + (h * 0.56f - h * 0.14f) * eased
        val topLeft = Offset(cx - cardW / 2f, y - cardH / 2f)

        drawRoundRect(
            color = trayFill.copy(alpha = alpha),
            topLeft = topLeft,
            size = Size(cardW, cardH),
            cornerRadius = CornerRadius(cardW * 0.16f),
        )
        drawRoundRect(
            color = accent.copy(alpha = alpha * 0.85f),
            topLeft = topLeft,
            size = Size(cardW, cardH),
            cornerRadius = CornerRadius(cardW * 0.16f),
            style = stroke,
        )
        drawLine(
            color = line.copy(alpha = alpha * 0.6f),
            start = Offset(topLeft.x + cardW * 0.25f, topLeft.y + cardH * 0.42f),
            end = Offset(topLeft.x + cardW * 0.75f, topLeft.y + cardH * 0.42f),
            strokeWidth = 1.4.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = line.copy(alpha = alpha * 0.4f),
            start = Offset(topLeft.x + cardW * 0.25f, topLeft.y + cardH * 0.62f),
            end = Offset(topLeft.x + cardW * 0.62f, topLeft.y + cardH * 0.62f),
            strokeWidth = 1.4.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }

    // Clean flat geometric inbox tray
    val trayLeft = w * 0.20f
    val trayRight = w * 0.80f
    val trayTop = h * 0.58f
    val trayBottom = h * 0.84f
    val notchW = w * 0.16f
    val notchDepth = h * 0.08f
    val trayPath = Path().apply {
        moveTo(trayLeft, trayTop)
        lineTo(cx - notchW / 2f, trayTop)
        lineTo(cx - notchW * 0.34f, trayTop + notchDepth)
        lineTo(cx + notchW * 0.34f, trayTop + notchDepth)
        lineTo(cx + notchW / 2f, trayTop)
        lineTo(trayRight, trayTop)
        lineTo(trayRight, trayBottom)
        lineTo(trayLeft, trayBottom)
        close()
    }
    drawPath(trayPath, color = trayFill)
    drawPath(trayPath, color = border, style = stroke)
}
