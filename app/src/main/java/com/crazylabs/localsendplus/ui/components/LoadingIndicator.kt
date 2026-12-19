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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crazylabs.localsendplus.ui.theme.AppTheme

/**
 * A small, quiet activity indicator for work that has no measurable percent
 * (opening a file, connecting to a peer). One muted track and a single accent
 * arc; it holds still in Simple UI mode instead of spinning.
 */
@Composable
fun AppSpinner(
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    color: Color = AppTheme.colors.accent,
    strokeWidth: Dp = 2.5.dp,
) {
    val rotation = if (AppTheme.simpleUi) {
        null
    } else {
        val transition = rememberInfiniteTransition(label = "appSpinner")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 950, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "appSpinnerAngle",
        )
    }
    Canvas(modifier = modifier.size(size)) {
        val stroke = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
        drawCircle(color = color.copy(alpha = 0.20f), style = stroke)
        drawArc(
            color = color,
            startAngle = (rotation?.value ?: 0f) - 90f,
            sweepAngle = 100f,
            useCenter = false,
            style = stroke,
        )
    }
}
