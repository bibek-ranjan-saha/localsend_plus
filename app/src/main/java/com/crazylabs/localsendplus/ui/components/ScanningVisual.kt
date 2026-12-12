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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.ui.theme.AppTheme
import kotlin.math.cos
import kotlin.math.sin

/**
 * Clean flat radar scope (zero gradients) drawn on a single Canvas.
 */
@Composable
fun ScanningVisual(
    modifier: Modifier = Modifier,
    size: Dp = 176.dp,
    active: Boolean = true,
) {
    val colors = AppTheme.colors
    val desc = stringResource(R.string.scanning)
    val sweep = if (AppTheme.simpleUi || !active) {
        0.12f
    } else {
        val transition = rememberInfiniteTransition(label = "scan")
        val s by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "sweep",
        )
        s
    }

    val accent = colors.accent
    val ringColor = colors.cardBorder
    val dialFill = colors.surface
    val sweepAngle = sweep * 360f

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = desc },
    ) {
        val r = this.size.minDimension * 0.44f
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val topLeft = Offset(center.x - r, center.y - r)
        val dialSize = Size(r * 2f, r * 2f)

        drawCircle(color = dialFill, radius = r, center = center)
        drawCircle(color = ringColor, radius = r, center = center, style = Stroke(1.5.dp.toPx()))
        drawCircle(color = ringColor.copy(alpha = 0.55f), radius = r * 0.66f, center = center, style = Stroke(1.dp.toPx()))
        drawCircle(color = ringColor.copy(alpha = 0.4f), radius = r * 0.34f, center = center, style = Stroke(1.dp.toPx()))

        drawLine(ringColor.copy(alpha = 0.45f), Offset(center.x - r, center.y), Offset(center.x + r, center.y), 1.dp.toPx())
        drawLine(ringColor.copy(alpha = 0.45f), Offset(center.x, center.y - r), Offset(center.x, center.y + r), 1.dp.toPx())

        if (active) {
            drawArc(
                color = accent.copy(alpha = 0.14f),
                startAngle = sweepAngle - 48f,
                sweepAngle = 48f,
                useCenter = true,
                topLeft = topLeft,
                size = dialSize,
            )
            val rad = Math.toRadians(sweepAngle.toDouble())
            val tip = Offset(center.x + (r * cos(rad)).toFloat(), center.y + (r * sin(rad)).toFloat())
            drawLine(accent, center, tip, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
        }

        drawCircle(color = if (active) accent else colors.textMuted, radius = 4.dp.toPx(), center = center)
    }
}
