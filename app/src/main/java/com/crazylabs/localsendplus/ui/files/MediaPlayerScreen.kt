@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.crazylabs.localsendplus.ui.files

import android.app.ActivityManager
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.formatBytes
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun MediaPlayerScreen(
    file: File,
    onClose: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: (() -> Unit)? = null,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { keyboardController?.hide() }
    ViewerSurface(onClose) {
        when (mediaKind(file)) {
            MediaKind.VIDEO -> LocalVideoPlayer(
                file = file,
                onClose = onClose,
                onShare = onShare,
                onOpenExternal = onOpenExternal,
                onPrevious = onPrevious,
                onNext = onNext,
                onDelete = onDelete,
            )
            MediaKind.AUDIO -> AudioPlayer(
                file = file,
                onClose = onClose,
                onShare = onShare,
                onOpenExternal = onOpenExternal,
                onDelete = onDelete,
            )
            MediaKind.IMAGE -> ImagePlayer(
                file = file,
                onClose = onClose,
                onShare = onShare,
                onOpenExternal = onOpenExternal,
                onDelete = onDelete,
            )
        }
    }
}

@Composable
private fun LocalVideoPlayer(
    file: File,
    onClose: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: (() -> Unit)?,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
    onDelete: (() -> Unit)?,
) {
    var fileSize by remember(file) { mutableLongStateOf(0L) }
    LaunchedEffect(file) {
        fileSize = withContext(Dispatchers.IO) { file.length() }
    }
    VideoPlayer(
        uri = Uri.fromFile(file),
        title = file.name,
        subtitle = if (fileSize > 0L) formatBytes(fileSize) else "",
        onClose = onClose,
        onShare = onShare,
        onOpenExternal = onOpenExternal,
        onPrevious = onPrevious,
        onNext = onNext,
        onDelete = onDelete,
    )
}

@Composable
internal fun VideoPlayer(
    uri: Uri,
    title: String,
    subtitle: String,
    onClose: () -> Unit,
    onShare: () -> Unit,
    autoPlay: Boolean = false,
    onOpenExternal: (() -> Unit)? = null,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val local = uri.scheme == ContentResolver.SCHEME_FILE
    val player = remember(uri, context) {
        videoPlayerBuilder(context, local).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            playWhenReady = autoPlay
            prepare()
        }
    }

    ExoPlayerHost(
        playerKey = uri,
        player = player,
        title = title,
        subtitle = subtitle,
        isVideo = true,
        seekTimeoutMs = if (local) 15_000L else 35_000L,
        primaryErrorLabel = if (onOpenExternal != null) stringResource(R.string.open_with_title) else null,
        onPrimaryErrorAction = onOpenExternal,
        onClose = onClose,
        onShare = onShare,
        onOpenExternal = onOpenExternal,
        onPrevious = onPrevious,
        onNext = onNext,
        onDelete = onDelete,
    )
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun videoPlayerBuilder(context: Context, local: Boolean): ExoPlayer.Builder {
    val lowRam = context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
    val loadControl = DefaultLoadControl.Builder().apply {
        if (local) {
            // Local storage can refill quickly after a jump, with less data queued in memory.
            setBufferDurationsMs(
                /* minBufferMs = */ 8_000,
                /* maxBufferMs = */ 20_000,
                /* bufferForPlaybackMs = */ 350,
                /* bufferForPlaybackAfterRebufferMs = */ 1_000,
            )
            setTargetBufferBytes((if (lowRam) 24 else 48) * 1024 * 1024)
        } else if (lowRam) {
            // Keep Media3's network timing policy while lowering the byte target on low-RAM TVs.
            setTargetBufferBytes(32 * 1024 * 1024)
        }
    }.build()
    val renderers = DefaultRenderersFactory(context).setEnableDecoderFallback(true)
    return ExoPlayer.Builder(context, renderers).setLoadControl(loadControl)
}
