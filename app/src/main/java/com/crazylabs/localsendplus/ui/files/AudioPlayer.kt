@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.files

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.view.KeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.ui.components.AppIcon
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.components.RequestInitialFocus
import com.crazylabs.localsendplus.ui.components.blockFocusWhen
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class AudioMetadata(val artwork: Bitmap?, val artist: String?, val album: String?)

@Composable
internal fun AudioPlayer(
    file: File,
    onClose: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val colors = AppTheme.colors
    var player by remember(file) { mutableStateOf<MediaPlayer?>(null) }
    var durationMs by remember(file) { mutableLongStateOf(0L) }
    val positionState = remember(file) { mutableLongStateOf(0L) }
    val bufferedState = remember(file) { mutableFloatStateOf(1f) }
    var playing by remember(file) { mutableStateOf(false) }
    var prepared by remember(file) { mutableStateOf(false) }
    var failed by remember(file) { mutableStateOf(false) }
    val playFocus = remember(file) { FocusRequester() }
    val setupScope = rememberCoroutineScope()
    val metadata by produceState(AudioMetadata(null, null, null), file) {
        value = readAudioMetadata(file)
    }

    DisposableEffect(file) {
        val mp = MediaPlayer()
        player = mp
        mp.setOnPreparedListener { p -> durationMs = p.duration.toLong().coerceAtLeast(0L); prepared = true; p.start(); playing = true }
        mp.setOnCompletionListener { playing = false; positionState.longValue = durationMs }
        mp.setOnErrorListener { _, _, _ -> failed = true; playing = false; true }
        val job = setupScope.launch {
            try {
                withContext(Dispatchers.IO) { mp.setDataSource(file.absolutePath) }
                if (player === mp) mp.prepareAsync()
            } catch (_: Exception) { failed = true }
        }
        onDispose {
            playing = false; job.cancel(); player = null
            LocalSendCore.backgroundScope.launch(Dispatchers.IO) { runCatching { mp.release() } }
        }
    }

    val controlsFocusable = LocalControlsFocusable.current
    if (!prepared || failed) {
        ViewerStatus(
            label = stringResource(if (failed) R.string.media_playback_failed else R.string.media_preparing),
            title = file.name, onClose = onClose, failed = failed,
            actionLabel = stringResource(R.string.open_with_title), onAction = onOpenExternal,
        )
        return
    }
    if (controlsFocusable) RequestInitialFocus(playFocus, file)
    LaunchedEffect(player, prepared, playing) {
        if (!prepared || !playing) return@LaunchedEffect
        while (isActive) { positionState.longValue = player?.currentPosition?.toLong() ?: positionState.longValue; delay(300) }
    }

    fun seekTo(target: Long) {
        if (!prepared) return
        val clamped = target.coerceIn(0L, durationMs.coerceAtLeast(0L))
        runCatching { player?.seekTo(clamped.toInt()) }
        positionState.longValue = clamped
    }

    fun togglePlay() {
        if (!prepared || failed) return
        player?.let { mp ->
            if (playing) mp.pause() else {
                if (durationMs > 0 && positionState.longValue >= durationMs - 500) mp.seekTo(0)
                mp.start()
            }
            playing = !playing
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .blockFocusWhen(!controlsFocusable)
            .background(Color(0xFF0C0E12))
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown || !prepared || failed) return@onPreviewKeyEvent false
                when (e.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { togglePlay(); true }
                    KeyEvent.KEYCODE_MEDIA_PLAY -> { if (!playing) togglePlay(); true }
                    KeyEvent.KEYCODE_MEDIA_PAUSE -> { if (playing) togglePlay(); true }
                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { seekTo(positionState.longValue + 10_000); true }
                    KeyEvent.KEYCODE_MEDIA_REWIND -> { seekTo(positionState.longValue - 10_000); true }
                    else -> false
                }
            },
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(top = 76.dp, bottom = 142.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Surface(
                modifier = Modifier.weight(1f, fill = false).size(212.dp),
                shape = RoundedCornerShape(18.dp),
                colors = SurfaceDefaults.colors(containerColor = Color.White.copy(alpha = 0.07f)),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    val art = metadata.artwork
                    if (art != null) {
                        Image(bitmap = art.asImageBitmap(), contentDescription = file.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else {
                        AppIcon(AppIconKind.MUSIC, colors.accent, size = 74.dp)
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = file.name.substringBeforeLast('.'),
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            val subtitle = listOfNotNull(metadata.artist, metadata.album).filter { it.isNotBlank() }.joinToString("  ·  ")
            Text(
                text = subtitle.ifBlank { stringResource(R.string.player_audio_unknown) },
                color = Color.White.copy(alpha = 0.58f),
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp, start = 24.dp, end = 24.dp),
            )
        }

        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            PlaybackChrome(
                title = file.name.substringBeforeLast('.'),
                subtitle = stringResource(R.string.player_audio_badge),
                playing = playing,
                positionState = positionState,
                durationMs = durationMs,
                bufferedState = bufferedState,
                accent = colors.accent,
                previewLoader = null,
                fallbackArt = metadata.artwork,
                playFocus = playFocus,
                onClose = onClose,
                onShare = onShare,
                onDelete = onDelete,
                onOpenExternal = onOpenExternal,
                onTogglePlay = ::togglePlay,
                onSeek = ::seekTo,
                onSeekBy = { seekTo(positionState.longValue + it) },
                onInteraction = {},
            )
        }
    }
}

private suspend fun readAudioMetadata(file: File): AudioMetadata = withContext(Dispatchers.IO) {
    val r = MediaMetadataRetriever()
    try {
        r.setDataSource(file.absolutePath)
        AudioMetadata(
            artwork = r.embeddedPicture?.let { decodeScaledPicture(it, 640) },
            artist = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),
            album = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM),
        )
    } catch (_: Exception) { AudioMetadata(null, null, null) }
    finally { runCatching { r.release() } }
}

private fun decodeScaledPicture(bytes: ByteArray, maxW: Int): Bitmap? = runCatching {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    var s = 1; while (opts.outWidth / (s * 2) >= maxW) s *= 2
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = s })?.let { scaleDown(it, maxW) }
}.getOrNull()
