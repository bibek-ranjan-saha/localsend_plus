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
import kotlin.math.cos
import kotlin.math.sin

enum class AppIconKind {
    TV, PHONE, DESKTOP, FOLDER, FILE, IMAGE, VIDEO, MUSIC, SEND, RECEIVE, LINK,
    STORAGE, TRASH, CLEAN, HOME, SETTINGS, BACK, SEARCH, SELECT, CLOSE,
}

@Composable
fun AppIcon(
    kind: AppIconKind,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    Canvas(modifier = modifier.size(size)) {
        val stroke = Stroke(width = this.size.minDimension * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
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
            AppIconKind.STORAGE -> drawStorage(tint, stroke)
            AppIconKind.TRASH -> drawTrash(tint, stroke)
            AppIconKind.CLEAN -> drawClean(tint, stroke)
            AppIconKind.HOME -> drawHome(tint, stroke)
            AppIconKind.SETTINGS -> drawSettings(tint, stroke)
            AppIconKind.BACK -> drawBack(tint, stroke)
            AppIconKind.SEARCH -> drawSearch(tint, stroke)
            AppIconKind.SELECT -> drawSelect(tint, stroke)
            AppIconKind.CLOSE -> drawClose(tint, stroke)
        }
    }
}

private fun DrawScope.roundRect(l: Float, t: Float, r: Float, b: Float, rad: Float, c: Color, s: Stroke) =
    drawRoundRect(c, Offset(l, t), Size(r - l, b - t), CornerRadius(rad, rad), style = s)

private fun DrawScope.drawTv(tint: Color, s: Stroke) {
    val w = size.width; val h = size.height
    roundRect(0.06f * w, 0.12f * h, 0.94f * w, 0.72f * h, 0.09f * w, tint, s)
    drawLine(tint, Offset(0.5f * w, 0.72f * h), Offset(0.5f * w, 0.88f * h), s.width, StrokeCap.Round)
    drawLine(tint, Offset(0.30f * w, 0.88f * h), Offset(0.70f * w, 0.88f * h), s.width, StrokeCap.Round)
}

private fun DrawScope.drawPhone(tint: Color, s: Stroke) {
    val w = size.width; val h = size.height
    roundRect(0.30f * w, 0.05f * h, 0.70f * w, 0.95f * h, 0.10f * w, tint, s)
    drawLine(tint, Offset(0.43f * w, 0.85f * h), Offset(0.57f * w, 0.85f * h), s.width, StrokeCap.Round)
}

private fun DrawScope.drawDesktop(tint: Color, s: Stroke) {
    val w = size.width; val h = size.height
    roundRect(0.08f * w, 0.16f * h, 0.92f * w, 0.66f * h, 0.06f * w, tint, s)
    drawLine(tint, Offset(0.5f * w, 0.66f * h), Offset(0.5f * w, 0.84f * h), s.width, StrokeCap.Round)
    drawLine(tint, Offset(0.26f * w, 0.86f * h), Offset(0.74f * w, 0.86f * h), s.width, StrokeCap.Round)
}

private fun DrawScope.drawFolder(tint: Color, s: Stroke) {
    val w = size.width; val h = size.height
    drawPath(Path().apply {
        moveTo(0.08f * w, 0.82f * h); lineTo(0.08f * w, 0.24f * h); lineTo(0.42f * w, 0.24f * h)
        lineTo(0.52f * w, 0.38f * h); lineTo(0.92f * w, 0.38f * h); lineTo(0.92f * w, 0.82f * h); close()
    }, tint, style = s)
}

private fun DrawScope.drawFile(tint: Color, s: Stroke) {
    val w = size.width; val h = size.height
    drawPath(Path().apply {
        moveTo(0.22f * w, 0.08f * h); lineTo(0.60f * w, 0.08f * h); lineTo(0.80f * w, 0.30f * h)
        lineTo(0.80f * w, 0.92f * h); lineTo(0.22f * w, 0.92f * h); close()
    }, tint, style = s)
    drawLine(tint, Offset(0.60f * w, 0.08f * h), Offset(0.60f * w, 0.30f * h), s.width * 0.8f, StrokeCap.Round)
    drawLine(tint, Offset(0.60f * w, 0.30f * h), Offset(0.80f * w, 0.30f * h), s.width * 0.8f, StrokeCap.Round)
    drawLine(tint, Offset(0.34f * w, 0.56f * h), Offset(0.68f * w, 0.56f * h), s.width * 0.8f, StrokeCap.Round)
    drawLine(tint, Offset(0.34f * w, 0.72f * h), Offset(0.68f * w, 0.72f * h), s.width * 0.8f, StrokeCap.Round)
}

