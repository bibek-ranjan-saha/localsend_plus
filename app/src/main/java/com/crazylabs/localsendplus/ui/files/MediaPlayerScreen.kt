@file:OptIn(
    androidx.tv.material3.ExperimentalTvMaterial3Api::class,
    androidx.compose.ui.ExperimentalComposeUiApi::class,
)

package com.crazylabs.localsendplus.ui.files

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvFocusFrame
import com.crazylabs.localsendplus.ui.components.playerTouchGestures
import com.crazylabs.localsendplus.ui.components.touchClickable
import com.crazylabs.localsendplus.ui.components.consumeTaps
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.MotionTokens
import java.io.Closeable
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal enum class MediaKind { IMAGE, VIDEO, AUDIO }

internal fun mediaKind(file: File): MediaKind = when (file.extension.lowercase()) {
    "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif" -> MediaKind.IMAGE
    "mp4", "mkv", "webm", "avi", "mov", "m4v", "3gp", "ts", "mpeg", "mpg" -> MediaKind.VIDEO
    else -> MediaKind.AUDIO
}

private val audioExtensions = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "oga", "opus", "wma", "amr", "mka")

/** The media kind for a file name, or null when the app cannot play it. */
internal fun mediaKindOrNull(name: String): MediaKind? {
    val ext = name.substringAfterLast('.', "").lowercase()
    if (ext.isEmpty()) return null
    if (ext in audioExtensions) return MediaKind.AUDIO
    val kind = mediaKind(File(name))
    return if (kind == MediaKind.AUDIO) null else kind
}

/**
 * Full-screen media experience: a video player, a music player, or an image
 * viewer. Deliberately composed as a screen (not a dialog) so the picture owns
 * the whole display and the remote can drive real playback controls.
 */
