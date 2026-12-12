package com.crazylabs.localsendplus.ui.files

import android.content.Context
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.core.FirebaseDiagnostics
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.data.sftp.RemoteEntry
import com.crazylabs.localsendplus.data.sftp.SftpClient
import com.crazylabs.localsendplus.data.sftp.SftpDataSource
import com.crazylabs.localsendplus.ui.components.AppIcon
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
internal fun SftpMediaViewer(
    entry: RemoteEntry,
    client: SftpClient,
    status: String?,
    onClose: () -> Unit,
    onDownload: () -> Unit,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
) {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusProperties { onExit = { cancelFocusChange() } }
            .focusGroup(),
    ) {
        when (mediaKindOrNull(entry.name)) {
            MediaKind.IMAGE -> RemoteImage(entry, client, onClose, onDownload, onPrevious, onNext)
            MediaKind.VIDEO -> RemoteStream(entry, client, video = true, status, onClose, onDownload, onPrevious, onNext)
            MediaKind.AUDIO -> RemoteStream(entry, client, video = false, status, onClose, onDownload, onPrevious, onNext)
            null -> LaunchedEffect(Unit) { onClose() }
        }
    }
}

private sealed interface ImageLoad {
    data object Loading : ImageLoad
    data class Ready(val file: File) : ImageLoad
    data object Failed : ImageLoad
}

@Composable
private fun RemoteImage(
    entry: RemoteEntry,
    client: SftpClient,
    onClose: () -> Unit,
    onDownload: () -> Unit,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
) {
    val context = LocalContext.current
    val load by produceState<ImageLoad>(ImageLoad.Loading, entry.path) {
        value = ImageLoad.Loading
        value = try {
            val target = withContext(Dispatchers.IO) { previewFile(context, entry.name) }
            client.download(entry.path, target)
            ImageLoad.Ready(target)
        } catch (error: Throwable) {
            FirebaseDiagnostics.recordException(error)
            ImageLoad.Failed
        }
    }
    when (val state = load) {
        ImageLoad.Loading -> {
            BackHandler(onBack = onClose)
            CenteredMessage(stringResource(R.string.media_preparing))
        }
        ImageLoad.Failed -> FailedMessage(onClose = onClose, onDownload = onDownload)
        is ImageLoad.Ready -> MediaPlayerScreen(
            file = state.file,
            onClose = onClose,
            onShare = onDownload,
            shareLabel = stringResource(R.string.sftp_download),
            onPrevious = onPrevious,
            onNext = onNext,
        )
    }
}

private fun previewFile(context: Context, name: String): File {
    val directory = File(context.cacheDir, "sftp-preview")
    directory.listFiles()?.forEach { runCatching { it.delete() } }
    directory.mkdirs()
    val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(80)
    return File(directory, safeName.ifBlank { "preview" })
}

@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
@Composable
private fun RemoteStream(
    entry: RemoteEntry,
    client: SftpClient,
    video: Boolean,
    status: String?,
    onClose: () -> Unit,
    onDownload: () -> Unit,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val player = remember(entry.path) {
        val uri = Uri.Builder().scheme("sftp").authority("server").path(entry.path).build()
        val dataSource = SftpDataSource.Factory(client::openStreamChannel, entry.path, uri)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(uri))
                prepare()
                // Video starts paused so the user can decide whether to play, download, or switch files.
                playWhenReady = !video
            }
    }

    ExoPlayerHost(
        playerKey = entry.path,
        player = player,
        title = entry.name,
        subtitle = status ?: formatBytes(entry.size),
        isVideo = video,
        audioArtwork = { playing -> AudioArtwork(entry.name.substringBeforeLast('.'), playing) },
        shareLabel = stringResource(R.string.sftp_download),
        primaryErrorLabel = stringResource(R.string.sftp_download),
        onPrimaryErrorAction = onDownload,
        onClose = onClose,
        onShare = onDownload,
        onPrevious = onPrevious,
        onNext = onNext,
    )
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun AudioArtwork(title: String, playing: Boolean) {
    val colors = AppTheme.colors
    Column(
        modifier = Modifier.fillMaxSize().padding(bottom = 120.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(168.dp)
                .background(colors.accent.copy(alpha = if (playing) 0.32f else 0.2f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(kind = AppIconKind.MUSIC, tint = Color.White, size = 72.dp)
        }
        Text(
            text = title,
            modifier = Modifier.padding(top = 24.dp, start = 48.dp, end = 48.dp),
            color = Color.White,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun CenteredMessage(text: String) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Box(Modifier.fillMaxSize().focusRequester(focus).focusable(), contentAlignment = Alignment.Center) {
        Text(text = text, color = Color.White.copy(alpha = 0.85f), fontSize = 17.sp)
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun FailedMessage(onClose: () -> Unit, onDownload: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(80); runCatching { focus.requestFocus() } }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.media_playback_failed), color = Color.White, fontSize = 19.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvButton(label = stringResource(R.string.sftp_download), modifier = Modifier.focusRequester(focus), primary = true, onClick = onDownload)
                TvButton(label = stringResource(R.string.close), onClick = onClose)
            }
        }
    }
}
