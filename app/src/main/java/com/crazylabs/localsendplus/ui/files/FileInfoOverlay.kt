@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.files

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.components.ModalOverlayDialog
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun FileInfoOverlay(file: File, onDismiss: () -> Unit) {
    val colors = AppTheme.colors
    val closeFocus = remember { FocusRequester() }
    val details by produceState<FileDetails?>(initialValue = null, file) {
        value = withContext(Dispatchers.IO) { readFileDetails(file) }
    }

    ModalOverlayDialog(onDismiss = onDismiss, initialFocus = closeFocus) { closeThen ->
        Surface(
            modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth(0.94f),
            shape = RoundedCornerShape(18.dp),
            colors = SurfaceDefaults.colors(containerColor = colors.card),
        ) {
            Column(modifier = Modifier.heightIn(max = 640.dp).padding(28.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(text = stringResource(R.string.file_info_title), color = colors.textMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(text = file.name, color = colors.textPrimary, fontSize = 23.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp))
                    }
                    TvButton(label = stringResource(R.string.close), compact = true, primary = true, modifier = Modifier.focusRequester(closeFocus), onClick = { closeThen(onDismiss) })
                }

                Spacer(Modifier.height(18.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(colors.textMuted.copy(alpha = 0.18f)))
                Spacer(Modifier.height(12.dp))

                val info = details
                if (info == null) {
                    Text(text = stringResource(R.string.file_info_reading), color = colors.textSecondary, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp))
                } else {
                    val pathLabel = stringResource(R.string.file_info_path)
                    listOf(
                        stringResource(R.string.file_info_size) to formatBytes(info.size),
                        stringResource(R.string.file_info_type) to info.typeLabel,
                        stringResource(R.string.file_info_modified) to info.modifiedLabel,
                        pathLabel to info.path,
                    ).forEach { (label, value) -> FileInfoRow(label = label, value = value, isPath = label == pathLabel) }

                    info.media?.let { media ->
                        Spacer(Modifier.height(8.dp))
                        Text(text = stringResource(R.string.file_info_media), color = colors.textMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(2.dp))
                        media.durationMs?.takeIf { it > 0 }?.let { FileInfoRow(stringResource(R.string.file_info_duration), formatPlaybackTime(it)) }
                        if ((media.width ?: 0) > 0 && (media.height ?: 0) > 0) {
                            val fps = media.frameRate?.takeIf { it > 0f }?.let { String.format(Locale.getDefault(), " · %.2f fps", it) }.orEmpty()
                            FileInfoRow(stringResource(R.string.file_info_resolution), "${media.width} × ${media.height}$fps")
                        }
                        media.videoCodec?.takeIf { it.isNotBlank() }?.let { FileInfoRow(stringResource(R.string.file_info_video_codec), it) }
                        media.audioCodec?.takeIf { it.isNotBlank() }?.let { FileInfoRow(stringResource(R.string.file_info_audio_codec), it) }
                        media.bitrate?.takeIf { it > 0 }?.let { FileInfoRow(stringResource(R.string.file_info_bitrate), formatBitrate(it)) }
                        media.audioChannels?.takeIf { it > 0 }?.let { FileInfoRow(stringResource(R.string.file_info_channels), it.toString()) }
                        media.sampleRate?.takeIf { it > 0 }?.let { FileInfoRow(stringResource(R.string.file_info_sample_rate), String.format(Locale.getDefault(), "%.1f kHz", it / 1000f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun FileInfoRow(label: String, value: String, isPath: Boolean = false) {
    val colors = AppTheme.colors
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(text = label, color = colors.textMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(142.dp))
        Text(text = value, color = colors.textPrimary, fontSize = if (isPath) 12.sp else 14.sp, lineHeight = if (isPath) 17.sp else 19.sp, modifier = Modifier.weight(1f))
    }
}
