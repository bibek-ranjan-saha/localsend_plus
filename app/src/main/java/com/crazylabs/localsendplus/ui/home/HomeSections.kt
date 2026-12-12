@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.Peer
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.components.AppIcon
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.SectionHeader
import com.crazylabs.localsendplus.ui.components.StaggeredAppear
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvCard
import com.crazylabs.localsendplus.ui.components.iconForDeviceType
import com.crazylabs.localsendplus.ui.files.MediaAudioExtensions
import com.crazylabs.localsendplus.ui.files.MediaImageExtensions
import com.crazylabs.localsendplus.ui.files.MediaVideoExtensions
import com.crazylabs.localsendplus.ui.files.PartialTransferExtensions
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File

@Composable
internal fun NearbyDevices(
    peers: List<Peer>,
    hasNetwork: Boolean,
    scanning: Boolean,
    compact: Boolean,
    onScan: () -> Unit,
    onPick: (Peer) -> Unit,
) {
    Column {
        SectionHeader(stringResource(R.string.section_nearby))
        Spacer(Modifier.height(10.dp))
        when {
            !hasNetwork -> HintCard(compact = compact, title = stringResource(R.string.no_network), body = stringResource(R.string.no_network_hint))
            peers.isEmpty() -> HintCard(
                compact = compact,
                title = if (scanning) stringResource(R.string.scanning) else stringResource(R.string.monitor_no_devices),
                body = stringResource(R.string.no_devices_hint),
                action = { TvButton(label = stringResource(if (scanning) R.string.scanning else R.string.send_scan), primary = !scanning, onClick = onScan) },
            )
            compact -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                peers.forEachIndexed { index, peer ->
                    StaggeredAppear(index = index) { DeviceTile(peer = peer, onClick = { onPick(peer) }, modifier = Modifier.fillMaxWidth()) }
                }
            }
            else -> LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp)) {
                itemsIndexed(peers, key = { _, peer -> peer.id }) { index, peer ->
                    StaggeredAppear(index = index) { DeviceTile(peer = peer, onClick = { onPick(peer) }, modifier = Modifier.width(264.dp)) }
                }
            }
        }
    }
}

@Composable
private fun DeviceTile(peer: Peer, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    TvCard(onClick = onClick, modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AppIcon(kind = iconForDeviceType(peer.info.deviceType), tint = colors.textSecondary, size = 28.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(text = peer.info.alias, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(text = deviceTypeLabel(peer), fontSize = 14.sp, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun deviceTypeLabel(peer: Peer): String {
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

@Composable
private fun HintCard(title: String, body: String, compact: Boolean = false, action: (@Composable () -> Unit)? = null) {
    val colors = AppTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.surface),
        border = Border(BorderStroke(1.dp, colors.cardBorder)),
    ) {
        val text: @Composable () -> Unit = {
            Text(text = title, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            Spacer(Modifier.height(4.dp))
            Text(text = body, fontSize = 15.sp, color = colors.textSecondary)
        }
        if (compact) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp)) {
                text()
                if (action != null) { Spacer(Modifier.height(12.dp)); action() }
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(modifier = Modifier.weight(1f)) { text() }
                action?.invoke()
            }
        }
    }
}

internal data class RecentFile(val file: File, val sizeBytes: Long, val kind: AppIconKind)

internal fun loadRecentFiles(directory: File, limit: Int): List<RecentFile> = runCatching {
    directory.listFiles().orEmpty()
        .asSequence()
        .filter { it.isFile && !it.name.startsWith(".") && it.extension.lowercase() !in PartialTransferExtensions }
        .sortedByDescending { it.lastModified() }
        .take(limit)
        .map { file ->
            val ext = file.extension.lowercase()
            val kind = when (ext) {
                in MediaImageExtensions -> AppIconKind.IMAGE
                in MediaVideoExtensions -> AppIconKind.VIDEO
                in MediaAudioExtensions -> AppIconKind.MUSIC
                else -> AppIconKind.FILE
            }
            RecentFile(file = file, sizeBytes = file.length(), kind = kind)
        }
        .toList()
}.getOrDefault(emptyList())

@Composable
internal fun RecentlyReceived(files: List<RecentFile>, compact: Boolean, onOpenReceived: () -> Unit) {
    Column {
        SectionHeader(stringResource(R.string.file_manager_received))
        Spacer(Modifier.height(10.dp))
        if (compact) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                files.take(3).forEach { recent -> RecentFileTile(recent, onClick = onOpenReceived, modifier = Modifier.fillMaxWidth()) }
                BrowseAllTile(onClick = onOpenReceived, modifier = Modifier.fillMaxWidth())
            }
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(vertical = 4.dp, horizontal = 2.dp)) {
                itemsIndexed(files, key = { _, recent -> recent.file.absolutePath }) { index, recent ->
                    StaggeredAppear(index = index) { RecentFileTile(recent, onClick = onOpenReceived, modifier = Modifier.width(264.dp)) }
                }
                item(key = "browse") { BrowseAllTile(onClick = onOpenReceived, modifier = Modifier.width(200.dp)) }
            }
        }
    }
}

@Composable
private fun RecentFileTile(recent: RecentFile, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    TvCard(onClick = onClick, modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppIcon(kind = recent.kind, tint = colors.textSecondary, size = 26.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(text = recent.file.name, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(text = formatBytes(recent.sizeBytes), fontSize = 14.sp, color = colors.textSecondary, maxLines = 1)
            }
        }
    }
}

@Composable
private fun BrowseAllTile(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    TvCard(onClick = onClick, modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppIcon(kind = AppIconKind.FOLDER, tint = colors.textSecondary, size = 26.dp)
            Text(text = stringResource(R.string.section_browse), modifier = Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
