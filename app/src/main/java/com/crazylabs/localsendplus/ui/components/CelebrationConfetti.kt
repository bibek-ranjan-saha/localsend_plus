package com.crazylabs.localsendplus.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.crazylabs.localsendplus.data.model.FileTransferState
import com.crazylabs.localsendplus.ui.files.FilePreviewKind
import com.crazylabs.localsendplus.ui.files.FileThumbnails
import com.crazylabs.localsendplus.ui.files.filePreviewKind
import com.crazylabs.localsendplus.ui.theme.AppColors
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val TWO_PI = (PI * 2.0).toFloat()

private data class ConfettiPiece(
    val fileState: FileTransferState?,
    val startX: Float,
    val delay: Float,
    val drift: Float,
    val phase: Float,
    val swayTurns: Float,
    val rotation: Float,
    val spin: Float,
    val sizeDp: Float,
    val heightDp: Float,
    val fall: Float,
    val color: Color,
    val paper: Boolean,
)

/**
 * A single, finite confetti burst on top of the success scrim.
 *
 * Actual file thumbnails are the confetti whenever a local path exists. Files
 * without artwork get a theme-coloured icon chip instead, so a folder of
 * documents still celebrates with recognisable file cards. Only a few dozen
 * pieces are drawn by one Canvas, and the animation stops after it settles —
 * no particles, recompositions, or decoders keep running behind the dialog.
 */
@Composable
fun CelebrationConfetti(
    sessionId: String,
    files: List<FileTransferState>,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val thumbnails = remember(sessionId) { mutableStateMapOf<String, ImageBitmap>() }
    val paths = remember(sessionId, files) {
        files.mapNotNull { it.localPath }
            .distinct()
            .take(12)
    }
    LaunchedEffect(sessionId, paths) {
        paths.forEach { path ->
            launch {
                val bitmap = FileThumbnails.load(File(path)) ?: return@launch
                thumbnails[path] = bitmap.asImageBitmap()
            }
        }
    }

    val pieces = remember(
        sessionId,
        files,
        colors.accent,
        colors.accentSecondary,
        colors.success,
        colors.warning,
        colors.textSecondary,
    ) {
        buildPieces(sessionId, files, colors)
    }
    val progress = remember(sessionId) { Animatable(0f) }
    LaunchedEffect(sessionId) {
        progress.snapTo(0f)
        delay(40)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 5_400, easing = LinearEasing),
        )
    }

    Canvas(modifier.fillMaxSize()) {
        val time = progress.value
        if (time <= 0f || time >= 1f) return@Canvas
        val width = size.width
        val height = size.height

        pieces.forEach { piece ->
            if (time < piece.delay) return@forEach
            val local = ((time - piece.delay) / (1f - piece.delay)).coerceIn(0f, 1f)
            val fadeIn = (local / 0.07f).coerceAtMost(1f)
            val fadeOut = ((1f - local) / 0.20f).coerceAtMost(1f)
            val alpha = fadeIn * fadeOut
            if (alpha <= 0.01f) return@forEach

            val x = (
                piece.startX + sin(local * TWO_PI * piece.swayTurns + piece.phase) * piece.drift
                ) * width
            val y = (-0.20f + local * piece.fall) * height
            val rotation = piece.rotation + local * piece.spin

            if (piece.paper) {
                drawPaper(piece, x, y, rotation, alpha)
            } else {
                drawFileChip(piece, x, y, rotation, alpha, thumbnails, colors)
            }
        }
    }
}

