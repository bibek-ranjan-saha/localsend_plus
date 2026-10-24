package com.crazylabs.localsendplus.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.TransferDirection
import com.crazylabs.localsendplus.data.model.TransferSession
import com.crazylabs.localsendplus.data.model.TransferStatus
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.components.AppIcon
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.ScanningVisual
import com.crazylabs.localsendplus.ui.components.TvCard
import com.crazylabs.localsendplus.ui.components.TvProgressBar
import com.crazylabs.localsendplus.ui.theme.AppTheme

/** One live transfer: direction, peer, progress, bytes — a rail card. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun TransferCard(session: TransferSession) {
    val colors = AppTheme.colors
    val receiving = session.direction == TransferDirection.RECEIVING
    Surface(
        modifier = Modifier.width(330.dp),
        shape = RoundedCornerShape(14.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.card),
        border = Border(BorderStroke(1.dp, colors.cardBorder)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppIcon(
                    kind = if (receiving) AppIconKind.RECEIVE else AppIconKind.SEND,
                    tint = colors.accent,
                    size = 26.dp,
                )
                Text(
                    text = if (receiving) {
                        stringResource(R.string.monitor_receiving_from, session.peerAlias)
                    } else {
                        stringResource(R.string.monitor_sending_to, session.peerAlias)
                    },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(10.dp))
            val currentFile = session.files.values.firstOrNull { it.status == TransferStatus.IN_PROGRESS }
                ?: session.files.values.firstOrNull()
            Text(
                text = pluralStringResource(R.plurals.file_count_plural, session.fileCount, session.fileCount) +
                    (currentFile?.let { " · ${it.fileName}" } ?: ""),
                fontSize = 12.sp,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            TvProgressBar(progress = session.progressPercent / 100f)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(
                        R.string.progress_label,
                        formatBytes(session.transferredBytes),
                        formatBytes(session.totalBytes),
                    ),
                    modifier = Modifier.weight(1f),
                    fontSize = 13.sp,
                    color = colors.textMuted,
                )
                Text("${session.progressPercent}%", fontSize = 14.sp,
                    fontWeight = FontWeight.Bold, color = colors.accent)
            }
        }
    }
}

/** Live discovery indicator shown while the device rail is still empty. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun SearchingRow() {
    val colors = AppTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.card),
        border = Border(BorderStroke(1.dp, colors.cardBorder)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            ScanningVisual(size = 104.dp)
            Column {
                Text(
                    text = stringResource(R.string.monitor_searching),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.monitor_searching_desc),
                    fontSize = 13.sp,
                    color = colors.textMuted,
                )
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun OfflineDevicesHint(title: String, description: String) {
    val colors = AppTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.card),
        border = Border(BorderStroke(1.dp, colors.cardBorder)),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = description,
                fontSize = 13.sp,
                color = colors.textMuted,
            )
        }
    }
}

/** A big browse tile: icon, title, and room to grow (counts, previews). */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun RowScope.BrowseTile(
    icon: AppIconKind,
    title: String,
    onClick: () -> Unit,
) {
    val colors = AppTheme.colors
    TvCard(onClick = onClick, modifier = Modifier.weight(1f)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AppIcon(kind = icon, tint = colors.accent, size = 28.dp)
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
