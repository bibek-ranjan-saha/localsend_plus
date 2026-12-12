package com.crazylabs.localsendplus.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Hand-drawn vector icons.
 *
 * Drawn with Canvas rather than shipped as image assets: it costs nothing in
 * APK size, scales crisply on any TV, and takes its colour from the active
 * theme (including the user's accent), which keeps the app looking deliberate
 * instead of assembled from mismatched clip-art.
 */
enum class AppIconKind {
    TV, PHONE, DESKTOP, FOLDER, FILE, IMAGE, VIDEO, MUSIC, SEND, RECEIVE, LINK, SLIDERS,
    DOCUMENT, CLOCK, STORAGE, TRASH, SEARCH, CLEAN,
}

@Composable
fun AppIcon(
    kind: AppIconKind,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val stroke = Stroke(
            width = this.size.minDimension * 0.085f,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        )
        when (kind) {
            AppIconKind.TV -> drawTv(tint, stroke)
            AppIconKind.PHONE -> drawPhone(tint, stroke)
            AppIconKind.DESKTOP -> drawDesktop(tint, stroke)
            AppIconKind.FOLDER -> drawFolder(tint, stroke)
            AppIconKind.FILE -> drawFile(tint, stroke)
            AppIconKind.IMAGE -> drawImageIcon(tint, stroke)
            AppIconKind.VIDEO -> drawVideoIcon(tint, stroke)
            AppIconKind.MUSIC -> drawMusicIcon(tint, stroke)
            AppIconKind.SEND -> drawSend(tint, stroke)
            AppIconKind.RECEIVE -> drawReceive(tint, stroke)
            AppIconKind.LINK -> drawLink(tint, stroke)
            AppIconKind.SLIDERS -> drawSliders(tint, stroke)
            AppIconKind.DOCUMENT -> drawFile(tint, stroke)
            AppIconKind.CLOCK -> drawClock(tint, stroke)
            AppIconKind.STORAGE -> drawStorage(tint, stroke)
            AppIconKind.TRASH -> drawTrash(tint, stroke)
            AppIconKind.SEARCH -> drawSearch(tint, stroke)
            AppIconKind.CLEAN -> drawClean(tint, stroke)
        }
    }
}

private fun DrawScope.roundRect(
    left: Float, top: Float, right: Float, bottom: Float,
    radius: Float, color: Color, stroke: Stroke,
) = drawRoundRect(
    color = color,
    topLeft = Offset(left, top),
    size = Size(right - left, bottom - top),
    cornerRadius = CornerRadius(radius, radius),
    style = stroke,
)

private fun DrawScope.drawTv(tint: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    roundRect(0.06f * w, 0.12f * h, 0.94f * w, 0.72f * h, 0.09f * w, tint, stroke)
    drawLine(tint, Offset(0.5f * w, 0.72f * h), Offset(0.5f * w, 0.88f * h), stroke.width, StrokeCap.Round)
    drawLine(tint, Offset(0.30f * w, 0.88f * h), Offset(0.70f * w, 0.88f * h), stroke.width, StrokeCap.Round)
}

private fun DrawScope.drawPhone(tint: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    roundRect(0.30f * w, 0.05f * h, 0.70f * w, 0.95f * h, 0.10f * w, tint, stroke)
    drawLine(tint, Offset(0.43f * w, 0.85f * h), Offset(0.57f * w, 0.85f * h), stroke.width, StrokeCap.Round)
}

private fun DrawScope.drawDesktop(tint: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    roundRect(0.08f * w, 0.16f * h, 0.92f * w, 0.66f * h, 0.06f * w, tint, stroke)
    drawLine(tint, Offset(0.5f * w, 0.66f * h), Offset(0.5f * w, 0.84f * h), stroke.width, StrokeCap.Round)
    drawLine(tint, Offset(0.26f * w, 0.86f * h), Offset(0.74f * w, 0.86f * h), stroke.width, StrokeCap.Round)
}

private fun DrawScope.drawFolder(tint: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val path = Path().apply {
        moveTo(0.08f * w, 0.82f * h)
        lineTo(0.08f * w, 0.24f * h)
        lineTo(0.42f * w, 0.24f * h)
        lineTo(0.52f * w, 0.38f * h)
        lineTo(0.92f * w, 0.38f * h)
        lineTo(0.92f * w, 0.82f * h)
        close()
    }
    drawPath(path, tint, style = stroke)
}

