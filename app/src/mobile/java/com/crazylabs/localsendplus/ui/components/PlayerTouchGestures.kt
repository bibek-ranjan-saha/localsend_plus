package com.crazylabs.localsendplus.ui.components

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Touch controls for the video players, mirroring the remote grammar:
 *
 *  - tap: show/hide the playback chrome
 *  - double-tap: play/pause
 *  - horizontal drag: seek, previewed by the caller
 *
 * The remote handlers stay untouched. Values are read through
 * [rememberUpdatedState] so a running drag is not cancelled when the position
 * ticker updates every few hundred milliseconds.
 */
@Composable
fun Modifier.playerTouchGestures(
    enabled: Boolean,
    durationMs: Long,
    positionProvider: () -> Long,
    onInteraction: () -> Unit,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onSeekPreview: (targetMs: Long, deltaMs: Long) -> Unit,
    onSeekCommit: (targetMs: Long, deltaMs: Long) -> Unit,
): Modifier {
    val duration by rememberUpdatedState(durationMs)
    val getPosition by rememberUpdatedState(positionProvider)
    val interaction by rememberUpdatedState(onInteraction)
    val tap by rememberUpdatedState(onTap)
    val doubleTap by rememberUpdatedState(onDoubleTap)
    val seekPreview by rememberUpdatedState(onSeekPreview)
    val seekCommit by rememberUpdatedState(onSeekCommit)

    return this
        .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            detectTapGestures(
                onTap = { tap() },
                onDoubleTap = { doubleTap() },
            )
        }
        .pointerInput(enabled) {
            if (!enabled) return@pointerInput
            var dragStartMs = 0L
            var accumulatedPx = 0f
            detectHorizontalDragGestures(
                onDragStart = {
                    dragStartMs = getPosition()
                    accumulatedPx = 0f
                    interaction()
                },
                onHorizontalDrag = { change, dragAmount ->
                    change.consume()
                    accumulatedPx += dragAmount
                    val width = size.width.coerceAtLeast(1)
                    val deltaMs = (accumulatedPx / width * duration).toLong()
                    seekPreview(
                        (dragStartMs + deltaMs).coerceIn(0L, duration),
                        deltaMs,
                    )
                },
                onDragEnd = {
                    val width = size.width.coerceAtLeast(1)
                    val deltaMs = (accumulatedPx / width * duration).toLong()
                    seekCommit(
                        (dragStartMs + deltaMs).coerceIn(0L, duration),
                        deltaMs,
                    )
                    accumulatedPx = 0f
                },
                onDragCancel = { accumulatedPx = 0f },
            )
        }
}
