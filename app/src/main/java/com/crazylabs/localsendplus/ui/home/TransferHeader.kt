@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.FileTransferState
import com.crazylabs.localsendplus.data.model.TransferDirection
import com.crazylabs.localsendplus.data.model.TransferSession
import com.crazylabs.localsendplus.data.model.TransferStage
import com.crazylabs.localsendplus.data.model.TransferStatus
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.components.AppIcon
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.AppSpinner
import com.crazylabs.localsendplus.ui.components.friendlyDurationText
import com.crazylabs.localsendplus.ui.components.progressLabel
import com.crazylabs.localsendplus.ui.components.transferBarProgress
import com.crazylabs.localsendplus.ui.files.FileThumbnail
import com.crazylabs.localsendplus.ui.files.fileFallbackIcon
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File
import kotlin.math.roundToInt

@Composable
internal fun TransferHeader(
    session: TransferSession,
    compact: Boolean,
    pending: Boolean,
    extraCount: Int = 0,
    actions: @Composable () -> Unit,
) {
    val colors = AppTheme.colors
    val receiving = session.direction == TransferDirection.RECEIVING
    val files = session.files.values
    val file = files.firstOrNull { it.status == TransferStatus.IN_PROGRESS } ?: files.firstOrNull()
    val shownFiles = if (file == null) emptyList() else {
        listOf(file) + files.asSequence().filter { it.fileId != file.fileId }.take(2).toList()
    }
    val speed = if (!pending && session.stage == TransferStage.TRANSFERRING && session.speedBytesPerSecond > 0) {
        stringResource(R.string.transfer_speed_eta, formatBytes(session.speedBytesPerSecond),
            friendlyDurationText(session.estimatedSecondsRemaining))
    } else null
    val source = when {
        pending -> R.string.monitor_incoming_title
        receiving -> R.string.monitor_receiving_from
        else -> R.string.monitor_sending_to
    }
    val icon = when {
        session.stage == TransferStage.VERIFYING -> AppIconKind.VERIFY
        receiving -> AppIconKind.RECEIVE
        else -> AppIconKind.SEND
    }
    Column(
        Modifier.fillMaxWidth().padding(vertical = if (compact) 14.dp else 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppIcon(icon, colors.accent, size = 19.dp)
                    Text(stringResource(source, session.peerAlias), color = colors.accent,
                        fontSize = if (compact) 14.sp else 17.sp, fontWeight = FontWeight.Medium,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                val headingSize = if (compact) 25.sp else 38.sp
                if (files.size == 1 && file != null) {
                    HomeFileName(
                        name = file.fileName,
                        fontSize = headingSize,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        letterSpacing = (-0.7).sp,
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (shownFiles.isNotEmpty()) TransferFileStack(shownFiles)
                        Text(
                            text = pluralStringResource(R.plurals.file_count_plural, files.size, files.size),
                            color = colors.textPrimary, fontWeight = FontWeight.SemiBold,
                            fontSize = if (compact) 22.sp else 29.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    shownFiles.forEach { item ->
                        key(item.fileId) {
                            HomeFileName(
                                name = item.fileName,
                                color = colors.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
                val details = when {
                    pending -> stringResource(R.string.total_size, formatBytes(session.totalBytes))
                    !compact && speed != null -> session.progressLabel() + "  ·  " + speed
                    else -> session.progressLabel()
                }
                Text(details, color = colors.textSecondary, fontSize = if (compact) 15.sp else 17.sp)
            }
            if (!pending) {
                key(session.sessionId, session.stage) { TransferGauge(session.transferBarProgress(), compact) }
            }
        }
        if (pending && session.insufficientStorage) {
            Text(stringResource(R.string.incoming_insufficient_storage, formatBytes(session.totalBytes),
                formatBytes(session.availableStorageBytes ?: 0L)), color = colors.warning, fontSize = 16.sp)
        }
        if (compact && speed != null) Text(speed, color = colors.textSecondary, fontSize = 15.sp)
        if (!pending && receiving && session.stage == TransferStage.TRANSFERRING &&
            (session.hasPendingChecksum || session.checksumSkipped)
        ) {
            Text(stringResource(if (session.checksumSkipped) R.string.transfer_checksum_skipped else R.string.transfer_checksum_checking),
                fontSize = 14.sp, color = colors.textSecondary)
        }
        if (extraCount > 0) Text(stringResource(R.string.transfers_running, extraCount + 1), color = colors.textSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
    }
}

@Composable
private fun TransferFileStack(files: List<FileTransferState>) {
    val colors = AppTheme.colors
    val shape = RoundedCornerShape(10.dp)
    Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
        files.forEachIndexed { index, file ->
            key(file.fileId) {
                val tile = Modifier
                    .size(36.dp)
                    .zIndex((files.lastIndex - index).toFloat())
                    .border(2.dp, colors.background, shape)
                    .padding(2.dp)
                val path = file.localPath
                if (path != null) {
                    FileThumbnail(File(path), modifier = tile, cornerRadius = 8.dp, knownSize = file.totalBytes)
                } else {
                    Box(
                        modifier = tile.background(colors.card, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppIcon(fileFallbackIcon(file.fileName, file.fileType), colors.accent, size = 17.dp)
                    }
                }
            }
        }
    }
}

/** Reserve the end of the line for the extension while the basename ellipsizes. */
@Composable
internal fun HomeFileName(
    name: String,
    fontSize: TextUnit,
    fontWeight: FontWeight,
    color: Color,
    letterSpacing: TextUnit = TextUnit.Unspecified,
) {
    val filename = name.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ')
    val dot = filename.lastIndexOf('.')
    val extension = if (dot in 1 until filename.lastIndex) filename.substring(dot) else ""
    val base = filename.removeSuffix(extension)
    val style = TextStyle(fontSize = fontSize, fontWeight = fontWeight, letterSpacing = letterSpacing)
    if (extension.isEmpty()) {
        Text(filename, color = color, style = style, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val maxExtensionWidth = maxWidth * 0.45f
        Row(Modifier.clearAndSetSemantics { text = AnnotatedString(filename) }) {
            Text(
                text = base, modifier = Modifier.weight(1f, fill = false), color = color, style = style,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = extension, modifier = Modifier.widthIn(max = maxExtensionWidth), color = color, style = style,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TransferGauge(progress: Float?, compact: Boolean) {
    val diameter = if (compact) 94.dp else 144.dp
    val stroke = if (compact) 7.dp else 10.dp
    if (progress == null) {
        AppSpinner(modifier = Modifier.padding(stroke / 2), size = diameter - stroke, strokeWidth = stroke)
        return
    }
    val colors = AppTheme.colors
    val displayed by animateFloatAsState(
        targetValue = progress,
        animationSpec = if (AppTheme.simpleUi) snap() else spring(dampingRatio = 1f, stiffness = 160f, visibilityThreshold = 0.0005f),
        label = "transferProgress",
    )
    val arc = Brush.verticalGradient(listOf(colors.accent, colors.accentSecondary))
    Box(
        Modifier.size(diameter).semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f) },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.matchParentSize()) {
            val width = stroke.toPx()
            val side = size.minDimension - width
            drawCircle(colors.track, side / 2, style = Stroke(width))
            if (displayed > 0f) {
                drawArc(arc, -90f, displayed * 360f, false, Offset(width / 2, width / 2),
                    Size(side, side), style = Stroke(width, cap = StrokeCap.Round))
            }
        }
        Text(
            text = "${(progress * 100).roundToInt()}%", color = colors.textPrimary,
            fontSize = with(LocalDensity.current) { (diameter * 0.24f).toSp() },
            fontWeight = FontWeight.SemiBold, style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}
