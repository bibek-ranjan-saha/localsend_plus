package com.crazylabs.localsendplus.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.crazylabs.localsendplus.ui.theme.AppTheme
import kotlin.math.cos
import kotlin.math.sin

/** The dots travel toward the device on receive and away on send. Only the
 * canvas redraws during motion. Actual completion is shown by the progress bar. */
@Composable
internal fun TransferVisual(
    icon: AppIconKind,
    size: Dp,
    moving: Boolean = false,
) {
    val tint = AppTheme.colors.accent
    val phase = if (moving && !AppTheme.simpleUi) {
        rememberInfiniteTransition(label = "transfer").animateFloat(
            0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "signal",
        )
    } else null
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val unit = this.size.width
            val line = Stroke(1.dp.toPx())
            for (i in 0..4) {
                val radius = unit * (0.28f + i * 0.13f)
                drawCircle(tint.copy(alpha = 0.32f - i * 0.065f), radius, style = line)
            }
            repeat(6) { i ->
                val angle = i * Math.PI / 3 + 0.38
                val axis = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                val t = ((phase?.value ?: 0f) + i * 0.38f) % 1f
                val distance = if (icon == AppIconKind.SEND) t else 1f - t
                val position = center + axis * (unit * (0.23f + 0.52f * distance))
                val intensity = sin(t * Math.PI).toFloat()
                drawCircle(tint.copy(alpha = intensity * 0.18f), unit * 0.055f, position)
                drawCircle(tint.copy(alpha = intensity), unit * 0.024f, position)
            }
            drawCircle(tint.copy(alpha = 0.16f), unit * 0.22f)
            drawCircle(tint, unit * 0.22f, style = line)
        }
        AppIcon(icon, tint, size = size * 0.24f)
    }
}
