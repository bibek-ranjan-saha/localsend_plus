package com.crazylabs.localsendplus.ui.files

import android.text.format.DateUtils
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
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
import com.crazylabs.localsendplus.ui.components.FavoriteStar
import com.crazylabs.localsendplus.ui.components.TvCard
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.util.Locale

/**
 * Top-priority card for the Received folder so shared files are always one click
 * away at the top of the File Manager.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun ReceivedHeroCard(
    summary: ReceivedSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val subtitle = when {
        summary.latestFileName != null -> stringResource(
            R.string.file_manager_received_latest,
            summary.itemCount,
            summary.latestFileName,
        )
        summary.itemCount > 0 -> stringResource(R.string.file_manager_received_count, summary.itemCount)
        else -> stringResource(R.string.file_manager_received_subtitle_empty)
    }

    TvCard(
        onClick = onClick,
        modifier = modifier,
        selected = true,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(106.dp)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .background(colors.accent.copy(alpha = 0.18f), RoundedCornerShape(14.dp))
                    .border(1.dp, colors.accent.copy(alpha = 0.38f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(kind = AppIconKind.RECEIVE, tint = colors.accentSecondary, size = 28.dp)
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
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
                )
            }
        }
    }
}

/**
 * Storage capacity card featuring a 270-degree speedometer gauge/meter so TV
 * users can tell how much free space remains from across the room.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun StorageGaugeCard(
    stats: StorageStats?,
    usbCount: Int,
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

    TvCard(
        onClick = onClick,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(106.dp)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            StorageGaugeMeter(
                usedFraction = stats?.usedFraction ?: 0f,
                usedPercent = stats?.usedPercent ?: 0,
                activeColor = gaugeTint,
                size = 72.dp,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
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
                    text = if (stats != null) {
                        stringResource(R.string.file_manager_storage_free, formatBytes(stats.availableBytes))
                    } else {
                        stringResource(R.string.loading)
                    },
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (stats != null) {
                        stringResource(
                            R.string.file_manager_storage_used_of,
                            formatBytes(stats.usedBytes),
                            formatBytes(stats.totalBytes),
                        )
                    } else {
                        stringResource(R.string.file_manager_browse_folders)
                    },
                    fontSize = 12.sp,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Animated 270-degree arc meter showing percentage of storage used.
 */
@Composable
fun StorageGaugeMeter(
    usedFraction: Float,
    usedPercent: Int,
    activeColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 72.dp,
) {
    val colors = AppTheme.colors
    val animatedFraction by animateFloatAsState(
        targetValue = usedFraction.coerceIn(0f, 1f),
        animationSpec = if (AppTheme.simpleUi) snap() else tween(700, easing = FastOutSlowInEasing),
        label = "storageGaugeSweep",
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val strokePx = 7.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(inset, inset)
            val startAngle = 135f
            val totalSweep = 270f

            drawArc(
                color = colors.track,
                startAngle = startAngle,
                sweepAngle = totalSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )

            val sweep = totalSweep * animatedFraction
            if (sweep > 0.5f) {
                val endColor = if (activeColor == colors.accent) {
                    colors.accentSecondary
                } else {
                    lerp(activeColor, Color.White, 0.22f)
                }
                drawArc(
                    brush = Brush.linearGradient(
                        colors = listOf(activeColor, endColor),
                        start = Offset(0f, this.size.height),
                        end = Offset(this.size.width, 0f),
                    ),
                    startAngle = startAngle,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }
        Text(
            text = stringResource(R.string.file_manager_storage_percent, usedPercent),
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary,
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun StatusBadge(text: String, tint: Color) {
    Box(
        modifier = Modifier
            .background(tint.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            maxLines = 1,
        )
    }
}

/**
 * One-click media category card (Video, Audio, Images, Documents, Favorites).
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun MediaCategoryTile(
    label: String,
    count: Int,
    scanning: Boolean,
    tint: Color,
    iconKind: AppIconKind?,
    isFavoriteStar: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    TvCard(onClick = onClick, modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(tint.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                    .border(1.dp, tint.copy(alpha = 0.30f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (isFavoriteStar) {
                    FavoriteStar(filled = true, tint = tint, size = 21.dp)
                } else if (iconKind != null) {
                    AppIcon(kind = iconKind, tint = tint, size = 21.dp)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = label,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (scanning && count == 0) {
                        stringResource(R.string.file_manager_scanning)
                    } else {
                        stringResource(R.string.file_manager_category_count, count)
                    },
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Rich horizontal card for the "Recently used" shelf on TV and compact list rows on phones.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun RecentFileCard(
    item: RecentMediaItem,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val file = item.file
    val ext = file.extension.uppercase(Locale.US).ifBlank { "FILE" }.take(4)
    val timestamp = item.openedAt ?: item.lastModified
    val dateLabel = if (timestamp > 0L) {
        DateUtils.getRelativeTimeSpanString(
            timestamp,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS,
            DateUtils.FORMAT_ABBREV_RELATIVE,
        ).toString()
    } else {
        null
    }
    val metaLine = listOfNotNull(formatBytes(item.size), dateLabel).joinToString(" · ")
    val tagLabel = when {
        item.openedAt != null -> stringResource(R.string.file_manager_recent_opened)
        item.isFromReceived -> stringResource(R.string.file_manager_recent_received)
        else -> null
    }
    val tagColor = if (item.openedAt != null) colors.accentSecondary else colors.success

    TvCard(onClick = onClick, modifier = modifier) {
        if (compact) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FileThumbnail(
                    file = file,
                    modifier = Modifier.size(width = 56.dp, height = 42.dp),
                    cornerRadius = 8.dp,
                    knownSize = item.size,
                    knownLastModified = item.lastModified,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = file.name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = metaLine,
                        fontSize = 12.sp,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                StatusBadge(text = ext, tint = colors.textSecondary)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    FileThumbnail(
                        file = file,
                        modifier = Modifier
                            .size(width = 68.dp, height = 46.dp)
                            .border(1.dp, colors.cardBorder.copy(alpha = 0.45f), RoundedCornerShape(8.dp)),
                        cornerRadius = 8.dp,
                        knownSize = item.size,
                        knownLastModified = item.lastModified,
                    )
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .background(colors.surface, RoundedCornerShape(6.dp))
                                .border(1.dp, colors.cardBorder.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = ext,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textSecondary,
                            )
                        }
                        if (tagLabel != null) {
                            StatusBadge(text = tagLabel, tint = tagColor)
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = file.name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = metaLine,
                        fontSize = 12.sp,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Compact location or maintenance tile for Internal Storage, USB drives, SFTP, Recycle bin, Clean.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun LocationToolTile(
    title: String,
    subtitle: String,
    iconKind: AppIconKind,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    TvCard(onClick = onClick, modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(tint.copy(alpha = 0.14f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(kind = iconKind, tint = tint, size = 20.dp)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
