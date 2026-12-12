package com.crazylabs.localsendplus.ui.files

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.components.AppIcon
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.TvCard
import com.crazylabs.localsendplus.ui.theme.AppTheme

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun ReceivedHeroCard(
    summary: ReceivedSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val subtitle = when {
        summary.latestFileName != null -> stringResource(R.string.file_manager_received_latest, summary.itemCount, summary.latestFileName)
        summary.itemCount > 0 -> stringResource(R.string.file_manager_received_count, summary.itemCount)
        else -> stringResource(R.string.file_manager_received_subtitle_empty)
    }

    TvCard(onClick = onClick, modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(100.dp)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            AppIcon(kind = AppIconKind.RECEIVE, tint = colors.accent, size = 30.dp)

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.file_manager_received),
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box(
                modifier = Modifier
                    .background(colors.accent.copy(alpha = 0.18f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) {
                Text(
                    text = stringResource(R.string.file_manager_open_action) + " \u203a",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accentSecondary,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun StorageGaugeCard(
    stats: StorageStats?,
    usbCount: Int,
    trashBytes: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val gaugeTint = when {
        stats == null -> colors.accent
        stats.isCritical -> colors.error
        stats.isWarning -> colors.warning
        else -> colors.accent
    }

    TvCard(onClick = onClick, modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(100.dp)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            StorageGaugeMeter(
                usedFraction = stats?.usedFraction ?: 0f,
                usedPercent = stats?.usedPercent ?: 0,
                activeColor = gaugeTint,
                size = 68.dp,
            )

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.file_manager_storage_title),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textSecondary,
                        maxLines = 1,
                    )
                    if (stats?.isWarning == true) {
                        StatusBadge(
                            text = stringResource(R.string.file_manager_storage_low),
                            tint = if (stats.isCritical) colors.error else colors.warning,
                        )
                    } else if (usbCount > 0) {
                        StatusBadge(
                            text = stringResource(R.string.file_manager_usb_badge, usbCount),
                            tint = colors.accentSecondary,
                        )
                    }
                }
                Text(
                    text = if (stats != null) stringResource(R.string.file_manager_storage_free, formatBytes(stats.availableBytes))
                    else stringResource(R.string.loading),
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val detailLine = when {
                    stats == null -> stringResource(R.string.file_manager_browse_folders)
                    trashBytes > 0L -> stringResource(R.string.file_manager_storage_used_of, formatBytes(stats.usedBytes), formatBytes(stats.totalBytes)) + " · " + stringResource(R.string.storage_includes_trash, formatBytes(trashBytes))
                    else -> stringResource(R.string.file_manager_storage_used_of, formatBytes(stats.usedBytes), formatBytes(stats.totalBytes))
                }
                Text(
                    text = detailLine,
                    fontSize = 12.sp,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun StorageGaugeMeter(
    usedFraction: Float,
    usedPercent: Int,
    activeColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 68.dp,
) {
    val colors = AppTheme.colors
    val target = usedFraction.coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = target,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(700, easing = FastOutSlowInEasing),
        label = "storageGaugeSweep",
    )
    val desc = stringResource(R.string.file_manager_storage_percent, usedPercent)

    Box(
        modifier = modifier
            .size(size)
            .semantics {
                contentDescription = desc
                progressBarRangeInfo = ProgressBarRangeInfo(target, 0f..1f)
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val strokePx = 6.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = colors.track,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            val sweep = 270f * animatedFraction
            if (sweep > 0.5f) {
                drawArc(
                    color = activeColor,
                    startAngle = 135f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }
        Text(text = desc, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary, maxLines = 1)
    }
}
