package com.crazylabs.localsendplus.ui.files

import android.content.Context
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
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
import com.crazylabs.localsendplus.ui.components.playerTouchGestures
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.MotionTokens
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Opens a file from the SFTP server without saving it first.
 *
 * - Video and audio stream through Media3, so playback starts in seconds and
 *   seeking only reads the part that is needed.
 * - Images are small, so they are fetched into a temporary cache and shown in
 *   the app's image viewer.
 *
 * [status] is a short line from the browser, such as download progress, shown
 * under the title. [onDownload] saves the file to the receive folder.
 */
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
    // The browser stays composed underneath. Keep the remote's focus inside
    // the player so arrow keys never wander into the list behind it.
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

// ── Images ──────────────────────────────────────────────────────────────────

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

/**
 * A cache file for one image preview. Older previews are removed first, so
 * the cache never holds more than the picture on screen.
 */
private fun previewFile(context: Context, name: String): File {
    val directory = File(context.cacheDir, "sftp-preview")
    directory.listFiles()?.forEach { runCatching { it.delete() } }
    directory.mkdirs()
    val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(80)
    return File(directory, safeName.ifBlank { "preview" })
}

// ── Video and audio ─────────────────────────────────────────────────────────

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
    val colors = AppTheme.colors
    val accent = colors.accent
    val focusScope = rememberCoroutineScope()

    var durationMs by remember(entry.path) { mutableLongStateOf(0L) }
    var positionMs by remember(entry.path) { mutableLongStateOf(0L) }
    var bufferedFraction by remember(entry.path) { mutableFloatStateOf(0f) }
    var playing by remember(entry.path) { mutableStateOf(false) }
    var prepared by remember(entry.path) { mutableStateOf(false) }
    var failed by remember(entry.path) { mutableStateOf(false) }
    var controlsVisible by remember(entry.path) { mutableStateOf(true) }
    var timelineFocused by remember(entry.path) { mutableStateOf(false) }
    var interaction by remember(entry.path) { mutableIntStateOf(0) }
    val surfaceFocus = remember(entry.path) { FocusRequester() }
    val playFocus = remember(entry.path) { FocusRequester() }

    val player = remember(entry.path) {
        val uri = Uri.Builder().scheme("sftp").authority("server").path(entry.path).build()
        val dataSource = SftpDataSource.Factory(client::openStreamChannel, entry.path, uri)
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(uri))
                prepare()
                playWhenReady = true
            }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    prepared = true
                    val duration = player.duration
                    if (duration != C.TIME_UNSET) durationMs = duration.coerceAtLeast(0L)
                }
                if (state == Player.STATE_ENDED) {
                    positionMs = durationMs
                    controlsVisible = true
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                playing = isPlaying
            }

            override fun onPlayerError(error: PlaybackException) {
                FirebaseDiagnostics.recordException(error)
                failed = true
                controlsVisible = true
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    fun seekTo(target: Long) {
        if (!prepared) return
        val clamped = target.coerceIn(0L, durationMs.coerceAtLeast(0L))
        player.seekTo(clamped)
        positionMs = clamped
    }

    fun seekBy(deltaMs: Long) = seekTo(positionMs + deltaMs)

    fun togglePlay() {
        if (!prepared || failed) return
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            player.play()
        }
    }

    // Position and buffer, while something is playing or loading.
    LaunchedEffect(player) {
        while (isActive) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            bufferedFraction = (player.bufferedPercentage / 100f).coerceIn(0f, 1f)
            delay(300)
        }
    }

    LaunchedEffect(prepared) {
        if (prepared) {
            delay(120)
            if (controlsVisible) runCatching { playFocus.requestFocus() }
        }
    }

    // Video hides its controls after a few quiet seconds; audio keeps them.
    LaunchedEffect(interaction, playing, prepared, failed, controlsVisible, timelineFocused) {
        if (video && controlsVisible && playing && prepared && !failed && !timelineFocused) {
            delay(4_500)
            controlsVisible = false
            runCatching { surfaceFocus.requestFocus() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown) {
                    interaction++
                    if (!controlsVisible) controlsVisible = true
                }
                false
            },
    ) {
        if (video) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { viewContext ->
                    PlayerView(viewContext).apply {
                        useController = false
                        isFocusable = false
                        isFocusableInTouchMode = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShutterBackgroundColor(AndroidColor.BLACK)
                        this.player = player
                    }
                },
                update = { it.player = player },
            )
        } else {
            AudioArtwork(title = entry.name.substringBeforeLast('.'), playing = playing)
        }

        // Owns the remote while the controls are hidden: OK plays or pauses,
        // left and right jump 10 seconds, up and down bring the controls back.
        // On touch screens the same surface provides tap/double-tap controls
        // and drag-to-seek; audio keeps its always-visible chrome.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .playerTouchGestures(
                    enabled = video && prepared && !failed,
                    durationMs = durationMs,
                    positionMs = positionMs,
                    onInteraction = { interaction++ },
                    onTap = {
                        interaction++
                        controlsVisible = !controlsVisible
                        if (!controlsVisible) runCatching { surfaceFocus.requestFocus() }
                    },
                    onDoubleTap = {
                        togglePlay()
                        interaction++
                        controlsVisible = true
                    },
                    onSeekPreview = { target, _ -> seekTo(target) },
                    onSeekCommit = { target, _ -> seekTo(target) },
                )
                .focusRequester(surfaceFocus)
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (event.key) {
                        Key.DirectionLeft -> {
                            seekBy(-10_000)
                            true
                        }
                        Key.DirectionRight -> {
                            seekBy(10_000)
                            true
                        }
                        Key.DirectionUp, Key.DirectionDown -> {
                            controlsVisible = true
                            focusScope.launch {
                                delay(70)
                                runCatching { playFocus.requestFocus() }
                            }
                            true
                        }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            togglePlay()
                            controlsVisible = true
                            true
                        }
                        else -> false
                    }
                }
                .focusable(),
        )

        if (!prepared && !failed) CenteredMessage(stringResource(R.string.media_preparing))
        if (failed) FailedMessage(onClose = onClose, onDownload = onDownload)

        AnimatedVisibility(
            visible = controlsVisible && !failed,
            enter = fadeIn(tween(MotionTokens.ComponentEnterMs)),
            exit = fadeOut(tween(MotionTokens.ComponentExitMs)),
        ) {
            PlaybackChrome(
                title = entry.name,
                subtitle = status ?: formatBytes(entry.size),
                playing = playing,
                prepared = prepared,
                failed = failed,
                positionMs = positionMs,
                durationMs = durationMs,
                bufferedFraction = bufferedFraction,
                accent = accent,
                previewLoader = null,
                fallbackArt = null,
                playFocus = playFocus,
                onClose = onClose,
                onShare = onDownload,
                onTogglePlay = ::togglePlay,
                onSeek = ::seekTo,
                onSeekBy = ::seekBy,
                onInteraction = { interaction++ },
                onTimelineFocusChanged = { timelineFocused = it },
                onPrevious = onPrevious,
                onNext = onNext,
                shareLabel = stringResource(R.string.sftp_download),
            )
        }
    }
}

/** A large music note and the track name, for audio without pictures. */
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
            fontSize = 28.sp,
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
    // Takes focus while loading so OK presses do not reach the list behind.
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Box(
        Modifier.fillMaxSize().focusRequester(focus).focusable(),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, color = Color.White.copy(alpha = 0.85f), fontSize = 17.sp)
    }
}

/** Playback failed: offer to save the file instead, or go back. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun FailedMessage(onClose: () -> Unit, onDownload: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { focus.requestFocus() }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.media_playback_failed), color = Color.White, fontSize = 19.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvButton(
                    label = stringResource(R.string.sftp_download),
                    modifier = Modifier.focusRequester(focus),
                    primary = true,
                    onClick = onDownload,
                )
                TvButton(label = stringResource(R.string.close), onClick = onClose)
            }
        }
    }
}