@Composable
fun MediaPlayerScreen(
    file: File,
    onClose: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: (() -> Unit)? = null,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    shareLabel: String? = null,
) {
    BackHandler { onClose() }
    val view = LocalView.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    // The file manager's search field can still hold focus while the player is
    // being composed. Drop it immediately so the IME never flashes over video.
    LaunchedEffect(Unit) {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    // consumeTaps: the picture viewer has no gesture layer of its own, and taps
    // on it must not fall through to the file list underneath.
    Box(Modifier.fillMaxSize().consumeTaps().background(Color.Black)) {
        when (mediaKind(file)) {
            MediaKind.VIDEO -> VideoPlayer(
                file = file,
                onClose = onClose,
                onShare = onShare,
                onOpenExternal = onOpenExternal,
                onPrevious = onPrevious,
                onNext = onNext,
            )
            MediaKind.AUDIO -> AudioPlayer(
                file = file,
                onClose = onClose,
                onShare = onShare,
                onOpenExternal = onOpenExternal,
            )
            MediaKind.IMAGE -> ImagePlayer(
                file = file,
                onClose = onClose,
                onShare = onShare,
                shareLabel = shareLabel,
                onOpenExternal = onOpenExternal,
            )
        }
    }
}

// ── Video ────────────────────────────────────────────────────────────────────

private data class SeekFeedback(val positionMs: Long, val deltaMs: Long)

@Composable
private fun VideoPlayer(
    file: File,
    onClose: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: (() -> Unit)? = null,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
) {
    var videoView by remember(file) { mutableStateOf<VideoView?>(null) }
    var durationMs by remember(file) { mutableLongStateOf(0L) }
    var positionMs by remember(file) { mutableLongStateOf(0L) }
    var bufferedFraction by remember(file) { mutableFloatStateOf(0f) }
    var playing by remember(file) { mutableStateOf(false) }
    var prepared by remember(file) { mutableStateOf(false) }
    var failed by remember(file) { mutableStateOf(false) }
    var controlsVisible by remember(file) { mutableStateOf(true) }
    var timelineFocused by remember(file) { mutableStateOf(false) }
    var seekFeedback by remember(file) { mutableStateOf<SeekFeedback?>(null) }
    var seekFeedbackVisible by remember(file) { mutableStateOf(false) }
    var seekFeedbackKey by remember(file) { mutableIntStateOf(0) }
    var fileSize by remember(file) { mutableLongStateOf(0L) }
    // Any key press resets the idle timer; the number itself only exists to
    // restart the auto-hide effect without re-keying on every progress tick.
    var interaction by remember(file) { mutableIntStateOf(0) }
    val surfaceFocus = remember(file) { FocusRequester() }
    val playFocus = remember(file) { FocusRequester() }
    val focusScope = rememberCoroutineScope()
    val thumbnails = remember(file) { VideoThumbnailLoader(file) }
    val accent = AppTheme.colors.accent

    DisposableEffect(file) {
        onDispose {
            runCatching { videoView?.stopPlayback() }
            LocalSendCore.backgroundScope.launch(Dispatchers.IO) { thumbnails.close() }
        }
    }

    LaunchedEffect(file) {
        fileSize = withContext(Dispatchers.IO) { file.length() }
    }

    fun seekTo(target: Long, feedbackDelta: Long? = null) {
        if (!prepared) return
        val clamped = target.coerceIn(0L, durationMs.coerceAtLeast(0L))
        videoView?.seekTo(clamped.toInt())
        positionMs = clamped
        if (feedbackDelta != null) {
            seekFeedback = SeekFeedback(clamped, feedbackDelta)
            seekFeedbackVisible = true
            seekFeedbackKey++
        }
    }

    fun seekBy(deltaMs: Long) {
        if (!prepared) return
        seekTo(positionMs + deltaMs, deltaMs)
    }

    fun togglePlay() {
        if (!prepared || failed) return
        videoView?.let { view ->
            if (playing) view.pause() else {
                if (durationMs > 0 && positionMs >= durationMs - 500) view.seekTo(0)
                view.start()
            }
            playing = !playing
        }
    }

    LaunchedEffect(playFocus, prepared) {
        if (prepared) {
            delay(120)
            if (controlsVisible) runCatching { playFocus.requestFocus() }
        }
    }

    // Hide chrome after a few seconds of inactivity while the film plays. Keep
    // it up while the progress bar has focus so scrubbing never loses its
    // preview bubble.
    LaunchedEffect(interaction, playing, prepared, failed, controlsVisible, timelineFocused) {
        if (controlsVisible && playing && prepared && !failed && !timelineFocused) {
            delay(4_500)
            controlsVisible = false
            runCatching { surfaceFocus.requestFocus() }
        }
    }

    // The seek toast lingers just long enough to read the new timestamp, then
    // fades out. Re-seeking restarts the timer instead of stacking overlays.
    LaunchedEffect(seekFeedbackKey) {
        if (seekFeedbackKey > 0) {
            delay(950)
            seekFeedbackVisible = false
        }
    }

    LaunchedEffect(videoView, playing, prepared) {
        if (!prepared || !playing) return@LaunchedEffect
        while (isActive) {
            positionMs = videoView?.currentPosition?.toLong() ?: positionMs
            bufferedFraction = ((videoView?.bufferPercentage ?: 0) / 100f).coerceIn(0f, 1f)
            delay(300)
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
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                VideoView(context).apply {
                    isFocusable = false
                    isFocusableInTouchMode = false
                    setOnPreparedListener { player ->
                        durationMs = player.duration.toLong().coerceAtLeast(0L)
                        prepared = true
                        start()
                        playing = true
                    }
                    setOnCompletionListener {
                        playing = false
                        positionMs = durationMs
                        controlsVisible = true
                    }
                    setOnErrorListener { _, _, _ ->
                        failed = true
                        playing = false
                        controlsVisible = true
                        true
                    }
                    setVideoURI(Uri.fromFile(file))
                    videoView = this
                }
            },
        )

        // The invisible focus target that owns the hidden-controls state.
        // Pressing OK toggles playback, left/right scrubs, up/down reveals the
        // controls — exactly the remote grammar of a streaming app. The same
        // surface handles touch: tap shows/hides the chrome, double-tap plays
        // or pauses, and a horizontal drag scrubs with a live timestamp.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .playerTouchGestures(
                    enabled = prepared && !failed,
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
                    onSeekPreview = { target, delta ->
                        seekFeedback = SeekFeedback(target, delta)
                        seekFeedbackVisible = true
                        seekFeedbackKey++
                        interaction++
                        controlsVisible = true
                    },
                    onSeekCommit = { target, delta -> seekTo(target, delta) },
                )
                .focusRequester(surfaceFocus)
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (event.key) {
                        Key.DirectionLeft -> {
                            seekBy(-10_000)
                            interaction++
                            true
                        }
                        Key.DirectionRight -> {
                            seekBy(10_000)
                            interaction++
                            true
                        }
                        Key.DirectionUp, Key.DirectionDown -> {
                            interaction++
                            controlsVisible = true
                            // Compose the chrome first, then move focus into it.
                            focusScope.launch {
                                delay(70)
                                runCatching { playFocus.requestFocus() }
                            }
                            true
                        }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                            togglePlay()
                            interaction++
                            controlsVisible = true
                            true
                        }
                        else -> false
                    }
                }
                .focusable(),
        )

        if (!prepared && !failed) {
            Text(
                text = stringResource(R.string.media_preparing),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 15.sp,
                modifier = Modifier.align(Alignment.Center),
            )
        }
        if (failed) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(stringResource(R.string.media_playback_failed), color = Color.White, fontSize = 18.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (onOpenExternal != null) {
                        TvButton(
                            label = stringResource(R.string.open_with_another_app),
                            primary = true,
                            onClick = onOpenExternal,
                        )
                    }
                    TvButton(
                        label = stringResource(R.string.close),
                        primary = onOpenExternal == null,
                        onClick = onClose,
                    )
                }
            }
        }

        // A remote seek should give the same feedback as a streaming player:
        // the jump direction plus the exact timestamp the video landed on.
        AnimatedVisibility(
            visible = seekFeedbackVisible,
            enter = fadeIn(tween(120)) + scaleIn(tween(160), initialScale = 0.9f),
            exit = fadeOut(tween(180)) + scaleOut(tween(180), targetScale = 0.94f),
            modifier = Modifier.align(Alignment.Center),
        ) {
            seekFeedback?.let { feedback ->
                Row(
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.8f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = formatSeekDelta(feedback.deltaMs),
                        color = accent,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(
                        Modifier
                            .width(1.dp)
                            .height(28.dp)
                            .background(Color.White.copy(alpha = 0.22f)),
                    )
                    Text(
                        text = formatPlaybackTime(feedback.positionMs),
                        color = Color.White,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(tween(MotionTokens.ComponentEnterMs)),
            exit = fadeOut(tween(MotionTokens.ComponentExitMs)),
        ) {
            PlaybackChrome(
                title = file.name,
                subtitle = if (fileSize > 0L) formatBytes(fileSize) else "",
                playing = playing,
                prepared = prepared,
                failed = failed,
                positionMs = positionMs,
                durationMs = durationMs,
                bufferedFraction = bufferedFraction,
                accent = accent,
                previewLoader = thumbnails::thumbnail,
                fallbackArt = null,
                playFocus = playFocus,
                onClose = onClose,
                onShare = onShare,
                onTogglePlay = ::togglePlay,
                onSeek = ::seekTo,
                onSeekBy = ::seekBy,
                onInteraction = { interaction++ },
                onTimelineFocusChanged = { timelineFocused = it },
                onPrevious = onPrevious,
                onNext = onNext,
            )
        }
    }
}

// ── Audio ────────────────────────────────────────────────────────────────────

private data class AudioMetadata(
    val artwork: Bitmap?,
    val artist: String?,
    val album: String?,
)

@Composable
private fun AudioPlayer(
    file: File,
    onClose: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: (() -> Unit)? = null,
) {
    val colors = AppTheme.colors
    var player by remember(file) { mutableStateOf<MediaPlayer?>(null) }
    var durationMs by remember(file) { mutableLongStateOf(0L) }
    var positionMs by remember(file) { mutableLongStateOf(0L) }
    var bufferedFraction by remember(file) { mutableFloatStateOf(1f) }
    var playing by remember(file) { mutableStateOf(false) }
    var prepared by remember(file) { mutableStateOf(false) }
    var failed by remember(file) { mutableStateOf(false) }
    val playFocus = remember(file) { FocusRequester() }
    val setupScope = rememberCoroutineScope()
    val metadata by produceState(AudioMetadata(null, null, null), file) {
        value = withContext(Dispatchers.IO) { readAudioMetadata(file) }
    }
    val accent = colors.accent

    DisposableEffect(file) {
        val mediaPlayer = MediaPlayer()
        player = mediaPlayer
        mediaPlayer.setOnPreparedListener { preparedPlayer ->
            durationMs = preparedPlayer.duration.toLong().coerceAtLeast(0L)
            prepared = true
            preparedPlayer.start()
            playing = true
        }
        mediaPlayer.setOnCompletionListener {
            playing = false
            positionMs = durationMs
        }
        mediaPlayer.setOnErrorListener { _, _, _ ->
            failed = true
            playing = false
            true
        }
        val setup = setupScope.launch {
            try {
                // Probing the container can take hundreds of milliseconds on a
                // slow TV/network mount. Keep it off the thread that must draw
                // the player's first frame.
                withContext(Dispatchers.IO) { mediaPlayer.setDataSource(file.absolutePath) }
                if (player === mediaPlayer) mediaPlayer.prepareAsync()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
            }
        }
        onDispose {
            playing = false
            setup.cancel()
            player = null
            LocalSendCore.backgroundScope.launch(Dispatchers.IO) {
                runCatching { mediaPlayer.release() }
            }
        }
    }

    LaunchedEffect(playFocus, prepared) {
        if (prepared) {
            delay(120)
            runCatching { playFocus.requestFocus() }
        }
    }

    LaunchedEffect(player, prepared, playing) {
        if (!prepared || !playing) return@LaunchedEffect
        while (isActive) {
            positionMs = player?.currentPosition?.toLong() ?: positionMs
            delay(300)
        }
    }

    fun seekTo(target: Long) {
        if (!prepared) return
        val clamped = target.coerceIn(0L, durationMs.coerceAtLeast(0L))
        runCatching { player?.seekTo(clamped.toInt()) }
        positionMs = clamped
    }

    fun togglePlay() {
        if (!prepared || failed) return
        player?.let { mediaPlayer ->
            if (playing) mediaPlayer.pause() else {
                if (durationMs > 0 && positionMs >= durationMs - 500) mediaPlayer.seekTo(0)
                mediaPlayer.start()
            }
            playing = !playing
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(accent.copy(alpha = 0.42f), Color(0xFF0B0B0D), Color.Black),
                ),
            ),
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(top = 44.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            AlbumArt(
                bitmap = metadata.artwork,
                accent = accent,
                modifier = Modifier.size(280.dp),
            )
            Spacer(Modifier.height(28.dp))
            Text(
                text = file.name.substringBeforeLast('.'),
                color = Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 80.dp),
            )
            val subtitle = listOfNotNull(metadata.artist, metadata.album)
                .filter { it.isNotBlank() }
                .joinToString("  ·  ")
            Text(
                text = subtitle.ifBlank { stringResource(R.string.player_audio_unknown) },
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp, start = 80.dp, end = 80.dp),
            )
        }

        if (failed) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    stringResource(R.string.media_playback_failed),
                    color = Color.White,
                    fontSize = 16.sp,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (onOpenExternal != null) {
                        TvButton(
                            label = stringResource(R.string.open_with_another_app),
                            primary = true,
                            onClick = onOpenExternal,
                        )
                    }
                    TvButton(
                        label = stringResource(R.string.close),
                        primary = onOpenExternal == null,
                        onClick = onClose,
                    )
                }
            }
        }

        // Music keeps its controls visible; there is no video to protect.
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            PlaybackChrome(
                title = file.name.substringBeforeLast('.'),
                subtitle = stringResource(R.string.player_audio_badge),
                playing = playing,
                prepared = prepared,
                failed = failed,
                positionMs = positionMs,
                durationMs = durationMs,
                bufferedFraction = bufferedFraction,
                accent = accent,
                previewLoader = null,
                fallbackArt = metadata.artwork,
                playFocus = playFocus,
                onClose = onClose,
                onShare = onShare,
                onTogglePlay = ::togglePlay,
                onSeek = ::seekTo,
                onInteraction = {},
                showHeader = false,
            )
        }
    }
}

