@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.crazylabs.localsendplus.ui.files

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.data.model.formatBytes
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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
        localFile = file,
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
    localFile: File? = null,
    autoPlay: Boolean = false,
    onOpenExternal: (() -> Unit)? = null,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val thumbnails = remember(localFile) { localFile?.let(::VideoThumbnailLoader) }
    val player = remember(uri, context) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            playWhenReady = autoPlay
            prepare()
        }
    }

    DisposableEffect(thumbnails) {
        onDispose {
            if (thumbnails != null) {
                LocalSendCore.backgroundScope.launch(Dispatchers.IO) { thumbnails.closeAsync() }
            }
        }
    }

    ExoPlayerHost(
        playerKey = uri,
        player = player,
        title = title,
        subtitle = subtitle,
        isVideo = true,
        previewLoader = thumbnails?.let { it::thumbnail },
        startupPreview = {
            if (localFile != null) FileThumbnails.load(localFile) else FileThumbnails.loadVideo(context, uri)
        },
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