private fun DrawScope.drawFile(tint: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val path = Path().apply {
        moveTo(0.22f * w, 0.08f * h)
        lineTo(0.60f * w, 0.08f * h)
        lineTo(0.80f * w, 0.30f * h)
        lineTo(0.80f * w, 0.92f * h)
        lineTo(0.22f * w, 0.92f * h)
        close()
    }
    drawPath(path, tint, style = stroke)
    drawLine(tint, Offset(0.60f * w, 0.08f * h), Offset(0.60f * w, 0.30f * h), stroke.width * 0.8f, StrokeCap.Round)
    drawLine(tint, Offset(0.60f * w, 0.30f * h), Offset(0.80f * w, 0.30f * h), stroke.width * 0.8f, StrokeCap.Round)
    drawLine(tint, Offset(0.34f * w, 0.56f * h), Offset(0.68f * w, 0.56f * h), stroke.width * 0.8f, StrokeCap.Round)
    drawLine(tint, Offset(0.34f * w, 0.72f * h), Offset(0.68f * w, 0.72f * h), stroke.width * 0.8f, StrokeCap.Round)
}

private fun DrawScope.drawImageIcon(tint: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    roundRect(0.08f * w, 0.12f * h, 0.92f * w, 0.88f * h, 0.08f * w, tint, stroke)
    drawCircle(tint, radius = 0.075f * w, center = Offset(0.32f * w, 0.33f * h))
    val mountains = Path().apply {
        moveTo(0.17f * w, 0.76f * h)
        lineTo(0.40f * w, 0.50f * h)
        lineTo(0.56f * w, 0.66f * h)
        lineTo(0.67f * w, 0.56f * h)
        lineTo(0.84f * w, 0.76f * h)
    }
    drawPath(mountains, tint, style = stroke)
}

private fun DrawScope.drawVideoIcon(tint: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    roundRect(0.08f * w, 0.18f * h, 0.92f * w, 0.82f * h, 0.08f * w, tint, stroke)
    val play = Path().apply {
        moveTo(0.42f * w, 0.35f * h)
        lineTo(0.42f * w, 0.65f * h)
        lineTo(0.66f * w, 0.50f * h)
        close()
    }
    drawPath(play, tint)
}

private fun DrawScope.drawMusicIcon(tint: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    drawCircle(tint, radius = 0.11f * w, center = Offset(0.30f * w, 0.74f * h))
    drawCircle(tint, radius = 0.11f * w, center = Offset(0.65f * w, 0.64f * h))
    drawLine(tint, Offset(0.40f * w, 0.72f * h), Offset(0.40f * w, 0.28f * h), stroke.width, StrokeCap.Round)
    drawLine(tint, Offset(0.75f * w, 0.62f * h), Offset(0.75f * w, 0.18f * h), stroke.width, StrokeCap.Round)
    drawLine(tint, Offset(0.40f * w, 0.28f * h), Offset(0.75f * w, 0.18f * h), stroke.width, StrokeCap.Round)
}

/**
 * The app's favourite mark. A drawn star keeps its weight and join style
 * consistent with the rest of the icon set; the old text glyph changed shape
 * with the font and read as punctuation on a TV.
 */