@Composable
private fun AlbumArt(bitmap: Bitmap?, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        colors = androidx.tv.material3.SurfaceDefaults.colors(containerColor = Color.White.copy(alpha = 0.08f)),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Canvas(Modifier.size(96.dp)) {
                    drawCircle(color = accent.copy(alpha = 0.85f), radius = size.minDimension / 2)
                    drawCircle(color = Color.Black.copy(alpha = 0.78f), radius = size.minDimension * 0.18f)
                }
            }
        }
    }
}

private suspend fun readAudioMetadata(file: File): AudioMetadata = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(file.absolutePath)
        val art = retriever.embeddedPicture?.let { decodeScaledPicture(it, 640) }
        AudioMetadata(
            artwork = art,
            artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST),
            album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM),
        )
    } catch (_: Exception) {
        AudioMetadata(null, null, null)
    } finally {
        runCatching { retriever.release() }
    }
}

// ── Image ────────────────────────────────────────────────────────────────────

@Composable
private fun ImagePlayer(
    file: File,
    onClose: () -> Unit,
    onShare: () -> Unit,
    shareLabel: String? = null,
    onOpenExternal: (() -> Unit)? = null,
) {
    var failed by remember(file) { mutableStateOf(false) }
    val bitmap by produceState<Bitmap?>(null, file) {
        val decoded = withContext(Dispatchers.IO) { decodeImage(file, 1920, 1080) }
        failed = decoded == null
        value = decoded
    }
    val closeFocus = remember(file) { FocusRequester() }

    LaunchedEffect(file) {
        delay(120)
        runCatching { closeFocus.requestFocus() }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        bitmap?.let {
            Image(
                bitmap = it.asImageBitmap(),
                contentDescription = file.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (bitmap == null) {
            Text(
                text = stringResource(if (failed) R.string.image_preview_failed else R.string.media_preparing),
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 15.sp,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        Box(
            Modifier.fillMaxWidth().height(130.dp).align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.82f), Color.Transparent))),
        )
        Text(
            text = file.name,
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.TopStart).padding(horizontal = 36.dp, vertical = 28.dp),
        )

        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(28.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TvButton(
                label = shareLabel ?: stringResource(R.string.action_share),
                containerColor = Color.White.copy(alpha = 0.14f),
                contentColor = Color.White,
                onClick = onShare,
            )
            if (failed && onOpenExternal != null) {
                TvButton(
                    label = stringResource(R.string.open_with_another_app),
                    containerColor = Color.White.copy(alpha = 0.14f),
                    contentColor = Color.White,
                    onClick = onOpenExternal,
                )
            }
            TvButton(
                label = stringResource(R.string.close),
                primary = true,
                modifier = Modifier.focusRequester(closeFocus),
                onClick = onClose,
            )
        }
    }
}

