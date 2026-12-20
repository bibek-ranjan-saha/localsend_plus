@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.Peer
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.AppSpinner
import com.crazylabs.localsendplus.ui.components.IconTile
import com.crazylabs.localsendplus.ui.components.LiveDot
import com.crazylabs.localsendplus.ui.components.SectionHeader
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvCard
import com.crazylabs.localsendplus.ui.components.iconForDeviceType
import com.crazylabs.localsendplus.ui.files.PartialTransferExtensions
import com.crazylabs.localsendplus.ui.files.fileFallbackIcon
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File

@Composable
internal fun NearbyDevices(
    peers: List<Peer>,
    scanning: Boolean,
    split: Boolean,
    onScan: () -> Unit,
    onPick: (Peer) -> Unit,
) {
    val colors = AppTheme.colors
    HomeSection(
        stringResource(R.string.section_nearby),
        stringResource(if (scanning) R.string.scanning else R.string.send_scan),
        AppIconKind.SCAN, onScan,
    ) {
        if (peers.isEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .heightIn(min = if (split) 156.dp else 88.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (scanning) AppSpinner(size = 32.dp) else IconTile(AppIconKind.WIFI)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(if (scanning) R.string.scanning else R.string.monitor_no_devices),
                        fontSize = 17.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                    Text(stringResource(R.string.monitor_searching_desc), fontSize = 15.sp,
                        lineHeight = 21.sp, color = colors.textSecondary)
                }
            }
        } else if (split) {
            // Keep the whole TV dashboard visible. More devices scroll inside this column.
            LazyColumn(
                modifier = Modifier.heightIn(max = 176.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(peers, key = { _, peer -> peer.id }) { _, peer ->
                    DeviceTile(peer, onClick = { onPick(peer) })
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                peers.forEach { peer -> DeviceTile(peer, onClick = { onPick(peer) }) }
            }
        }
    }
}

@Composable
private fun HomeSection(
    title: String,
    action: String,
    icon: AppIconKind,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SectionHeader(title, Modifier.weight(1f))
            TvButton(action, icon = icon, compact = true, containerColor = Color.Transparent,
                contentColor = AppTheme.colors.accentSecondary, onClick = onClick)
        }
        content()
    }
}

@Composable
internal fun DeviceTile(peer: Peer, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    TvCard(onClick = onClick, modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            IconTile(iconForDeviceType(peer.info.deviceType))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = peer.info.alias, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(text = deviceTypeLabel(peer), fontSize = 14.sp, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            LiveDot(active = true, color = colors.success, size = 7.dp)
        }
    }
}

@Composable
private fun deviceTypeLabel(peer: Peer): String {
    val type = when (peer.info.deviceType.lowercase()) {
        "mobile" -> stringResource(R.string.device_type_mobile)
        "desktop" -> stringResource(R.string.device_type_desktop)
        "tv" -> stringResource(R.string.device_type_tv)
        "web" -> stringResource(R.string.device_type_web)
        "server" -> stringResource(R.string.device_type_server)
        else -> null
    }
    val model = peer.info.deviceModel?.takeIf { it.isNotBlank() && !it.equals(peer.info.alias, ignoreCase = true) }
    return listOfNotNull(type, model).joinToString(" · ").ifEmpty { peer.info.deviceType }
}

internal data class RecentFile(val file: File, val sizeBytes: Long, val kind: AppIconKind)

internal fun loadRecentFiles(directories: List<File>, limit: Int): List<RecentFile> = runCatching {
    directories.asSequence().flatMap { it.listFiles().orEmpty().asSequence() }
        .filter { it.isFile && !it.name.startsWith(".") && it.extension.lowercase() !in PartialTransferExtensions }
        .sortedByDescending { it.lastModified() }
        .take(limit)
        .map { file -> RecentFile(file, file.length(), fileFallbackIcon(file)) }
        .toList()
}.getOrDefault(emptyList())

@Composable
internal fun RecentlyReceived(files: List<RecentFile>, compact: Boolean, onOpenReceived: (File?) -> Unit) {
    HomeSection(
        stringResource(R.string.file_manager_received),
        stringResource(R.string.section_browse),
        AppIconKind.FOLDER, { onOpenReceived(null) },
    ) {
        if (compact) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                files.take(3).forEach { recent ->
                    RecentFileTile(recent, onClick = { onOpenReceived(recent.file) })
                }
            }
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val gap = 16.dp
                val columns = if (maxWidth >= 760.dp) 3 else 2
                val width = (maxWidth - gap * (columns - 1)) / columns
                LazyRow(horizontalArrangement = Arrangement.spacedBy(gap), contentPadding = PaddingValues(vertical = 4.dp)) {
                    itemsIndexed(files, key = { _, recent -> recent.file.absolutePath }) { _, recent ->
                        RecentFileTile(recent, onClick = { onOpenReceived(recent.file) }, modifier = Modifier.width(width))
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentFileTile(recent: RecentFile, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    TvCard(onClick = onClick, modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(recent.kind)
            Column(modifier = Modifier.weight(1f)) {
                Text(text = recent.file.name, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(text = formatBytes(recent.sizeBytes), fontSize = 14.sp, color = colors.textSecondary, maxLines = 1)
            }
        }
    }
}
