@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.files

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.SectionHeader
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File

@Composable
internal fun FileManagerDashboard(
    compact: Boolean,
    receivedSummary: ReceivedSummary,
    storageStats: StorageStats?,
    usbLocations: List<StorageLocation>,
    usbStorageStats: Map<String, StorageStats?>,
    categoryCounts: CategoryCounts,
    countsScanning: Boolean,
    recentFiles: List<RecentMediaItem>,
    recycleBinCount: Int,
    recycleBinBytes: Long,
    hasFullAccess: Boolean,
    receivedFocus: FocusRequester,
    onOpenReceived: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenCategory: (FileFilter) -> Unit,
    onOpenRecentFile: (File) -> Unit,
    onOpenUsb: (StorageLocation) -> Unit,
    onOpenSftp: () -> Unit,
    onOpenRecycleBin: () -> Unit,
    onCleanStorage: () -> Unit,
    onRequestFullAccess: () -> Unit,
) {
    val colors = AppTheme.colors
    val internalFree = storageStats?.let { stringResource(R.string.file_manager_storage_free, formatBytes(it.availableBytes)) }
        ?: stringResource(R.string.file_manager_browse_folders)
    val recycleLabel = if (recycleBinCount == 0) stringResource(R.string.file_manager_recycle_empty_short)
    else stringResource(R.string.file_manager_recycle_count, recycleBinCount)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "hero_top") {
            if (compact) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ReceivedHeroCard(receivedSummary, onOpenReceived, Modifier.fillMaxWidth().focusRequester(receivedFocus))
                    StorageGaugeCard(storageStats, usbLocations.size, recycleBinBytes, onOpenStorage, Modifier.fillMaxWidth())
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    ReceivedHeroCard(receivedSummary, onOpenReceived, Modifier.weight(1.15f).focusRequester(receivedFocus))
                    StorageGaugeCard(storageStats, usbLocations.size, recycleBinBytes, onOpenStorage, Modifier.weight(1f))
                }
            }
        }

        item(key = "categories") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(stringResource(R.string.file_manager_media_heading))
                val tiles = listOf(
                    Triple(stringResource(R.string.category_video), categoryCounts.videos, FileFilter.VIDEOS to AppIconKind.VIDEO),
                    Triple(stringResource(R.string.category_audio), categoryCounts.audio, FileFilter.MUSIC to AppIconKind.MUSIC),
                    Triple(stringResource(R.string.category_image), categoryCounts.images, FileFilter.IMAGES to AppIconKind.IMAGE),
                    Triple(stringResource(R.string.category_document), categoryCounts.documents, FileFilter.DOCUMENTS to AppIconKind.FILE),
                )
                if (compact) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        tiles.chunked(2).forEach { pair ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { (label, count, spec) ->
                                    MediaCategoryTile(label, count, countsScanning, spec.second, onClick = { onOpenCategory(spec.first) }, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        tiles.forEach { (label, count, spec) ->
                            MediaCategoryTile(label, count, countsScanning, spec.second, onClick = { onOpenCategory(spec.first) }, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        item(key = "recent_used") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(stringResource(R.string.file_manager_recent_title))
                if (recentFiles.isEmpty()) {
                    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), colors = SurfaceDefaults.colors(containerColor = colors.card.copy(alpha = 0.7f))) {
                        Text(stringResource(R.string.file_manager_recent_empty), fontSize = 14.sp, color = colors.textSecondary, modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp))
                    }
                } else if (compact) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        recentFiles.take(6).forEach { recent -> RecentFileCard(recent, true, { onOpenRecentFile(recent.file) }, Modifier.fillMaxWidth()) }
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp)) {
                        items(recentFiles, key = { it.file.absolutePath }) { recent ->
                            RecentFileCard(recent, false, { onOpenRecentFile(recent.file) }, Modifier.width(222.dp))
                        }
                    }
                }
            }
        }

        item(key = "locations_tools") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(stringResource(R.string.file_manager_locations_heading))
                val usbTiles = usbLocations.map { loc ->
                    val free = usbStorageStats[loc.root.absolutePath]?.let { stringResource(R.string.file_manager_storage_free, formatBytes(it.availableBytes)) }
                        ?: stringResource(R.string.file_manager_browse_folders)
                    Triple(loc.label, free, { onOpenUsb(loc) })
                }
                if (compact) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LocationToolTile(stringResource(R.string.file_manager_internal_storage), if (hasFullAccess) internalFree else stringResource(R.string.perm_full_action), AppIconKind.STORAGE, if (hasFullAccess) onOpenStorage else onRequestFullAccess, Modifier.fillMaxWidth())
                        usbTiles.forEach { (title, sub, action) -> LocationToolTile(title, sub, AppIconKind.STORAGE, action, Modifier.fillMaxWidth()) }
                        LocationToolTile(stringResource(R.string.sftp_action), stringResource(R.string.file_manager_sftp_desc), AppIconKind.LINK, onOpenSftp, Modifier.fillMaxWidth())
                        LocationToolTile(stringResource(R.string.action_recycle_bin), recycleLabel, AppIconKind.TRASH, onOpenRecycleBin, Modifier.fillMaxWidth())
                        LocationToolTile(stringResource(R.string.action_clean_storage), stringResource(R.string.file_manager_clean_desc), AppIconKind.CLEAN, onCleanStorage, Modifier.fillMaxWidth())
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp)) {
                        item(key = "loc_internal") { LocationToolTile(stringResource(R.string.file_manager_internal_storage), if (hasFullAccess) internalFree else stringResource(R.string.perm_full_action), AppIconKind.STORAGE, if (hasFullAccess) onOpenStorage else onRequestFullAccess, Modifier.width(230.dp)) }
                        items(usbLocations, key = { it.root.absolutePath }) { loc ->
                            val free = usbStorageStats[loc.root.absolutePath]?.let { stringResource(R.string.file_manager_storage_free, formatBytes(it.availableBytes)) } ?: stringResource(R.string.file_manager_browse_folders)
                            LocationToolTile(loc.label, free, AppIconKind.STORAGE, { onOpenUsb(loc) }, Modifier.width(230.dp))
                        }
                        item(key = "loc_sftp") { LocationToolTile(stringResource(R.string.sftp_action), stringResource(R.string.file_manager_sftp_desc), AppIconKind.LINK, onOpenSftp, Modifier.width(220.dp)) }
                        item(key = "loc_trash") { LocationToolTile(stringResource(R.string.action_recycle_bin), recycleLabel, AppIconKind.TRASH, onOpenRecycleBin, Modifier.width(210.dp)) }
                        item(key = "loc_clean") { LocationToolTile(stringResource(R.string.action_clean_storage), stringResource(R.string.file_manager_clean_desc), AppIconKind.CLEAN, onCleanStorage, Modifier.width(220.dp)) }
                    }
                }
            }
        }
    }
}