// ── Shared playback chrome ──────────────────────────────────────────────────

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun PlaybackChrome(
    title: String,
    subtitle: String,
    playing: Boolean,
    prepared: Boolean,
    failed: Boolean,
    positionMs: Long,
    durationMs: Long,
    bufferedFraction: Float,
    accent: Color,
    previewLoader: (suspend (Long) -> Bitmap?)?,
    fallbackArt: Bitmap?,
    playFocus: FocusRequester,
    onClose: () -> Unit,
    onShare: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onInteraction: () -> Unit,
    onTimelineFocusChanged: (Boolean) -> Unit = {},
    showHeader: Boolean = true,
    onSeekBy: ((Long) -> Unit)? = null,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    shareLabel: String? = null,
) {
    Box(Modifier.fillMaxSize()) {
        if (showHeader) {
            Box(
                Modifier.fillMaxWidth().height(150.dp).align(Alignment.TopCenter)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.86f), Color.Transparent))),
            )
            Column(
                modifier = Modifier.align(Alignment.TopStart).padding(horizontal = 44.dp, vertical = 30.dp),
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 900.dp),
                )
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.94f)),
                    ),
                )
                .padding(horizontal = 44.dp, vertical = 22.dp),
        ) {
            PlayerTimeline(
                positionMs = positionMs,
                durationMs = durationMs,
                bufferedFraction = bufferedFraction,
                accent = accent,
                previewLoader = previewLoader,
                fallbackArt = fallbackArt,
                onSeek = onSeek,
                onInteraction = onInteraction,
                onFocusChanged = onTimelineFocusChanged,
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PlayerIconButton(
                    label = stringResource(R.string.media_seek_back),
                    onClick = {
                        onInteraction()
                        onSeekBy?.invoke(-10_000) ?: onSeek(positionMs - 10_000)
                    },
                ) { Text("−10s", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }

                PlayerIconButton(
                    label = if (playing) stringResource(R.string.media_pause) else stringResource(R.string.media_play),
                    onClick = {
                        onInteraction()
                        onTogglePlay()
                    },
                    size = 62.dp,
                    primary = true,
                    focusRequester = playFocus,
                ) { PlayPauseGlyph(playing = playing, color = Color.Black) }

                PlayerIconButton(
                    label = stringResource(R.string.media_seek_forward),
                    onClick = {
                        onInteraction()
                        onSeekBy?.invoke(10_000) ?: onSeek(positionMs + 10_000)
                    },
                ) { Text("+10s", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }

                Spacer(Modifier.weight(1f))

                if (!prepared && !failed) {
                    Text(
                        stringResource(R.string.player_buffering),
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 13.sp,
                    )
                }
                TvButton(
                    label = shareLabel ?: stringResource(R.string.action_share),
                    containerColor = Color.White.copy(alpha = 0.14f),
                    contentColor = Color.White,
                    onClick = onShare,
                )
                TvButton(
                    label = stringResource(R.string.close),
                    containerColor = Color.White.copy(alpha = 0.14f),
                    contentColor = Color.White,
                    onClick = onClose,
                )
            }

            // Folder navigation sits below the seek controls so it is a
            // separate, deliberate step from jumping within the current video.
            if (onPrevious != null || onNext != null) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    onPrevious?.let { action ->
                        TvButton(
                            label = stringResource(R.string.player_previous),
                            compact = true,
                            containerColor = Color.White.copy(alpha = 0.12f),
                            contentColor = Color.White,
                            onClick = action,
                        )
                    }
                    onNext?.let { action ->
                        TvButton(
                            label = stringResource(R.string.player_next),
                            compact = true,
                            containerColor = Color.White.copy(alpha = 0.12f),
                            contentColor = Color.White,
                            onClick = action,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PlayerIconButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    primary: Boolean = false,
    focusRequester: FocusRequester? = null,
    content: @Composable () -> Unit,
) {
    val colors = AppTheme.colors
    var focused by remember { mutableStateOf(false) }
    val background = if (primary) colors.accent else Color.White.copy(alpha = 0.14f)

    TvFocusFrame(
        focused = focused,
        cornerRadius = size / 2,
        ringColor = colors.focusRing,
        modifier = modifier,
    ) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .size(size)
                .touchClickable(onClick = onClick)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .onFocusChanged { focused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(CircleShape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = background,
                focusedContainerColor = background,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.94f),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
        }
    }
}

@Composable
private fun PlayPauseGlyph(playing: Boolean, color: Color) {
    Canvas(Modifier.size(22.dp)) {
        if (playing) {
            val barWidth = size.width * 0.24f
            val gap = size.width * 0.18f
            drawRoundRect(
                color = color,
                topLeft = Offset(size.width * 0.16f, size.height * 0.08f),
                size = Size(barWidth, size.height * 0.84f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()),
            )
            drawRoundRect(
                color = color,
                topLeft = Offset(size.width * 0.16f + barWidth + gap, size.height * 0.08f),
                size = Size(barWidth, size.height * 0.84f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()),
            )
        } else {
            val path = Path().apply {
                moveTo(size.width * 0.2f, size.height * 0.06f)
                lineTo(size.width * 0.94f, size.height * 0.5f)
                lineTo(size.width * 0.2f, size.height * 0.94f)
                close()
            }
            drawPath(path, color)
        }
    }
}

// ── Timeline with a low-resolution preview ──────────────────────────────────

@Composable
private fun PlayerTimeline(
    positionMs: Long,
    durationMs: Long,
    bufferedFraction: Float,
    accent: Color,
    previewLoader: (suspend (Long) -> Bitmap?)?,
    fallbackArt: Bitmap?,
    onSeek: (Long) -> Unit,
    onInteraction: () -> Unit,
    onFocusChanged: (Boolean) -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    var scrubMs by remember { mutableStateOf<Long?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    val shownMs = scrubMs ?: positionMs
    val fraction = if (durationMs > 0) (shownMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val trackHeight by animateDpAsState(
        targetValue = if (focused || scrubMs != null) 10.dp else 5.dp,
        animationSpec = tween(MotionTokens.ProgressDurationMs),
        label = "trackHeight",
    )
    val bubbleAlpha by animateFloatAsState(
        targetValue = if (focused || scrubMs != null) 1f else 0f,
        animationSpec = tween(MotionTokens.ControlColorDurationMs),
        label = "previewAlpha",
    )
    val timeColor = Color.White.copy(alpha = 0.72f)

    // Fetch a small preview only after the d-pad pauses on a spot. The loader
    // caches per second and scales to ~320 px, so scrubbing stays cheap.
    val previewTarget = scrubMs ?: if (focused) (positionMs / 1_000L) * 1_000L else null
    LaunchedEffect(previewTarget) {
        val target = previewTarget ?: return@LaunchedEffect
        preview = null
        delay(110)
        preview = previewLoader?.invoke(target)
    }

    // A short pause commits the seek, so the user can scrub without every
    // keypress stuttering the decoder. OK commits immediately.
    LaunchedEffect(scrubMs) {
        val target = scrubMs ?: return@LaunchedEffect
        delay(900)
        onSeek(target)
        scrubMs = null
    }

    fun step(deltaMs: Long) {
        if (durationMs <= 0) return
        val base = scrubMs ?: positionMs
        scrubMs = (base + deltaMs).coerceIn(0L, durationMs)
        onInteraction()
    }

    fun commit() {
        val target = scrubMs ?: return
        onSeek(target)
        scrubMs = null
    }

    Column(Modifier.fillMaxWidth()) {
        BoxWithConstraints(
            // Zero-height anchor: the bubble is drawn upward over the picture
            // instead of reserving a large strip of the video when not in use.
            Modifier.fillMaxWidth().height(0.dp),
            contentAlignment = Alignment.BottomStart,
        ) {
            if (bubbleAlpha > 0.01f) {
                val bubbleWidth = 196.dp
                val maxOffset = (maxWidth - bubbleWidth).coerceAtLeast(0.dp)
                val x = maxOffset * fraction
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .offset(x = x)
                        .width(bubbleWidth)
                        .wrapContentHeight(Alignment.Bottom, unbounded = true)
                        .graphicsAlpha(bubbleAlpha)
                        .background(Color.Black.copy(alpha = 0.9f), RoundedCornerShape(10.dp))
                        .padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val image = preview ?: fallbackArt
                    if (image != null) {
                        Image(
                            bitmap = image.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(84.dp)
                                .background(Color.Black, RoundedCornerShape(7.dp)),
                        )
                    } else {
                        Box(
                            Modifier.fillMaxWidth().height(72.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("♪", color = accent, fontSize = 26.sp)
                        }
                    }
                    Text(
                        text = formatPlaybackTime(shownMs),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(top = 5.dp),
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                // Touch scrubbing: tap jumps, drag previews live and commits on
                // release. The remote path below is unchanged.
                .pointerInput(durationMs) {
                    if (durationMs <= 0L) return@pointerInput
                    detectTapGestures { offset ->
                        val width = size.width.coerceAtLeast(1)
                        onInteraction()
                        onSeek((offset.x / width * durationMs).toLong().coerceIn(0L, durationMs))
                    }
                }
                .pointerInput(durationMs) {
                    if (durationMs <= 0L) return@pointerInput
                    val width = size.width.coerceAtLeast(1)
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            onInteraction()
                            scrubMs = (offset.x / width * durationMs).toLong().coerceIn(0L, durationMs)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            onInteraction()
                            scrubMs = (change.position.x / width * durationMs)
                                .toLong().coerceIn(0L, durationMs)
                        },
                        onDragEnd = { commit() },
                        onDragCancel = { scrubMs = null },
                    )
                }
                .onFocusChanged {
                    focused = it.isFocused
                    onFocusChanged(it.isFocused)
                    if (!it.isFocused) commit()
                }
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (event.key) {
                        Key.DirectionLeft -> { step(-10_000); true }
                        Key.DirectionRight -> { step(10_000); true }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { commit(); true }
                        else -> false
                    }
                }
                .focusable(),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxWidth().height(trackHeight)) {
                val radius = size.height / 2
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.22f),
                    size = size,
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius),
                )
                if (bufferedFraction > 0f) {
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.36f),
                        size = Size(size.width * bufferedFraction.coerceIn(0f, 1f), size.height),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius),
                    )
                }
                if (fraction > 0f) {
                    drawRoundRect(
                        color = accent,
                        size = Size(size.width * fraction, size.height),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius),
                    )
                }
                if (focused || scrubMs != null) {
                    drawCircle(
                        color = Color.White,
                        radius = 8.dp.toPx(),
                        center = Offset(size.width * fraction, size.height / 2),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = formatPlaybackTime(shownMs),
                color = timeColor,
                fontSize = 12.sp,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = stringResource(R.string.player_seek_hint),
                color = timeColor.copy(alpha = 0.7f),
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 14.dp),
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = formatPlaybackTime(durationMs),
                color = timeColor,
                fontSize = 12.sp,
            )
        }
    }
}