private fun buildPieces(
    sessionId: String,
    files: List<FileTransferState>,
    colors: AppColors,
): List<ConfettiPiece> {
    val random = Random(sessionId.hashCode() xor (files.size * 31))
    val palette = listOf(
        colors.accent,
        colors.accentSecondary,
        colors.success,
        colors.warning,
        colors.textPrimary.copy(alpha = 0.86f),
    )

    val photoPieces = files.take(12).mapIndexed { index, file ->
        val onLeft = index % 2 == 0
        val startX = if (random.nextFloat() < 0.78f) {
            if (onLeft) 0.035f + random.nextFloat() * 0.17f
            else 0.765f + random.nextFloat() * 0.17f
        } else {
            0.12f + random.nextFloat() * 0.76f
        }
        ConfettiPiece(
            fileState = file,
            startX = startX,
            delay = random.nextFloat() * 0.15f,
            drift = 0.018f + random.nextFloat() * 0.050f,
            phase = random.nextFloat() * TWO_PI,
            swayTurns = 0.65f + random.nextFloat() * 1.25f,
            rotation = random.nextFloat() * 360f,
            spin = (random.nextFloat() * 2f - 1f) * 360f,
            sizeDp = 34f + random.nextFloat() * 18f,
            heightDp = 0f,
            fall = 1.00f + random.nextFloat() * 0.30f,
            color = palette[index % palette.size],
            paper = false,
        )
    }

    val paperPieces = List(26) { index ->
        ConfettiPiece(
            fileState = null,
            startX = 0.02f + random.nextFloat() * 0.96f,
            delay = random.nextFloat() * 0.28f,
            drift = 0.020f + random.nextFloat() * 0.060f,
            phase = random.nextFloat() * TWO_PI,
            swayTurns = 0.55f + random.nextFloat() * 1.60f,
            rotation = random.nextFloat() * 360f,
            spin = (random.nextFloat() * 2f - 1f) * 540f,
            sizeDp = 7f + random.nextFloat() * 10f,
            heightDp = 4f + random.nextFloat() * 6f,
            fall = 1.00f + random.nextFloat() * 0.28f,
            color = palette[index % palette.size],
            paper = true,
        )
    }

    return photoPieces + paperPieces
}

private fun DrawScope.drawPaper(
    piece: ConfettiPiece,
    x: Float,
    y: Float,
    rotation: Float,
    alpha: Float,
) {
    val width = piece.sizeDp.dp.toPx()
    val height = piece.heightDp.dp.toPx()
    withTransform({
        translate(left = x - width / 2f, top = y - height / 2f)
        rotate(degrees = rotation, pivot = Offset(width / 2f, height / 2f))
    }) {
        drawRoundRect(
            color = piece.color.copy(alpha = alpha * 0.92f),
            topLeft = Offset.Zero,
            size = Size(width, height),
            cornerRadius = CornerRadius(height * 0.36f),
        )
    }
}

private fun DrawScope.drawFileChip(
    piece: ConfettiPiece,
    x: Float,
    y: Float,
    rotation: Float,
    alpha: Float,
    thumbnails: Map<String, ImageBitmap>,
    colors: AppColors,
) {
    val state = piece.fileState ?: return
    val side = piece.sizeDp.dp.toPx()
    val radius = side * 0.22f
    val image = state.localPath?.let(thumbnails::get)
    val kind = filePreviewKind(state.fileName, state.fileType)

    withTransform({
        translate(left = x - side / 2f, top = y - side / 2f)
        rotate(degrees = rotation, pivot = Offset(side / 2f, side / 2f))
    }) {
        val outline = Path().apply {
            addRoundRect(
                RoundRect(
                    left = 0f,
                    top = 0f,
                    right = side,
                    bottom = side,
                    cornerRadius = CornerRadius(radius),
                ),
            )
        }
        val chipColor = fallbackTint(kind, colors)
        drawPath(outline, chipColor.copy(alpha = alpha * 0.92f))

        if (image != null) {
            clipPath(outline) {
                val crop = min(image.width, image.height)
                drawImage(
                    image = image,
                    srcOffset = IntOffset(
                        x = (image.width - crop) / 2,
                        y = (image.height - crop) / 2,
                    ),
                    srcSize = IntSize(crop, crop),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(side.roundToInt(), side.roundToInt()),
                    alpha = alpha,
                    filterQuality = FilterQuality.Low,
                )
            }
        } else {
            drawFallbackGlyph(
                kind = kind,
                tint = Color.White.copy(alpha = alpha),
                center = Offset(side / 2f, side / 2f),
                extent = side * 0.56f,
            )
        }

        drawPath(
            path = outline,
            color = Color.White.copy(alpha = alpha * 0.56f),
            style = Stroke(width = 1.dp.toPx()),
        )
    }
}

private fun fallbackTint(kind: FilePreviewKind, colors: AppColors): Color = when (kind) {
    FilePreviewKind.IMAGE -> colors.accentSecondary
    FilePreviewKind.VIDEO -> colors.accent
    FilePreviewKind.AUDIO -> colors.warning
    FilePreviewKind.PDF -> colors.error.copy(alpha = 0.88f)
    FilePreviewKind.OTHER -> colors.textSecondary
}