private fun DrawScope.drawImageIcon(tint: Color, s: Stroke) {
    val w = size.width; val h = size.height
    roundRect(0.08f * w, 0.12f * h, 0.92f * w, 0.88f * h, 0.08f * w, tint, s)
    drawCircle(tint, radius = 0.075f * w, center = Offset(0.32f * w, 0.33f * h))
    drawPath(Path().apply {
        moveTo(0.17f * w, 0.76f * h); lineTo(0.40f * w, 0.50f * h); lineTo(0.56f * w, 0.66f * h)
        lineTo(0.67f * w, 0.56f * h); lineTo(0.84f * w, 0.76f * h)
    }, tint, style = s)
}

private fun DrawScope.drawVideoIcon(tint: Color, s: Stroke) {
    val w = size.width; val h = size.height
    roundRect(0.08f * w, 0.18f * h, 0.92f * w, 0.82f * h, 0.08f * w, tint, s)
    drawPath(Path().apply { moveTo(0.42f * w, 0.35f * h); lineTo(0.42f * w, 0.65f * h); lineTo(0.66f * w, 0.50f * h); close() }, tint)
}

private fun DrawScope.drawMusicIcon(tint: Color, s: Stroke) {
    val w = size.width; val h = size.height
    drawCircle(tint, radius = 0.11f * w, center = Offset(0.30f * w, 0.74f * h))
    drawCircle(tint, radius = 0.11f * w, center = Offset(0.65f * w, 0.64f * h))
    drawLine(tint, Offset(0.40f * w, 0.72f * h), Offset(0.40f * w, 0.28f * h), s.width, StrokeCap.Round)
    drawLine(tint, Offset(0.75f * w, 0.62f * h), Offset(0.75f * w, 0.18f * h), s.width, StrokeCap.Round)
    drawLine(tint, Offset(0.40f * w, 0.28f * h), Offset(0.75f * w, 0.18f * h), s.width, StrokeCap.Round)
}

private fun DrawScope.drawSend(tint: Color, s: Stroke) {
    val w = size.width; val h = size.height
    drawLine(tint, Offset(0.20f * w, 0.80f * h), Offset(0.80f * w, 0.20f * h), s.width, StrokeCap.Round)
    drawLine(tint, Offset(0.44f * w, 0.20f * h), Offset(0.80f * w, 0.20f * h), s.width, StrokeCap.Round)
    drawLine(tint, Offset(0.80f * w, 0.20f * h), Offset(0.80f * w, 0.56f * h), s.width, StrokeCap.Round)
}

private fun DrawScope.drawReceive(tint: Color, s: Stroke) {
    val w = size.width; val h = size.height
    drawLine(tint, Offset(0.80f * w, 0.18f * h), Offset(0.26f * w, 0.72f * h), s.width, StrokeCap.Round)
    drawLine(tint, Offset(0.26f * w, 0.40f * h), Offset(0.26f * w, 0.72f * h), s.width, StrokeCap.Round)
    drawLine(tint, Offset(0.26f * w, 0.72f * h), Offset(0.58f * w, 0.72f * h), s.width, StrokeCap.Round)
    drawLine(tint, Offset(0.14f * w, 0.88f * h), Offset(0.86f * w, 0.88f * h), s.width, StrokeCap.Round)
}

private fun DrawScope.drawLink(tint: Color, s: Stroke) {
    val w = size.width; val h = size.height
    roundRect(0.10f * w, 0.36f * h, 0.56f * w, 0.64f * h, 0.14f * w, tint, s)
    roundRect(0.44f * w, 0.36f * h, 0.90f * w, 0.64f * h, 0.14f * w, tint, s)
}

private fun DrawScope.drawStorage(tint: Color, s: Stroke) {
    val w = size.width; val h = size.height
    roundRect(0.10f * w, 0.18f * h, 0.90f * w, 0.46f * h, 0.08f * w, tint, s)
    roundRect(0.10f * w, 0.54f * h, 0.90f * w, 0.82f * h, 0.08f * w, tint, s)
    drawCircle(tint, radius = 0.045f * w, center = Offset(0.26f * w, 0.32f * h))
    drawCircle(tint, radius = 0.045f * w, center = Offset(0.26f * w, 0.68f * h))
    drawLine(tint, Offset(0.54f * w, 0.32f * h), Offset(0.76f * w, 0.32f * h), s.width * 0.85f, StrokeCap.Round)
    drawLine(tint, Offset(0.54f * w, 0.68f * h), Offset(0.76f * w, 0.68f * h), s.width * 0.85f, StrokeCap.Round)
}