private fun Modifier.graphicsAlpha(alpha: Float): Modifier =
    graphicsLayer { this.alpha = alpha }

internal fun formatPlaybackTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1_000L)
    val hours = totalSeconds / 3_600
    val minutes = (totalSeconds % 3_600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

/** "+10s" / "−0:42" badge shown while scrubbing with a remote or a finger. */
private fun formatSeekDelta(deltaMs: Long): String {
    val sign = if (deltaMs < 0) "\u2212" else "+"
    val totalSeconds = abs(deltaMs) / 1_000L
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return if (minutes > 0) {
        "%s%d:%02d".format(sign, minutes, seconds)
    } else {
        "%s%ds".format(sign, seconds)
    }
}

// ── Thumbnail decoding (small, cached, off the main thread) ─────────────────

private class VideoThumbnailLoader(private val file: File) : Closeable {
    private var retriever: MediaMetadataRetriever? = null
    private val cache = LinkedHashMap<Long, Bitmap>()
    private val mutex = Mutex()

    suspend fun thumbnail(timeMs: Long): Bitmap? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val bucket = timeMs / 1_000L
            cache[bucket]?.let { return@withLock it }
            val frame = try {
                val source = retriever ?: MediaMetadataRetriever().apply {
                    setDataSource(file.absolutePath)
                }.also { retriever = it }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    source.getScaledFrameAtTime(
                        timeMs * 1_000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        320,
                        180,
                    )
                } else {
                    source.getFrameAtTime(timeMs * 1_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?.let { scaleDown(it, 320) }
                }
            } catch (_: Exception) {
                null
            }
            if (frame != null) {
                if (cache.size >= 12) {
                    val oldest = cache.keys.firstOrNull()
                    if (oldest != null) cache.remove(oldest)
                }
                cache[bucket] = frame
            }
            frame
        }
    }

    override fun close() {
        runCatching { retriever?.release() }
        retriever = null
        cache.clear()
    }
}

private fun scaleDown(source: Bitmap, maxWidth: Int): Bitmap {
    if (source.width <= maxWidth) return source
    val ratio = maxWidth.toFloat() / source.width
    val height = (source.height * ratio).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(source, maxWidth, height, true)
}

private fun decodeScaledPicture(bytes: ByteArray, maxWidth: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= maxWidth) sample *= 2
    BitmapFactory.decodeByteArray(
        bytes,
        0,
        bytes.size,
        BitmapFactory.Options().apply { inSampleSize = sample },
    )?.let { scaleDown(it, maxWidth) }
}.getOrNull()

private fun decodeImage(file: File, maxWidth: Int, maxHeight: Int): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    var sample = 1
    while (bounds.outWidth / (sample * 2) >= maxWidth ||
        bounds.outHeight / (sample * 2) >= maxHeight
    ) {
        sample *= 2
    }
    BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
}.getOrNull()
