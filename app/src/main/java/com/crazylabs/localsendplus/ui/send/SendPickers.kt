package com.crazylabs.localsendplus.ui.send

import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.data.model.Peer
import com.crazylabs.localsendplus.ui.components.AnimatedAppear
import com.crazylabs.localsendplus.ui.components.AppIcon
import com.crazylabs.localsendplus.ui.components.ScanningVisual
import com.crazylabs.localsendplus.ui.components.SectionHeader
import com.crazylabs.localsendplus.ui.components.StatusPill
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvCard
import com.crazylabs.localsendplus.ui.components.iconForDeviceType
import com.crazylabs.localsendplus.ui.files.FileBrowser
import com.crazylabs.localsendplus.ui.files.rememberFileBrowserState
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun DevicePicker(
    peers: List<Peer>,
    scanning: Boolean,
    scanFailed: Boolean,
    hasNetwork: Boolean,
    onScan: () -> Unit,
    onOpenNetworkSettings: () -> Unit,
    onPick: (Peer) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val firstPeerFocus = remember { FocusRequester() }
    val scanFocus = remember { FocusRequester() }
    val networkFocus = remember { FocusRequester() }

    // Land on the first device as soon as discovery finds one; without a
    // network the only useful control is the one that fixes that; otherwise
    // it is "Scan network".
    LaunchedEffect(peers.isNotEmpty(), hasNetwork) {
        runCatching {
            when {
                peers.isNotEmpty() -> firstPeerFocus.requestFocus()
                !hasNetwork -> networkFocus.requestFocus()
                else -> scanFocus.requestFocus()
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SectionHeader(stringResource(R.string.send_choose_device))
            Spacer(Modifier.weight(1f))
            TvButton(
                label = if (scanning) stringResource(R.string.scanning)
                else stringResource(R.string.send_scan),
                modifier = Modifier.focusRequester(scanFocus),
                onClick = onScan,
            )
        }

        Spacer(Modifier.height(14.dp))

        if (peers.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = SurfaceDefaults.colors(containerColor = colors.card),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    ScanningVisual(
                        size = 128.dp,
                        active = hasNetwork,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                !hasNetwork -> stringResource(R.string.no_network)
                                scanFailed -> stringResource(R.string.error_network)
                                scanning -> stringResource(R.string.scanning)
                                else -> stringResource(R.string.no_devices_found)
                            },
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (!hasNetwork) {
                                stringResource(R.string.no_network_hint)
                            } else {
                                stringResource(R.string.no_devices_hint)
                            },
                            fontSize = 13.sp,
                            color = colors.textMuted,
                        )
                        if (!hasNetwork) {
                            Spacer(Modifier.height(12.dp))
                            TvButton(
                                label = stringResource(R.string.open_settings),
                                modifier = Modifier.focusRequester(networkFocus),
                                primary = true,
                                onClick = onOpenNetworkSettings,
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(peers, key = { it.id }) { peer ->
                    AnimatedAppear {
                        TvCard(
                            onClick = { onPick(peer) },
                            modifier = if (peer == peers.first()) {
                                Modifier.focusRequester(firstPeerFocus)
                            } else {
                                Modifier
                            },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                Box(
                                    modifier = Modifier.padding(end = 4.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    AppIcon(
                                        kind = iconForDeviceType(peer.info.deviceType),
                                        tint = colors.accent,
                                        size = 28.dp,
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = peer.info.alias,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${peer.info.deviceModel ?: peer.info.deviceType} · ${peer.ip}",
                                        fontSize = 12.sp,
                                        color = colors.textSecondary,
                                    )
                                }
                                StatusPill(text = stringResource(R.string.cd_status_online), active = true)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun FilePicker(
    selected: Set<String>,
    onToggle: (File) -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val saveDir = remember { LocalSendCore.settings.saveDirectory.apply { mkdirs() } }
    val root = remember {
        @Suppress("DEPRECATION")
        val external = Environment.getExternalStorageDirectory()
        if (external != null && external.canRead() && !external.listFiles().isNullOrEmpty()) {
            external
        } else {
            saveDir
        }
    }
    val rootLabel = if (root.absolutePath == saveDir.absolutePath) {
        stringResource(R.string.breadcrumb_received)
    } else {
        stringResource(R.string.breadcrumb_root)
    }
    val receivedLabel = stringResource(R.string.breadcrumb_received)
    val crumbLabels = mapOf(
        root.absolutePath to rootLabel,
        saveDir.absolutePath to receivedLabel,
    )
    val state = rememberFileBrowserState(root)

    BackHandler(enabled = state.canGoUp) { state.up() }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SectionHeader(stringResource(R.string.send_choose_files))
            Spacer(Modifier.weight(1f))
            TvButton(label = stringResource(R.string.file_manager_received)) { state.open(saveDir) }
            TvButton(label = stringResource(R.string.file_manager_storage)) { state.reset() }
        }

        Spacer(Modifier.height(14.dp))

        Box(modifier = Modifier.weight(1f)) {
            FileBrowser(
                state = state,
                emptyText = stringResource(R.string.folder_empty),
                modifier = Modifier.fillMaxSize(),
                labels = crumbLabels,
                allowMultiSelect = true,
                selectedPaths = selected,
                onToggleSelect = onToggle,
            )
        }

        Spacer(Modifier.height(16.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = pluralStringResource(R.plurals.file_count_plural, selected.size, selected.size),
                fontSize = 14.sp,
                color = colors.textMuted,
            )
            Spacer(Modifier.weight(1f))
            TvButton(
                label = if (selected.isEmpty()) stringResource(R.string.send_select_hint)
                else pluralStringResource(R.plurals.send_action, selected.size, selected.size),
                primary = selected.isNotEmpty(),
                onClick = { if (selected.isNotEmpty()) onSend() },
            )
        }
    }
}