private fun DrawScope.drawTrash(tint: Color, s: Stroke) {
    val w = size.width; val h = size.height
    drawLine(tint, Offset(0.16f * w, 0.26f * h), Offset(0.84f * w, 0.26f * h), s.width, StrokeCap.Round)
    drawLine(tint, Offset(0.38f * w, 0.14f * h), Offset(0.62f * w, 0.14f * h), s.width, StrokeCap.Round)
    drawPath(Path().apply {
        moveTo(0.24f * w, 0.26f * h); lineTo(0.30f * w, 0.86f * h); lineTo(0.70f * w, 0.86f * h); lineTo(0.76f * w, 0.26f * h)
    }, tint, style = s)
    drawLine(tint, Offset(0.42f * w, 0.42f * h), Offset(0.42f * w, 0.72f * h), s.width * 0.8f, StrokeCap.Round)
    drawLine(tint, Offset(0.58f * w, 0.42f * h), Offset(0.58f * w, 0.72f * h), s.width * 0.8f, StrokeCap.Round)
}

private fun DrawScope.drawClean(tint: Color, s: Stroke) {
    val w = size.width; val h = size.height
    drawPath(Path().apply {
        moveTo(0.44f * w, 0.12f * h); lineTo(0.53f * w, 0.41f * h); lineTo(0.82f * w, 0.50f * h); lineTo(0.53f * w, 0.59f * h)
        lineTo(0.44f * w, 0.88f * h); lineTo(0.35f * w, 0.59f * h); lineTo(0.06f * w, 0.50f * h); lineTo(0.35f * w, 0.41f * h); close()
    }, tint, style = s)
    drawLine(tint, Offset(0.78f * w, 0.14f * h), Offset(0.78f * w, 0.30f * h), s.width * 0.8f, StrokeCap.Round)
    drawLine(tint, Offset(0.70f * w, 0.22f * h), Offset(0.86f * w, 0.22f * h), s.width * 0.8f, StrokeCap.Round)
}

private fun DrawScope.drawHome(tint: Color, s: Stroke) {
    val w = size.width; val h = size.height
    drawPath(Path().apply {
        moveTo(0.14f * w, 0.45f * h); lineTo(0.50f * w, 0.14f * h); lineTo(0.86f * w, 0.45f * h)
    }, tint, style = s)
    drawPath(Path().apply {
        moveTo(0.24f * w, 0.38f * h); lineTo(0.24f * w, 0.84f * h); lineTo(0.76f * w, 0.84f * h); lineTo(0.76f * w, 0.38f * h)
    }, tint, style = s)
}

private fun DrawScope.drawSettings(tint: Color, s: Stroke) {
    val w = size.width; val h = size.height; val c = Offset(w * 0.5f, h * 0.5f)
    drawCircle(tint, radius = w * 0.14f, center = c, style = s)
    drawCircle(tint, radius = w * 0.30f, center = c, style = s)
    for (i in 0 until 6) {
        val a = Math.toRadians(i * 60.0)
        val dx = cos(a).toFloat(); val dy = sin(a).toFloat()
        drawLine(tint, Offset(c.x + dx * w * 0.31f, c.y + dy * h * 0.31f), Offset(c.x + dx * w * 0.44f, c.y + dy * h * 0.44f), s.width, StrokeCap.Round)
    }
}

private fun DrawScope.drawBack(tint: Color, s: Stroke) {
    val w = size.width; val h = size.height
    drawPath(Path().apply { moveTo(0.62f * w, 0.22f * h); lineTo(0.32f * w, 0.50f * h); lineTo(0.62f * w, 0.78f * h) }, tint, style = s)
}

private fun DrawScope.drawSearch(tint: Color, s: Stroke) {
    val w = size.width; val h = size.height
    drawCircle(tint, radius = w * 0.27f, center = Offset(w * 0.43f, h * 0.43f), style = s)
    drawLine(tint, Offset(0.63f * w, 0.63f * h), Offset(0.84f * w, 0.84f * h), s.width, StrokeCap.Round)
}

private fun DrawScope.drawSelect(tint: Color, s: Stroke) {
    val w = size.width; val h = size.height
    roundRect(0.16f * w, 0.16f * h, 0.84f * w, 0.84f * h, 0.14f * w, tint, s)
    drawPath(Path().apply { moveTo(0.32f * w, 0.52f * h); lineTo(0.45f * w, 0.65f * h); lineTo(0.70f * w, 0.37f * h) }, tint, style = s)
}

private fun DrawScope.drawClose(tint: Color, s: Stroke) {
    val w = size.width; val h = size.height
    drawLine(tint, Offset(0.24f * w, 0.24f * h), Offset(0.76f * w, 0.76f * h), s.width, StrokeCap.Round)
    drawLine(tint, Offset(0.76f * w, 0.24f * h), Offset(0.24f * w, 0.76f * h), s.width, StrokeCap.Round)
}

fun iconForDeviceType(deviceType: String): AppIconKind = when (deviceType.lowercase()) {
    "mobile" -> AppIconKind.PHONE
    "desktop" -> AppIconKind.DESKTOP
    "tv" -> AppIconKind.TV
    else -> AppIconKind.LINK
}
