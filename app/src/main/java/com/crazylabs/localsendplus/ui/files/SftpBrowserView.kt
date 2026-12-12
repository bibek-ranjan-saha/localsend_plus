@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.files

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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
import com.crazylabs.localsendplus.data.sftp.RemoteEntry
import com.crazylabs.localsendplus.data.sftp.parentRemote
import com.crazylabs.localsendplus.ui.components.AppIcon
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvCard
import com.crazylabs.localsendplus.ui.components.TvProgressBar
import com.crazylabs.localsendplus.ui.theme.AppTheme

@Composable
internal fun SftpBrowserView(
    uploadMode: Boolean,
    uploadCount: Int,
    busy: Boolean,
    sessionRoot: String,
    currentPath: String,
    entries: List<RemoteEntry>,
    notice: String?,
    error: String?,
    progress: SftpProgress?,
    lastOpened: String?,
    returnFocus: FocusRequester,
    uploadFocus: FocusRequester,
    onUploadHere: () -> Unit,
    onLoadPath: (String) -> Unit,
    onOpenViewer: (RemoteEntry) -> Unit,
    onDownload: (RemoteEntry) -> Unit,
    onUploadHint: () -> Unit,
) {
    val colors = AppTheme.colors
    Column(Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(if (uploadMode) R.string.sftp_choose_folder else R.string.sftp_browse_title),
                modifier = Modifier.weight(1f),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (uploadMode) {
                TvButton(
                    label = stringResource(R.string.sftp_upload_count, uploadCount),
                    modifier = Modifier.focusRequester(uploadFocus),
                    primary = true,
                    focusable = !busy,
                    onClick = onUploadHere,
                )
            }
        }

        notice?.let { Text(text = it, color = colors.success, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp)) }
        error?.let { Text(text = it, color = colors.error, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp)) }

        Surface(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = SurfaceDefaults.colors(containerColor = colors.surface.copy(alpha = 0.55f)),
        ) {
            Box(Modifier.fillMaxSize()) {
                if (entries.isEmpty() && currentPath == sessionRoot && !busy) {
                    Text(text = stringResource(R.string.sftp_empty), color = colors.textSecondary, fontSize = 14.sp, modifier = Modifier.align(Alignment.Center))
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (currentPath != sessionRoot) {
                            item(key = "..") {
                                RemoteRow(title = stringResource(R.string.sftp_parent_folder), subtitle = "", directory = true, onClick = { parentRemote(currentPath)?.let(onLoadPath) })
                            }
                        }
                        items(entries, key = { it.path }) { entry ->
                            val playable = !entry.isDirectory && !uploadMode && mediaKindOrNull(entry.name) != null
                            RemoteRow(
                                modifier = if (entry.path == lastOpened) Modifier.focusRequester(returnFocus) else Modifier,
                                actionLabel = if (playable) stringResource(R.string.sftp_download) else null,
                                onAction = { onDownload(entry) },
                                badge = if (entry.isDirectory) null else entry.name.substringAfterLast('.', "").uppercase().take(4).ifBlank { "FILE" },
                                title = entry.name,
                                subtitle = buildString {
                                    if (!entry.isDirectory) append(formatBytes(entry.size))
                                    val date = formatRemoteDate(entry.modifiedSeconds)
                                    if (date.isNotBlank()) { if (isNotEmpty()) append("  ·  "); append(date) }
                                },
                                directory = entry.isDirectory,
                                onClick = {
                                    when {
                                        entry.isDirectory -> onLoadPath(entry.path)
                                        uploadMode -> onUploadHint()
                                        playable -> onOpenViewer(entry)
                                        else -> onDownload(entry)
                                    }
                                },
                            )
                        }
                    }
                }
                if (busy && progress == null) {
                    Text(
                        text = stringResource(R.string.sftp_loading),
                        color = colors.textMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.align(Alignment.Center).background(colors.card.copy(alpha = 0.9f), RoundedCornerShape(8.dp)).padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                }
            }
        }

        progress?.let { active ->
            Spacer(Modifier.height(10.dp))
            Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), colors = SurfaceDefaults.colors(containerColor = colors.card)) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = active.label, modifier = Modifier.weight(1f), color = colors.textPrimary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = if (active.total > 0) "${formatBytes(active.transferred)} / ${formatBytes(active.total)}" else formatBytes(active.transferred),
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    TvProgressBar(progress = if (active.total > 0) (active.transferred.toFloat() / active.total).coerceIn(0f, 1f) else 0f)
                }
            }
        }
    }
}

@Composable
private fun RemoteRow(
    title: String,
    subtitle: String,
    directory: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    val colors = AppTheme.colors
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TvCard(onClick = onClick, modifier = modifier.weight(1f)) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (directory) {
                    AppIcon(kind = AppIconKind.FOLDER, tint = colors.textSecondary, size = 24.dp)
                } else {
                    Text(text = badge ?: "FILE", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textSecondary, modifier = Modifier.width(42.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(text = title, color = colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (subtitle.isNotBlank()) Text(text = subtitle, color = colors.textSecondary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (directory) Text(text = "\u203a", color = colors.textMuted, fontSize = 18.sp)
            }
        }
        if (actionLabel != null) TvButton(label = actionLabel, compact = true, onClick = onAction)
    }
}
