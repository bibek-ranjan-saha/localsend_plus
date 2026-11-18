package com.crazylabs.localsendplus.ui.files

import android.graphics.BitmapFactory
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.webkit.MimeTypeMap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.components.POPUP_EXIT_DURATION_MS
import com.crazylabs.localsendplus.ui.components.PopupMotion
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.consumeTaps
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * On-demand details for a single file.
 *
 * Nothing here runs while the browser is scrolling: the overlay is only
 * composed after the user asks for it, and all filesystem/media probing happens
 * on [Dispatchers.IO]. Media tracks are inspected with [MediaExtractor] so the
 * view can report codecs, channel count and sample rate on older TVs where
 * MediaMetadataRetriever exposes only duration and dimensions.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun FileInfoOverlay(file: File, onDismiss: () -> Unit) {
    val colors = AppTheme.colors
    val simpleUi = AppTheme.simpleUi
    val scope = rememberCoroutineScope()
    val closeFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var popupVisible by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    val scrimAlpha by animateFloatAsState(if (popupVisible) 0.82f else 0f, label = "fileInfoScrim")
    val details by produceState<FileDetails?>(initialValue = null, file) {
        value = withContext(Dispatchers.IO) { readFileDetails(file) }
    }

    LaunchedEffect(Unit) {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        popupVisible = true
        delay(80)
        runCatching { closeFocus.requestFocus() }
    }

    fun closeWithAnimation() {
        if (closing) return
        closing = true
        popupVisible = false
        scope.launch {
            delay(if (simpleUi) 0L else POPUP_EXIT_DURATION_MS.toLong())
            onDismiss()
        }
    }

    BackHandler(enabled = !closing) { closeWithAnimation() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .consumeTaps { closeWithAnimation() }
            .background(Color.Black.copy(alpha = scrimAlpha)),
        contentAlignment = Alignment.Center,
    ) {
        PopupMotion(visible = popupVisible) {
            Surface(
                modifier = Modifier.consumeTaps().widthIn(max = 760.dp).fillMaxWidth(0.94f),
                shape = RoundedCornerShape(18.dp),
                colors = SurfaceDefaults.colors(containerColor = colors.card),
            ) {
                Column(
                    modifier = Modifier
                        .heightIn(max = 640.dp)
                        .padding(28.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.file_info_title),
                                color = colors.textMuted,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = file.name,
                                color = colors.textPrimary,
                                fontSize = 23.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 5.dp),
                            )
                        }
                        TvButton(
                            label = stringResource(R.string.close),
                            compact = true,
                            primary = true,
                            modifier = Modifier.focusRequester(closeFocus),
                            onClick = { closeWithAnimation() },
                        )
                    }

                    Spacer(Modifier.height(18.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(colors.textMuted.copy(alpha = 0.18f)),
                    )
                    Spacer(Modifier.height(12.dp))

                    if (details == null) {
                        Text(
                            text = stringResource(R.string.file_info_reading),
                            color = colors.textSecondary,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    } else {
                        val info = details
                        if (info != null) {
                            val pathLabel = stringResource(R.string.file_info_path)
                            val basicRows = listOf(
                                stringResource(R.string.file_info_size) to formatBytes(info.size),
                                stringResource(R.string.file_info_type) to info.typeLabel,
                                stringResource(R.string.file_info_modified) to info.modifiedLabel,
                                pathLabel to info.path,
                            )
                            basicRows.forEach { (label, value) ->
                                FileInfoRow(
                                    label = label,
                                    value = value,
                                    isPath = label == pathLabel,
                                )
                            }

                            val media = info.media
                            if (media != null) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = stringResource(R.string.file_info_media),
                                    color = colors.textMuted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(Modifier.height(2.dp))
                                media.durationMs?.takeIf { it > 0 }?.let {
                                    FileInfoRow(stringResource(R.string.file_info_duration), formatDuration(it))
                                }
                                if ((media.width ?: 0) > 0 && (media.height ?: 0) > 0) {
                                    val fps = media.frameRate
                                        ?.takeIf { it > 0f }
                                        ?.let { String.format(Locale.getDefault(), " · %.2f fps", it) }
                                        .orEmpty()
                                    FileInfoRow(
                                        stringResource(R.string.file_info_resolution),
                                        "${media.width} × ${media.height}$fps",
                                    )
                                }
                                media.videoCodec?.takeIf { it.isNotBlank() }?.let {
                                    FileInfoRow(stringResource(R.string.file_info_video_codec), it)
                                }
                                media.audioCodec?.takeIf { it.isNotBlank() }?.let {
                                    FileInfoRow(stringResource(R.string.file_info_audio_codec), it)
                                }
                                media.bitrate?.takeIf { it > 0 }?.let {
                                    FileInfoRow(stringResource(R.string.file_info_bitrate), formatBitrate(it))
                                }
                                media.audioChannels?.takeIf { it > 0 }?.let {
                                    FileInfoRow(stringResource(R.string.file_info_channels), it.toString())
                                }
                                media.sampleRate?.takeIf { it > 0 }?.let {
                                    FileInfoRow(
                                        stringResource(R.string.file_info_sample_rate),
                                        String.format(Locale.getDefault(), "%.1f kHz", it / 1000f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FileInfoRow(label: String, value: String, isPath: Boolean = false) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = label,
            color = colors.textMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(142.dp),
        )
        Text(
            text = value,
            color = colors.textPrimary,
            fontSize = if (isPath) 12.sp else 14.sp,
            lineHeight = if (isPath) 17.sp else 19.sp,
            modifier = Modifier.weight(1f),
        )
    }
}

private data class FileDetails(
    val size: Long,
    val typeLabel: String,
    val modifiedLabel: String,
    val path: String,
    val media: MediaDetails?,
)

private data class MediaDetails(
    val durationMs: Long? = null,
    val width: Int? = null,
    val height: Int? = null,
    val videoCodec: String? = null,
    val audioCodec: String? = null,
    val bitrate: Int? = null,
    val audioChannels: Int? = null,
    val sampleRate: Int? = null,
    val frameRate: Float? = null,
)

private fun readFileDetails(file: File): FileDetails {
    val extension = file.extension.lowercase(Locale.US)
    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
    val typeLabel = when {
        mime != null && extension.isNotBlank() -> "$mime · ${extension.uppercase(Locale.US)}"
        mime != null -> mime
        extension.isNotBlank() -> extension.uppercase(Locale.US)
        else -> "Unknown"
    }
    val modified = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        .format(Date(file.lastModified()))
    return FileDetails(
        size = file.length(),
        typeLabel = typeLabel,
        modifiedLabel = modified,
        path = file.absolutePath,
        media = when {
            extension in VideoExtensions -> readMediaDetails(file)
            extension in AudioExtensions -> readMediaDetails(file)
            extension in ImageExtensions -> readImageDetails(file)
            else -> null
        },
    )
}

private fun readImageDetails(file: File): MediaDetails? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    MediaDetails(width = bounds.outWidth, height = bounds.outHeight)
}.getOrNull()

private fun readMediaDetails(file: File): MediaDetails? {
    var durationMs: Long? = null
    var width: Int? = null
    var height: Int? = null
    var rotation: Int? = null
    var bitrate: Int? = null
    var videoCodec: String? = null
    var audioCodec: String? = null
    var audioChannels: Int? = null
    var sampleRate: Int? = null
    var frameRate: Float? = null

    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(file.absolutePath)
        durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull()
        bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
            ?.toIntOrNull()
        width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            ?.toIntOrNull()
        height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            ?.toIntOrNull()
        rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
            ?.toIntOrNull()
    } catch (_: Exception) {
        // A container can still be inspected by MediaExtractor even when the
        // retriever cannot decode a frame (common for unsupported codecs).
    } finally {
        runCatching { retriever.release() }
    }

    val extractor = MediaExtractor()
    try {
        extractor.setDataSource(file.absolutePath)
        for (index in 0 until extractor.trackCount) {
            val format = runCatching { extractor.getTrackFormat(index) }.getOrNull() ?: continue
            val trackMime = format.stringOrNull(MediaFormat.KEY_MIME) ?: continue
            val trackDuration = format.longOrNull(MediaFormat.KEY_DURATION)
            if (durationMs == null && trackDuration != null && trackDuration > 0) {
                durationMs = trackDuration / 1_000L
            }
            if (trackMime.startsWith("video/") && videoCodec == null) {
                videoCodec = friendlyCodec(trackMime)
                width = width ?: format.intOrNull(MediaFormat.KEY_WIDTH)
                height = height ?: format.intOrNull(MediaFormat.KEY_HEIGHT)
                bitrate = bitrate ?: format.intOrNull(MediaFormat.KEY_BIT_RATE)
                frameRate = format.floatOrNull(MediaFormat.KEY_FRAME_RATE)
            } else if (trackMime.startsWith("audio/") && audioCodec == null) {
                audioCodec = friendlyCodec(trackMime)
                audioChannels = format.intOrNull(MediaFormat.KEY_CHANNEL_COUNT)
                sampleRate = format.intOrNull(MediaFormat.KEY_SAMPLE_RATE)
                bitrate = bitrate ?: format.intOrNull(MediaFormat.KEY_BIT_RATE)
            }
        }
    } catch (_: Exception) {
        // Details are best effort: a malformed or partially downloaded file
        // still gets its size, type, path and timestamp.
    } finally {
        runCatching { extractor.release() }
    }

    if (rotation == 90 || rotation == 270) {
        val oldWidth = width
        width = height
        height = oldWidth
    }

    return MediaDetails(
        durationMs = durationMs,
        width = width,
        height = height,
        videoCodec = videoCodec,
        audioCodec = audioCodec,
        bitrate = bitrate,
        audioChannels = audioChannels,
        sampleRate = sampleRate,
        frameRate = frameRate,
    )
}

private fun MediaFormat.stringOrNull(key: String): String? =
    if (containsKey(key)) runCatching { getString(key) }.getOrNull() else null

private fun MediaFormat.intOrNull(key: String): Int? =
    if (containsKey(key)) runCatching { getInteger(key) }.getOrNull() else null

private fun MediaFormat.longOrNull(key: String): Long? =
    if (containsKey(key)) runCatching { getLong(key) }.getOrNull() else null

private fun MediaFormat.floatOrNull(key: String): Float? =
    if (containsKey(key)) runCatching { getFloat(key) }.getOrNull() else null

private fun friendlyCodec(mime: String): String = when (mime.lowercase(Locale.US)) {
    "video/avc" -> "H.264 (AVC)"
    "video/hevc" -> "H.265 (HEVC)"
    "video/x-vnd.on2.vp8" -> "VP8"
    "video/x-vnd.on2.vp9" -> "VP9"
    "video/av01" -> "AV1"
    "video/mp4v-es" -> "MPEG-4"
    "video/3gpp" -> "H.263"
    "audio/mp4a-latm" -> "AAC"
    "audio/mpeg" -> "MP3"
    "audio/flac" -> "FLAC"
    "audio/opus" -> "Opus"
    "audio/vorbis" -> "Vorbis"
    "audio/ac3" -> "Dolby AC-3"
    "audio/eac3" -> "Dolby E-AC-3"
    "audio/x-ms-wma" -> "WMA"
    else -> mime.substringAfter('/').uppercase(Locale.US)
}

private fun formatDuration(ms: Long): String {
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

private fun formatBitrate(bitsPerSecond: Int): String = when {
    bitsPerSecond >= 1_000_000 -> String.format(
        Locale.getDefault(),
        "%.1f Mbps",
        bitsPerSecond / 1_000_000f,
    )
    bitsPerSecond >= 1_000 -> String.format(
        Locale.getDefault(),
        "%.0f kbps",
        bitsPerSecond / 1_000f,
    )
    else -> "$bitsPerSecond bps"
}

private val ImageExtensions = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif")
private val VideoExtensions =
    setOf("mp4", "mkv", "webm", "avi", "mov", "m4v", "3gp", "ts", "mpeg", "mpg")
private val AudioExtensions = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "mid", "midi")
