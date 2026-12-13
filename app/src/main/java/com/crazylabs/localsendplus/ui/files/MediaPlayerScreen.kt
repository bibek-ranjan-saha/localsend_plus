@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.crazylabs.localsendplus.ui.files

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.components.consumeTaps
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
    shareLabel: String? = null,
    onDelete: (() -> Unit)? = null,
) {
    BackHandler { onClose() }
    val view = LocalView.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    Box(Modifier.fillMaxSize().focusGroup().consumeTaps().background(Color.Black)) {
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
                shareLabel = shareLabel,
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
    val context = LocalContext.current
    var fileSize by remember(file) { mutableLongStateOf(0L) }
    val thumbnails = remember(file) { VideoThumbnailLoader(file) }
    val player = remember(file) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            prepare()
            // Start paused so the user can inspect controls (Delete, Open with, Share) before playing.
            playWhenReady = false
        }
    }

    LaunchedEffect(file) {
        fileSize = withContext(Dispatchers.IO) { file.length() }
    }
    DisposableEffect(file) {
        onDispose { LocalSendCore.backgroundScope.launch(Dispatchers.IO) { thumbnails.closeAsync() } }
    }

    ExoPlayerHost(
        playerKey = file,
        player = player,
        title = file.name,
        subtitle = if (fileSize > 0L) formatBytes(fileSize) else "",
        isVideo = true,
        previewLoader = thumbnails::thumbnail,
        primaryErrorLabel = if (onOpenExternal != null) stringResource(R.string.open_with_title) else null,
        onPrimaryErrorAction = onOpenExternal,
        onClose = onClose,
        onShare = onShare,
        onOpenExternal = onOpenExternal,
        onPrevious = onPrevious,
        onNext = onNext,
        onDelete = onDelete,
        allowVolumeBoost = true,
    )
}
