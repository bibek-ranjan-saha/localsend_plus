@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.files

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.media.audiofx.LoudnessEnhancer
import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.core.FirebaseDiagnostics
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.components.RequestInitialFocus
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.blockFocusWhen
import com.crazylabs.localsendplus.ui.components.playerTouchGestures
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.MotionTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
internal fun ExoPlayerHost(
    playerKey: Any,
    player: ExoPlayer,
    title: String,
    subtitle: String,
    isVideo: Boolean,
    previewLoader: (suspend (Long) -> Bitmap?)? = null,
    audioArtwork: (@Composable (playing: Boolean) -> Unit)? = null,
    shareLabel: String? = null,
    primaryErrorLabel: String? = null,
    onPrimaryErrorAction: (() -> Unit)? = null,
    onClose: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: (() -> Unit)? = null,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    allowVolumeBoost: Boolean = false,
) {
    val accent = AppTheme.colors.accent
    val scope = rememberCoroutineScope()
    var durationMs by remember(playerKey) { mutableLongStateOf(0L) }
    val positionState = remember(playerKey) { mutableLongStateOf(0L) }
    val bufferedState = remember(playerKey) { mutableFloatStateOf(0f) }
    var playing by remember(playerKey) { mutableStateOf(false) }
    var prepared by remember(playerKey) { mutableStateOf(false) }
    var failed by remember(playerKey) { mutableStateOf(false) }
    var controlsVisible by remember(playerKey) { mutableStateOf(true) }
    var timelineFocused by remember(playerKey) { mutableStateOf(false) }
    var interaction by remember(playerKey) { mutableIntStateOf(0) }
    var seekToast by remember(playerKey) { mutableStateOf<Pair<Long, Long>?>(null) }
    var seekToastKey by remember(playerKey) { mutableIntStateOf(0) }
    var volumeBoost by remember(playerKey) { mutableStateOf(false) }
    var enhancer by remember(player) { mutableStateOf<LoudnessEnhancer?>(null) }
    val surfaceFocus = remember(playerKey) { FocusRequester() }
    val playFocus = remember(playerKey) { FocusRequester() }

    LaunchedEffect(enhancer, volumeBoost) {
        if (!allowVolumeBoost) return@LaunchedEffect
        enhancer?.let { runCatching { it.setTargetGain(800); it.enabled = volumeBoost } }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    prepared = true
                    val d = player.duration
                    if (d != C.TIME_UNSET) durationMs = d.coerceAtLeast(0L)
                }
                if (state == Player.STATE_ENDED) { positionState.longValue = durationMs; controlsVisible = true }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (!allowVolumeBoost) return
                runCatching { enhancer?.release() }
                enhancer = runCatching { LoudnessEnhancer(audioSessionId) }.getOrNull()
            }
            override fun onPlayerError(error: PlaybackException) {
                FirebaseDiagnostics.recordException(error); failed = true; controlsVisible = true
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener); runCatching { enhancer?.release() }; player.release() }
    }

    fun seekTo(target: Long, delta: Long? = null) {
        if (!prepared) return
        val clamped = target.coerceIn(0L, durationMs.coerceAtLeast(0L))
        player.seekTo(clamped); positionState.longValue = clamped
        if (delta != null) { seekToast = clamped to delta; seekToastKey++ }
    }
    fun seekBy(deltaMs: Long) = seekTo(positionState.longValue + deltaMs, deltaMs)
    fun togglePlay() {
        if (!prepared || failed) return
        if (player.isPlaying) player.pause() else { if (player.playbackState == Player.STATE_ENDED) player.seekTo(0); player.play() }
    }

    val controlsFocusable = LocalControlsFocusable.current
    LaunchedEffect(player) {
        while (isActive) { positionState.longValue = player.currentPosition.coerceAtLeast(0L); bufferedState.floatValue = (player.bufferedPercentage / 100f).coerceIn(0f, 1f); delay(300) }
    }
    if (controlsVisible && prepared && !failed && controlsFocusable) {
        RequestInitialFocus(playFocus, playerKey)
    }
    LaunchedEffect(interaction, playing, prepared, failed, controlsVisible, timelineFocused, controlsFocusable) {
        if (isVideo && controlsVisible && playing && prepared && !failed && !timelineFocused && controlsFocusable) {
            delay(4_000); controlsVisible = false; runCatching { surfaceFocus.requestFocus() }
        }
    }
    LaunchedEffect(seekToastKey) { if (seekToastKey > 0) { delay(900); seekToast = null } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .blockFocusWhen(!controlsFocusable)
            .background(Color.Black)
            .onPreviewKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown) {
                    interaction++
                    when (e.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { togglePlay(); controlsVisible = true; return@onPreviewKeyEvent true }
                        KeyEvent.KEYCODE_MEDIA_PLAY -> { if (!playing) togglePlay(); controlsVisible = true; return@onPreviewKeyEvent true }
                        KeyEvent.KEYCODE_MEDIA_PAUSE -> { if (playing) togglePlay(); controlsVisible = true; return@onPreviewKeyEvent true }
                        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { seekBy(10_000); return@onPreviewKeyEvent true }
                        KeyEvent.KEYCODE_MEDIA_REWIND -> { seekBy(-10_000); return@onPreviewKeyEvent true }
                    }
                    if (!controlsVisible) controlsVisible = true
                }
                false
            },
    ) {
        if (isVideo) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false; isFocusable = false; isFocusableInTouchMode = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShutterBackgroundColor(AndroidColor.BLACK); this.player = player
                    }
                },
                update = { it.player = player },
            )
        } else {
            audioArtwork?.invoke(playing)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = title }
                .playerTouchGestures(
                    enabled = isVideo && prepared && !failed, durationMs = durationMs, positionProvider = { positionState.longValue },
                    onInteraction = { interaction++ },
                    onTap = { interaction++; controlsVisible = !controlsVisible; if (!controlsVisible) runCatching { surfaceFocus.requestFocus() } },
                    onDoubleTap = { togglePlay(); interaction++; controlsVisible = true },
                    onSeekPreview = { t, d -> seekToast = t to d; seekToastKey++; interaction++; controlsVisible = true },
                    onSeekCommit = { t, d -> seekTo(t, d) },
                )
                .focusProperties { canFocus = controlsFocusable }
                .focusRequester(surfaceFocus)
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (event.key) {
                        Key.DirectionLeft -> { seekBy(-10_000); true }
                        Key.DirectionRight -> { seekBy(10_000); true }
                        Key.DirectionUp, Key.DirectionDown -> { controlsVisible = true; scope.launch { delay(70); runCatching { playFocus.requestFocus() } }; true }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { togglePlay(); controlsVisible = true; true }
                        else -> false
                    }
                }
                .focusable(),
        )

        if (!prepared && !failed) {
            Text(stringResource(R.string.media_preparing), color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp, modifier = Modifier.align(Alignment.Center))
        }
        if (failed) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.media_playback_failed), color = Color.White, fontSize = 18.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (onPrimaryErrorAction != null && primaryErrorLabel != null) TvButton(label = primaryErrorLabel, primary = true, onClick = onPrimaryErrorAction)
                    TvButton(label = stringResource(R.string.close), primary = onPrimaryErrorAction == null, onClick = onClose)
                }
            }
        }

        AnimatedVisibility(visible = seekToast != null, enter = fadeIn(tween(120)), exit = fadeOut(tween(160)), modifier = Modifier.align(Alignment.Center)) {
            seekToast?.let { (pos, delta) ->
                Row(
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.84f), RoundedCornerShape(14.dp)).padding(horizontal = 22.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(formatSeekDelta(delta), color = accent, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Spacer(Modifier.width(1.dp).height(26.dp).background(Color.White.copy(alpha = 0.22f)))
                    Text(formatPlaybackTime(pos), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }

        AnimatedVisibility(visible = controlsVisible && !failed, enter = fadeIn(tween(MotionTokens.ComponentEnterMs)), exit = fadeOut(tween(MotionTokens.ComponentExitMs))) {
            PlaybackChrome(
                title = title, subtitle = subtitle, playing = playing, prepared = prepared, failed = failed,
                positionState = positionState, durationMs = durationMs, bufferedState = bufferedState, accent = accent,
                previewLoader = previewLoader, playFocus = playFocus, onClose = onClose, onShare = onShare,
                onTogglePlay = ::togglePlay, onSeek = { seekTo(it) }, onSeekBy = ::seekBy,
                onInteraction = { interaction++ }, onTimelineFocusChanged = { timelineFocused = it },
                onOpenExternal = onOpenExternal,
                volumeBoost = if (allowVolumeBoost) volumeBoost else null,
                onToggleVolumeBoost = if (allowVolumeBoost) ({ volumeBoost = !volumeBoost }) else null,
                onPrevious = onPrevious, onNext = onNext, shareLabel = shareLabel, onDelete = onDelete,
            )
        }
    }
}