private fun DrawScope.drawFallbackGlyph(
    kind: FilePreviewKind,
    tint: Color,
    center: Offset,
    extent: Float,
) {
    val stroke = Stroke(
        width = (extent * 0.09f).coerceAtLeast(1f),
        cap = StrokeCap.Round,
        join = StrokeJoin.Round,
    )
    when (kind) {
        FilePreviewKind.AUDIO -> {
            val leftNote = Offset(center.x - extent * 0.24f, center.y + extent * 0.24f)
            val rightNote = Offset(center.x + extent * 0.22f, center.y + extent * 0.14f)
            drawCircle(tint, radius = extent * 0.12f, center = leftNote)
            drawCircle(tint, radius = extent * 0.12f, center = rightNote)
            drawLine(
                tint,
                Offset(leftNote.x + extent * 0.10f, leftNote.y),
                Offset(leftNote.x + extent * 0.10f, center.y - extent * 0.32f),
                stroke.width,
                StrokeCap.Round,
            )
            drawLine(
                tint,
                Offset(rightNote.x + extent * 0.10f, rightNote.y),
                Offset(rightNote.x + extent * 0.10f, center.y - extent * 0.42f),
                stroke.width,
                StrokeCap.Round,
            )
            drawLine(
                tint,
                Offset(leftNote.x + extent * 0.10f, center.y - extent * 0.32f),
                Offset(rightNote.x + extent * 0.10f, center.y - extent * 0.42f),
                stroke.width,
                StrokeCap.Round,
            )
        }

        FilePreviewKind.VIDEO -> {
            drawRoundRect(
                color = tint,
                topLeft = Offset(center.x - extent * 0.36f, center.y - extent * 0.26f),
                size = Size(extent * 0.72f, extent * 0.52f),
                cornerRadius = CornerRadius(extent * 0.10f),
                style = stroke,
            )
            val play = Path().apply {
                moveTo(center.x - extent * 0.08f, center.y - extent * 0.14f)
                lineTo(center.x - extent * 0.08f, center.y + extent * 0.14f)
                lineTo(center.x + extent * 0.17f, center.y)
                close()
            }
            drawPath(play, tint)
        }

        FilePreviewKind.IMAGE -> {
            drawRoundRect(
                color = tint,
                topLeft = Offset(center.x - extent * 0.36f, center.y - extent * 0.30f),
                size = Size(extent * 0.72f, extent * 0.60f),
                cornerRadius = CornerRadius(extent * 0.09f),
                style = stroke,
            )
            drawCircle(
                tint,
                radius = extent * 0.075f,
                center = Offset(center.x - extent * 0.17f, center.y - extent * 0.13f),
            )
            val mountains = Path().apply {
                moveTo(center.x - extent * 0.27f, center.y + extent * 0.20f)
                lineTo(center.x - extent * 0.06f, center.y - extent * 0.05f)
                lineTo(center.x + extent * 0.08f, center.y + extent * 0.10f)
                lineTo(center.x + extent * 0.17f, center.y)
                lineTo(center.x + extent * 0.28f, center.y + extent * 0.20f)
            }
            drawPath(mountains, tint, style = stroke)
        }

        FilePreviewKind.PDF, FilePreviewKind.OTHER -> {
            val sheet = Path().apply {
                moveTo(center.x - extent * 0.26f, center.y - extent * 0.36f)
                lineTo(center.x + extent * 0.10f, center.y - extent * 0.36f)
                lineTo(center.x + extent * 0.28f, center.y - extent * 0.14f)
                lineTo(center.x + extent * 0.28f, center.y + extent * 0.36f)
                lineTo(center.x - extent * 0.26f, center.y + extent * 0.36f)
                close()
            }
            drawPath(sheet, tint, style = stroke)
            drawLine(
                tint,
                Offset(center.x - extent * 0.12f, center.y + extent * 0.06f),
                Offset(center.x + extent * 0.14f, center.y + extent * 0.06f),
                stroke.width,
                StrokeCap.Round,
            )
            drawLine(
                tint,
                Offset(center.x - extent * 0.12f, center.y + extent * 0.20f),
                Offset(center.x + extent * 0.14f, center.y + extent * 0.20f),
                stroke.width,
                StrokeCap.Round,
            )
        }
    }
}
