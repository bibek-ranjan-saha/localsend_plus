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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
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
import kotlin.math.PI
import kotlin.math.cos

/**
 * Clean circular receiving indicator (zero gradients) matching [ScanningVisual] geometry.
 */
@Composable
fun ReceivingBasketVisual(
    modifier: Modifier = Modifier,
    size: Dp = 108.dp,
) {
    val colors = AppTheme.colors
    val simpleUi = AppTheme.simpleUi
    val desc = stringResource(R.string.notif_incoming_title)
    val progress: Float = if (simpleUi) {
        0.5f
    } else {
        val transition = rememberInfiniteTransition(label = "receive-badge")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "receive-cycle",
        )
        p
    }

    val accent = colors.accent
    val ringColor = colors.cardBorder
    val badgeFill = colors.surface
    val arrowHead = remember { Path() }
    val dockPath = remember { Path() }

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = desc },
    ) {
        drawReceiverBadge(
            progress = progress,
            animated = !simpleUi,
            accent = accent,
            ringColor = ringColor,
            badgeFill = badgeFill,
            arrowHead = arrowHead,
            dockPath = dockPath,
        )
    }
}

private fun DrawScope.drawReceiverBadge(
    progress: Float,
    animated: Boolean,
    accent: Color,
    ringColor: Color,
    badgeFill: Color,
    arrowHead: Path,
    dockPath: Path,
) {
    val r = size.minDimension * 0.44f
    val center = Offset(size.width / 2f, size.height / 2f)
    val topLeft = Offset(center.x - r, center.y - r)
    val dialSize = Size(r * 2f, r * 2f)
    val outerStroke = 1.5.dp.toPx()

    // Base dial matching ScanningVisual proportions
    drawCircle(color = badgeFill, radius = r, center = center)
    drawCircle(color = ringColor, radius = r, center = center, style = Stroke(outerStroke))

    // Active rotating rim arc
    drawArc(
        color = accent,
        startAngle = progress * 360f - 90f,
        sweepAngle = 88f,
        useCenter = false,
        topLeft = topLeft,
        size = dialSize,
        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
    )

    // Smoothly gliding downward transfer arrow settling toward rounded dock
    val glide = if (animated) ((1f - cos(progress * 2.0 * PI)) / 2.0).toFloat() else 0.5f
    val glyphStroke = 2.2.dp.toPx()
    val arrowSpan = r * 0.34f
    val arrowShift = (glide - 0.5f) * (r * 0.14f)
    val arrowTopY = center.y - arrowSpan * 0.85f + arrowShift
    val arrowTipY = center.y + arrowSpan * 0.35f + arrowShift
    val wingW = r * 0.22f
    val wingH = r * 0.19f

    drawLine(
        color = accent,
        start = Offset(center.x, arrowTopY),
        end = Offset(center.x, arrowTipY),
        strokeWidth = glyphStroke,
        cap = StrokeCap.Round,
    )
    arrowHead.reset()
    arrowHead.moveTo(center.x - wingW, arrowTipY - wingH)
    arrowHead.lineTo(center.x, arrowTipY)
    arrowHead.lineTo(center.x + wingW, arrowTipY - wingH)
    drawPath(arrowHead, color = accent, style = Stroke(width = glyphStroke, cap = StrokeCap.Round, join = StrokeJoin.Round))

    // Smooth rounded dock tray beneath arrow
    val trayHalfW = r * 0.36f
    val trayTopY = center.y + r * 0.18f
    val trayBottomY = center.y + r * 0.40f
    val corner = r * 0.10f
    dockPath.reset()
    dockPath.moveTo(center.x - trayHalfW, trayTopY)
    dockPath.lineTo(center.x - trayHalfW, trayBottomY - corner)
    dockPath.quadraticTo(center.x - trayHalfW, trayBottomY, center.x - trayHalfW + corner, trayBottomY)
    dockPath.lineTo(center.x + trayHalfW - corner, trayBottomY)
    dockPath.quadraticTo(center.x + trayHalfW, trayBottomY, center.x + trayHalfW, trayBottomY - corner)
    dockPath.lineTo(center.x + trayHalfW, trayTopY)
    drawPath(
        path = dockPath,
        color = accent.copy(alpha = 0.85f + 0.15f * glide),
        style = Stroke(width = glyphStroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}
