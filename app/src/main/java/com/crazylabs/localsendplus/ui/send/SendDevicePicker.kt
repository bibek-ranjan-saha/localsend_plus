@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.send

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.crazylabs.localsendplus.data.model.Peer
import com.crazylabs.localsendplus.ui.components.AppIcon
import com.crazylabs.localsendplus.ui.components.LocalCompactHeader
import com.crazylabs.localsendplus.ui.components.ScanningVisual
import com.crazylabs.localsendplus.ui.components.StaggeredAppear
import com.crazylabs.localsendplus.ui.components.StatusPill
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvCard
import com.crazylabs.localsendplus.ui.components.iconForDeviceType
import com.crazylabs.localsendplus.ui.home.deviceTypeLabel
import com.crazylabs.localsendplus.ui.theme.AppTheme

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
    val compactHeader = LocalCompactHeader.current
    val firstPeerFocus = remember { FocusRequester() }
    val scanFocus = remember { FocusRequester() }
    val networkFocus = remember { FocusRequester() }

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
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.send_choose_device),
                modifier = Modifier.weight(1f),
                fontSize = if (compactHeader) 18.sp else 22.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TvButton(
                label = stringResource(if (scanning) R.string.scanning else R.string.send_scan),
                modifier = Modifier.focusRequester(scanFocus),
                compact = compactHeader,
                onClick = onScan,
            )
        }
        Spacer(Modifier.height(14.dp))

        if (peers.isEmpty()) {
            Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = SurfaceDefaults.colors(containerColor = colors.card)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    ScanningVisual(size = 128.dp, active = hasNetwork)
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
                            text = stringResource(if (!hasNetwork) R.string.no_network_hint else R.string.no_devices_hint),
                            fontSize = 15.sp,
                            color = colors.textSecondary,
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
                itemsIndexed(peers, key = { _, peer -> peer.id }) { index, peer ->
                    StaggeredAppear(index = index) {
                        TvCard(
                            onClick = { onPick(peer) },
                            modifier = if (peer == peers.first()) Modifier.focusRequester(firstPeerFocus) else Modifier,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                Box(modifier = Modifier.padding(end = 4.dp), contentAlignment = Alignment.Center) {
                                    AppIcon(kind = iconForDeviceType(peer.info.deviceType), tint = colors.textSecondary, size = 28.dp)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = peer.info.alias, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(text = deviceTypeLabel(peer), fontSize = 14.sp, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
