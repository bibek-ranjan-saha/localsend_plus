package com.crazylabs.localsendplus.ui.files

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.theme.MotionTokens
import java.io.Closeable
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Composable
internal fun PlayerTimeline(
    positionState: State<Long>,
    durationMs: Long,
    bufferedState: State<Float>,
    accent: Color,
    previewLoader: (suspend (Long) -> Bitmap?)?,
    fallbackArt: Bitmap?,
    onSeek: (Long) -> Unit,
    onInteraction: () -> Unit,
    onFocusChanged: (Boolean) -> Unit = {},
) {
    val positionMs = positionState.value
    val bufferedFraction = bufferedState.value
    var focused by remember { mutableStateOf(false) }
    var scrubMs by remember { mutableStateOf<Long?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var previewLoading by remember { mutableStateOf(false) }
    val shownMs = scrubMs ?: positionMs
    val fraction = if (durationMs > 0) (shownMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val trackHeight by animateDpAsState(if (focused || scrubMs != null) 9.dp else 5.dp, tween(MotionTokens.ProgressDurationMs), label = "trackH")
    val bubbleAlpha by animateFloatAsState(if (focused || scrubMs != null) 1f else 0f, tween(MotionTokens.ControlColorDurationMs), label = "bubbleA")
    val timeColor = Color.White.copy(alpha = 0.72f)
    val seekDescription = stringResource(R.string.player_seek_hint)
    val canFocus = LocalControlsFocusable.current
    val timeState = "${formatPlaybackTime(shownMs)} / ${formatPlaybackTime(durationMs)}"

    val previewTarget = scrubMs ?: if (focused) (positionMs / 1_000L) * 1_000L else null
    LaunchedEffect(previewTarget) {
        val t = previewTarget
        if (t == null) {
            previewLoading = false
            return@LaunchedEffect
        }
        previewLoading = true
        preview = null
        delay(110)
        preview = previewLoader?.invoke(t)
        previewLoading = false
    }
    LaunchedEffect(scrubMs) {
        val t = scrubMs ?: return@LaunchedEffect
        delay(900); onSeek(t); scrubMs = null
    }

    fun step(delta: Long) {
        if (durationMs <= 0) return
        scrubMs = ((scrubMs ?: positionMs) + delta).coerceIn(0L, durationMs)
        onInteraction()
    }
    fun commit() { val t = scrubMs ?: return; onSeek(t); scrubMs = null }

    Column(Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(0.dp), contentAlignment = Alignment.BottomStart) {
            if (bubbleAlpha > 0.01f) {
                val bw = 180.dp
                val x = (maxWidth - bw).coerceAtLeast(0.dp) * fraction
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .offset(x = x)
                        .width(bw)
                        .wrapContentHeight(Alignment.Bottom, unbounded = true)
                        .graphicsLayer { alpha = bubbleAlpha }
                        .background(Color.Black.copy(alpha = 0.90f), RoundedCornerShape(10.dp))
                        .padding(5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (previewLoader != null || fallbackArt != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(84.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color.White.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            val img = preview ?: fallbackArt
                            if (img != null) {
                                Image(
                                    bitmap = img.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else if (previewLoading || previewLoader != null) {
                                ThumbLoadingSpinner(accent = accent)
                            }
                        }
                    }
                    Text(formatPlaybackTime(shownMs), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp), maxLines = 1)
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .semantics {
                    contentDescription = seekDescription
                    stateDescription = timeState
                }
                .pointerInput(durationMs) {
                    if (durationMs <= 0L) return@pointerInput
                    detectTapGestures { o -> onInteraction(); onSeek((o.x / size.width.coerceAtLeast(1) * durationMs).toLong().coerceIn(0L, durationMs)) }
                }
                .pointerInput(durationMs) {
                    if (durationMs <= 0L) return@pointerInput
                    val w = size.width.coerceAtLeast(1)
                    detectHorizontalDragGestures(
                        onDragStart = { o -> onInteraction(); scrubMs = (o.x / w * durationMs).toLong().coerceIn(0L, durationMs) },
                        onHorizontalDrag = { ch, _ -> ch.consume(); onInteraction(); scrubMs = (ch.position.x / w * durationMs).toLong().coerceIn(0L, durationMs) },
                        onDragEnd = { commit() },
                        onDragCancel = { scrubMs = null },
                    )
                }
                .onFocusChanged { onFocusChanged(it.isFocused); focused = it.isFocused; if (!it.isFocused) commit() }
                .focusProperties { this.canFocus = canFocus }
                .onKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (e.key) {
                        Key.DirectionLeft -> { step(-10_000); true }
                        Key.DirectionRight -> { step(10_000); true }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { commit(); true }
                        else -> false
                    }
                }
                .focusable(),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxWidth().height(trackHeight)) {
                val r = CornerRadius(size.height / 2)
                drawRoundRect(color = Color.White.copy(alpha = 0.22f), size = size, cornerRadius = r)
                if (bufferedFraction > 0f) drawRoundRect(color = Color.White.copy(alpha = 0.34f), size = Size(size.width * bufferedFraction.coerceIn(0f, 1f), size.height), cornerRadius = r)
                if (fraction > 0f) drawRoundRect(color = accent, size = Size(size.width * fraction, size.height), cornerRadius = r)
                if (focused || scrubMs != null) drawCircle(color = Color.White, radius = 7.dp.toPx(), center = Offset(size.width * fraction, size.height / 2))
            }
        }

        Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(formatPlaybackTime(shownMs), color = timeColor, fontSize = 11.sp, maxLines = 1)
            Spacer(Modifier.weight(1f))
            Text(formatPlaybackTime(durationMs), color = timeColor, fontSize = 11.sp, maxLines = 1)
        }
    }
}

@Composable
private fun ThumbLoadingSpinner(accent: Color) {
    val transition = rememberInfiniteTransition(label = "thumbSpin")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "thumbAngle",
    )
    Canvas(Modifier.size(26.dp)) {
        val stroke = 3.dp.toPx()
        drawCircle(color = Color.White.copy(alpha = 0.22f), style = Stroke(width = stroke))
        drawArc(
            color = accent,
            startAngle = angle,
            sweepAngle = 110f,
            useCenter = false,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}

internal class VideoThumbnailLoader(private val file: File) : Closeable {
    private var retriever: MediaMetadataRetriever? = null
    private val cache = LinkedHashMap<Long, Bitmap>()
    private val mutex = Mutex()
    @Volatile
    private var closed = false

    suspend fun thumbnail(timeMs: Long): Bitmap? = withContext(Dispatchers.IO) {
        if (closed) return@withContext null
        mutex.withLock {
            if (closed) return@withLock null
            val bucket = timeMs / 1_000L
            cache[bucket]?.let { return@withLock it }
            val frame = runCatching {
                val src = retriever ?: MediaMetadataRetriever().apply { setDataSource(file.absolutePath) }.also { retriever = it }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    src.getScaledFrameAtTime(timeMs * 1_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 320, 180)
                } else {
                    src.getFrameAtTime(timeMs * 1_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { scaleDown(it, 320) }
                }
            }.getOrNull()
            if (closed) {
                frame?.recycle()
                runCatching { retriever?.release() }
                retriever = null
                return@withLock null
            }
            if (frame != null) {
                if (cache.size >= 8) cache.remove(cache.keys.first())
                cache[bucket] = frame
            }
            frame
        }
    }

    override fun close() {
        closed = true
        runCatching { retriever?.release() }; retriever = null; cache.clear()
    }
}

internal fun scaleDown(src: Bitmap, maxW: Int): Bitmap {
    if (src.width <= maxW) return src
    val h = (src.height * (maxW.toFloat() / src.width)).toInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(src, maxW, h, true)
    if (scaled !== src) src.recycle()
    return scaled
}
