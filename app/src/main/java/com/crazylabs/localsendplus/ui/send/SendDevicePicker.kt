@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.send

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.Peer
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.LocalCompactHeader
import com.crazylabs.localsendplus.ui.components.RequestInitialFocus
import com.crazylabs.localsendplus.ui.components.StaggeredAppear
import com.crazylabs.localsendplus.ui.components.TransferVisual
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.home.DeviceTile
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
    val scanFocus = remember { FocusRequester() }

    // The Scan button stays mounted while discovery populates the list.
    RequestInitialFocus(scanFocus)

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
                icon = AppIconKind.SCAN,
                compact = compactHeader,
                onClick = onScan,
            )
        }
        Spacer(Modifier.height(14.dp))

        if (peers.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 28.dp, horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TransferVisual(AppIconKind.SCAN, size = if (compactHeader) 142.dp else 124.dp, moving = scanning)
                Spacer(Modifier.height(32.dp))
                Text(
                    text = stringResource(when {
                        !hasNetwork -> R.string.no_network
                        scanFailed -> R.string.error_network
                        scanning -> R.string.scanning
                        else -> R.string.no_devices_found
                    }),
                    fontSize = 19.sp, fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center, color = colors.textPrimary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(if (!hasNetwork) R.string.no_network_hint else R.string.no_devices_hint),
                    fontSize = 15.sp, lineHeight = 21.sp,
                    textAlign = TextAlign.Center, color = colors.textSecondary,
                )
                if (!hasNetwork) {
                    Spacer(Modifier.height(12.dp))
                    TvButton(
                        label = stringResource(R.string.open_settings),
                        primary = true,
                        onClick = onOpenNetworkSettings,
                    )
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(peers, key = { _, peer -> peer.id }) { index, peer ->
                    StaggeredAppear(index = index) {
                        DeviceTile(
                            peer = peer,
                            onClick = { onPick(peer) },
                        )
                    }
                }
            }
        }
    }
}
