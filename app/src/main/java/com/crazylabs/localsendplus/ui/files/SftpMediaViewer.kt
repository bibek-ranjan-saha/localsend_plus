package com.crazylabs.localsendplus.ui.files

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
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
    ViewerSurface(onClose) {
        key(entry.path) {
            when (mediaKindOrNull(entry.name)) {
                MediaKind.IMAGE -> RemoteImage(entry, client, status, onClose, onDownload, onPrevious, onNext)
                MediaKind.VIDEO -> RemoteStream(entry, client, video = true, status, onClose, onDownload, onPrevious, onNext)
                MediaKind.AUDIO -> RemoteStream(entry, client, video = false, status, onClose, onDownload, onPrevious, onNext)
                null -> LaunchedEffect(Unit) { onClose() }
            }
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
    status: String?,
    onClose: () -> Unit,
    onDownload: () -> Unit,
    onPrevious: (() -> Unit)?,
    onNext: (() -> Unit)?,
) {
    val context = LocalContext.current
    var percent by remember { mutableIntStateOf(0) }
    val load by produceState<ImageLoad>(ImageLoad.Loading, entry.path) {
        value = try {
            val target = withContext(Dispatchers.IO) { previewFile(context, entry.name) }
            client.download(entry.path, target) { received ->
                if (entry.size > 0) percent = (100 * received / entry.size).toInt().coerceIn(0, 100)
            }
            ImageLoad.Ready(target)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            FirebaseDiagnostics.recordException(error)
            ImageLoad.Failed
        }
    }
    when (val state = load) {
        ImageLoad.Loading -> ViewerStatus(
            label = if (entry.size > 0) stringResource(R.string.sftp_downloading, percent) else stringResource(R.string.sftp_loading),
            title = entry.name, onClose = onClose,
        )
        ImageLoad.Failed -> ViewerStatus(
            label = stringResource(R.string.image_preview_failed), title = entry.name, onClose = onClose,
            failed = true, actionLabel = stringResource(R.string.sftp_download), onAction = onDownload,
        )
        is ImageLoad.Ready -> ImagePlayer(
            title = entry.name,
            subtitle = status.orEmpty(),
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
    val context = LocalContext.current
    val player = remember(entry.path) {
        val uri = Uri.Builder().scheme("sftp").authority("server").path(entry.path).build()
        val dataSource = SftpDataSource.Factory(client::openStreamChannel, entry.path, uri)
        val builder = if (video) videoPlayerBuilder(context, local = false) else ExoPlayer.Builder(context)
        builder.setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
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
