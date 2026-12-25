package com.crazylabs.localsendplus.ui.files

import android.graphics.Bitmap
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.graphics.asImageBitmap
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
import kotlinx.coroutines.delay

@Composable
internal fun PlayerTimeline(
    positionState: State<Long>,
    durationMs: Long,
    bufferedState: State<Float>,
    accent: Color,
    fallbackArt: Bitmap?,
    onSeek: (Long) -> Unit,
    onInteraction: () -> Unit,
    onFocusChanged: (Boolean) -> Unit = {},
) {
    val positionMs = positionState.value
    val bufferedFraction = bufferedState.value
    var focused by remember { mutableStateOf(false) }
    var scrubMs by remember { mutableStateOf<Long?>(null) }
    var dragging by remember { mutableStateOf(false) }
    val seek by rememberUpdatedState(onSeek)
    val interact by rememberUpdatedState(onInteraction)
    val shownMs = scrubMs ?: positionMs
    val fraction = if (durationMs > 0) (shownMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val trackHeight by animateDpAsState(if (focused || scrubMs != null) 9.dp else 5.dp, tween(MotionTokens.ProgressDurationMs), label = "trackH")
    val bubbleAlpha by animateFloatAsState(if (focused || scrubMs != null) 1f else 0f, tween(MotionTokens.ControlColorDurationMs), label = "bubbleA")
    val timeColor = Color.White.copy(alpha = 0.72f)
    val seekDescription = stringResource(R.string.player_seek_hint)
    val canFocus = LocalControlsFocusable.current
    val timeState = "${formatPlaybackTime(shownMs)} / ${formatPlaybackTime(durationMs)}"

    fun commit() {
        val target = scrubMs ?: return
        seek(target)
        scrubMs = null
    }

    val scrubTarget = scrubMs
    LaunchedEffect(scrubTarget, dragging) {
        if (scrubTarget != null && !dragging) {
            delay(350)
            if (scrubMs == scrubTarget && !dragging) commit()
        }
    }

    fun step(delta: Long) {
        if (durationMs <= 0) return
        scrubMs = ((scrubMs ?: positionState.value) + delta).coerceIn(0L, durationMs)
        interact()
    }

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
                    if (fallbackArt != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(84.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color.White.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                bitmap = fallbackArt.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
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
                    detectTapGestures { point ->
                        interact()
                        scrubMs = null
                        seek((point.x / size.width.coerceAtLeast(1) * durationMs).toLong().coerceIn(0L, durationMs))
                    }
                }
                .pointerInput(durationMs) {
                    if (durationMs <= 0L) return@pointerInput
                    fun targetAt(x: Float): Long =
                        (x / size.width.coerceAtLeast(1) * durationMs).toLong().coerceIn(0L, durationMs)

                    detectHorizontalDragGestures(
                        onDragStart = { point ->
                            dragging = true
                            interact()
                            scrubMs = targetAt(point.x)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            interact()
                            scrubMs = targetAt(change.position.x)
                        },
                        onDragEnd = {
                            commit()
                            dragging = false
                        },
                        onDragCancel = {
                            scrubMs = null
                            dragging = false
                        },
                    )
                }
                .onFocusChanged {
                    onFocusChanged(it.isFocused)
                    focused = it.isFocused
                    if (!focused && !dragging) commit()
                }
                .focusProperties { this.canFocus = canFocus }
                .onKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onKeyEvent false
                    val seekStep = when (e.nativeKeyEvent.repeatCount) {
                        in 0..11 -> 10_000L
                        in 12..29 -> 30_000L
                        else -> 60_000L
                    }
                    when (e.key) {
                        Key.DirectionLeft -> { step(-seekStep); true }
                        Key.DirectionRight -> { step(seekStep); true }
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

internal fun scaleDown(src: Bitmap, maxW: Int): Bitmap {
    val longestSide = maxOf(src.width, src.height)
    if (longestSide <= maxW) return src
    val ratio = maxW.toFloat() / longestSide
    val width = (src.width * ratio).toInt().coerceAtLeast(1)
    val height = (src.height * ratio).toInt().coerceAtLeast(1)
    val scaled = Bitmap.createScaledBitmap(src, width, height, true)
    if (scaled !== src) src.recycle()
    return scaled
}