@Composable
fun FavoriteStar(
    filled: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val outer = this.size.minDimension * 0.43f
        val inner = outer * 0.44f
        val star = Path()
        repeat(10) { index ->
            val angle = (-Math.PI / 2.0 + index * Math.PI / 5.0).toFloat()
            val radius = if (index % 2 == 0) outer else inner
            val x = cx + radius * kotlin.math.cos(angle)
            val y = cy + radius * kotlin.math.sin(angle)
            if (index == 0) star.moveTo(x, y) else star.lineTo(x, y)
        }
        star.close()
        if (filled) {
            drawPath(star, tint)
        } else {
            drawPath(
                star,
                tint,
                style = Stroke(
                    width = this.size.minDimension * 0.10f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
}

private fun DrawScope.drawSend(tint: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    drawLine(tint, Offset(0.20f * w, 0.80f * h), Offset(0.80f * w, 0.20f * h), stroke.width, StrokeCap.Round)
    drawLine(tint, Offset(0.44f * w, 0.20f * h), Offset(0.80f * w, 0.20f * h), stroke.width, StrokeCap.Round)
    drawLine(tint, Offset(0.80f * w, 0.20f * h), Offset(0.80f * w, 0.56f * h), stroke.width, StrokeCap.Round)
}

private fun DrawScope.drawReceive(tint: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    drawLine(tint, Offset(0.80f * w, 0.18f * h), Offset(0.26f * w, 0.72f * h), stroke.width, StrokeCap.Round)
    drawLine(tint, Offset(0.26f * w, 0.40f * h), Offset(0.26f * w, 0.72f * h), stroke.width, StrokeCap.Round)
    drawLine(tint, Offset(0.26f * w, 0.72f * h), Offset(0.58f * w, 0.72f * h), stroke.width, StrokeCap.Round)
    drawLine(tint, Offset(0.14f * w, 0.88f * h), Offset(0.86f * w, 0.88f * h), stroke.width, StrokeCap.Round)
}

private fun DrawScope.drawLink(tint: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    roundRect(0.10f * w, 0.36f * h, 0.56f * w, 0.64f * h, 0.14f * w, tint, stroke)
    roundRect(0.44f * w, 0.36f * h, 0.90f * w, 0.64f * h, 0.14f * w, tint, stroke)
}

/** Three sliders — reads as "settings" without needing a gear path. */
private fun DrawScope.drawSliders(tint: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    val rows = listOf(0.24f to 0.66f, 0.50f to 0.36f, 0.76f to 0.56f)
    rows.forEach { (y, knobX) ->
        drawLine(
            color = tint,
            start = Offset(0.14f * w, y * h),
            end = Offset(0.86f * w, y * h),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = tint,
            radius = 0.13f * w,
            center = Offset(knobX * w, y * h),
        )
    }
}

private fun DrawScope.drawClock(tint: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    drawCircle(tint, radius = 0.40f * size.minDimension, center = Offset(0.5f * w, 0.5f * h), style = stroke)
    drawLine(tint, Offset(0.5f * w, 0.28f * h), Offset(0.5f * w, 0.52f * h), stroke.width, StrokeCap.Round)
    drawLine(tint, Offset(0.5f * w, 0.52f * h), Offset(0.68f * w, 0.62f * h), stroke.width, StrokeCap.Round)
}

private fun DrawScope.drawStorage(tint: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    roundRect(0.10f * w, 0.18f * h, 0.90f * w, 0.46f * h, 0.08f * w, tint, stroke)
    roundRect(0.10f * w, 0.54f * h, 0.90f * w, 0.82f * h, 0.08f * w, tint, stroke)
    drawCircle(tint, radius = 0.045f * w, center = Offset(0.26f * w, 0.32f * h))
    drawCircle(tint, radius = 0.045f * w, center = Offset(0.26f * w, 0.68f * h))
    drawLine(tint, Offset(0.54f * w, 0.32f * h), Offset(0.76f * w, 0.32f * h), stroke.width * 0.85f, StrokeCap.Round)
    drawLine(tint, Offset(0.54f * w, 0.68f * h), Offset(0.76f * w, 0.68f * h), stroke.width * 0.85f, StrokeCap.Round)
}

private fun DrawScope.drawTrash(tint: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    drawLine(tint, Offset(0.16f * w, 0.26f * h), Offset(0.84f * w, 0.26f * h), stroke.width, StrokeCap.Round)
    drawLine(tint, Offset(0.38f * w, 0.14f * h), Offset(0.62f * w, 0.14f * h), stroke.width, StrokeCap.Round)
    val body = Path().apply {
        moveTo(0.24f * w, 0.26f * h)
        lineTo(0.30f * w, 0.86f * h)
        lineTo(0.70f * w, 0.86f * h)
        lineTo(0.76f * w, 0.26f * h)
    }
    drawPath(body, tint, style = stroke)
    drawLine(tint, Offset(0.42f * w, 0.42f * h), Offset(0.42f * w, 0.72f * h), stroke.width * 0.8f, StrokeCap.Round)
    drawLine(tint, Offset(0.58f * w, 0.42f * h), Offset(0.58f * w, 0.72f * h), stroke.width * 0.8f, StrokeCap.Round)
}

private fun DrawScope.drawSearch(tint: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    drawCircle(tint, radius = 0.29f * size.minDimension, center = Offset(0.43f * w, 0.43f * h), style = stroke)
    drawLine(tint, Offset(0.65f * w, 0.65f * h), Offset(0.86f * w, 0.86f * h), stroke.width, StrokeCap.Round)
}

private fun DrawScope.drawClean(tint: Color, stroke: Stroke) {
    val w = size.width
    val h = size.height
    // Four-point sparkle + smaller secondary sparkle
    val main = Path().apply {
        moveTo(0.44f * w, 0.12f * h)
        lineTo(0.53f * w, 0.41f * h)
        lineTo(0.82f * w, 0.50f * h)
        lineTo(0.53f * w, 0.59f * h)
        lineTo(0.44f * w, 0.88f * h)
        lineTo(0.35f * w, 0.59f * h)
        lineTo(0.06f * w, 0.50f * h)
        lineTo(0.35f * w, 0.41f * h)
        close()
    }
    drawPath(main, tint, style = stroke)
    drawLine(tint, Offset(0.78f * w, 0.14f * h), Offset(0.78f * w, 0.30f * h), stroke.width * 0.8f, StrokeCap.Round)
    drawLine(tint, Offset(0.70f * w, 0.22f * h), Offset(0.86f * w, 0.22f * h), stroke.width * 0.8f, StrokeCap.Round)
}

/** Maps a LocalSend device type to the closest icon. */
fun iconForDeviceType(deviceType: String): AppIconKind = when (deviceType.lowercase()) {
    "mobile" -> AppIconKind.PHONE
    "desktop" -> AppIconKind.DESKTOP
    "tv" -> AppIconKind.TV
    else -> AppIconKind.LINK
}
