package com.crazylabs.localsendplus.ui.home

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.crazylabs.localsendplus.ui.theme.AppColors

/** Cache the artwork separately from the controls and transfer animations. */
internal fun Modifier.homeBackdrop(colors: AppColors, compact: Boolean) = drawWithCache {
    val w = size.width * if (compact) 1.12f else 0.64f
    val h = if (compact) 308.dp.toPx() else 360.dp.toPx()
    val tint = colors.accent
    val glow = Brush.radialGradient(
        listOf(tint.copy(alpha = if (colors.isLight) 0.13f else 0.19f), Color.Transparent),
        center = Offset(w * 0.66f, h * 0.20f), radius = w * 0.61f,
    )
    val lines = Brush.horizontalGradient(
        0f to Color.Transparent, 0.53f to tint.copy(alpha = 0.03f),
        0.76f to tint.copy(alpha = if (colors.isLight) 0.18f else 0.29f), 1f to Color.Transparent,
        endX = w,
    )
    val contours = Path().apply {
        for (i in 0..24) {
            val t = i / 24f
            moveTo(0f, h * (0.15f + 0.48f * t))
            cubicTo(
                w * 0.54f, h * (1.12f - 0.45f * t),
                w * (0.68f - t * 0.16f), h * (-0.46f + 1.32f * t),
                w, h * (-0.27f + t * 0.46f),
            )
        }
    }
    val stroke = Stroke(0.85.dp.toPx())
    onDrawBehind {
        scale(if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, 1f) {
            drawRect(glow)
            drawPath(contours, lines, style = stroke)
        }
    }
}
