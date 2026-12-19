package com.crazylabs.localsendplus.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * TV-only stub: playback is controlled with the D-pad/OK buttons in
 * [com.crazylabs.localsendplus.ui.files.PlaybackChrome], so tap / double-tap /
 * drag-to-seek gestures are not shipped in the TV artifact.
 */
@Suppress("UNUSED_PARAMETER")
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
): Modifier = this
