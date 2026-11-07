package com.crazylabs.localsendplus.ui.files

import android.media.audiofx.LoudnessEnhancer
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.ui.components.TvButton
import java.io.File

/**
 * Local video playback with Media3's built-in controls and audio/subtitle
 * track menu, plus an optional loudness boost for quiet recordings.
 *
 * The file manager uses this for video files; images and music go through
 * [MediaPlayerScreen].
 */
@Composable
internal fun ExoVideoPlayer(
    file: File,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: () -> Unit,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
) {
    val context = LocalContext.current
    var volumeBoost by remember(file) { mutableStateOf(false) }
    val player = remember(file) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(file)))
            prepare()
            playWhenReady = true
        }
    }
    BackHandler(onBack = onDismiss)
    var enhancer by remember(player) { mutableStateOf<LoudnessEnhancer?>(null) }
    val audioListener = remember(player) {
        object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                runCatching { enhancer?.release() }
                enhancer = runCatching { LoudnessEnhancer(audioSessionId) }.getOrNull()
            }
        }
    }
    LaunchedEffect(enhancer, volumeBoost) {
        enhancer?.let { effect ->
            runCatching {
                effect.setTargetGain(800) // 8 dB boost
                effect.enabled = volumeBoost
            }
        }
    }
    DisposableEffect(player, audioListener) {
        player.addListener(audioListener)
        onDispose {
            player.removeListener(audioListener)
            runCatching { enhancer?.release() }
            player.release()
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                PlayerView(viewContext).apply {
                    this.player = player
                    useController = true
                    controllerShowTimeoutMs = 5_000
                    requestFocus()
                }
            },
            update = { it.player = player },
        )
        Row(
            modifier = Modifier.align(Alignment.TopEnd).padding(24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            onPrevious?.let { TvButton(label = stringResource(R.string.player_previous), onClick = it) }
            onNext?.let { TvButton(label = stringResource(R.string.player_next), onClick = it) }
            TvButton(label = stringResource(R.string.action_share), onClick = onShare)
            TvButton(label = stringResource(R.string.open_with_another_app), onClick = onOpenExternal)
            TvButton(label = stringResource(R.string.close), onClick = onDismiss)
            TvButton(
                label = if (volumeBoost) "Volume boost: on" else "Volume boost: off",
                primary = volumeBoost,
                onClick = { volumeBoost = !volumeBoost },
            )
        }
    }
}
