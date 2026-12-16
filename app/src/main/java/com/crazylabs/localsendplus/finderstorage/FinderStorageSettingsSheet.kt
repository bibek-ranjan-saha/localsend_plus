package com.crazylabs.localsendplus.finderstorage

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvToggleRow
import com.crazylabs.localsendplus.ui.files.StorageAccess
import com.crazylabs.localsendplus.ui.theme.AppTheme

/**
 * Mobile-only overlay displaying Mac Finder Wireless Access controls, storage permission status,
 * active 6-digit pairing confirmation code, and paired Mac revocation.
 */
@Composable
fun FinderStorageSettingsOverlay(
    context: Context,
    enabled: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onClose: () -> Unit,
) {
    val colors = AppTheme.colors
    val pairingManager = LocalSendCore.finderPairing
    val activeChallenge by pairingManager.currentChallenge.collectAsState()
    val pairedCount by pairingManager.pairedClientCount.collectAsState()
    val hasFullStorage = StorageAccess.hasFullAccess(context)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background.copy(alpha = 0.96f))
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface, RoundedCornerShape(16.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Mac Finder Wireless Storage",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
            )
            Text(
                text = "Exposes shared storage over encrypted TLS and Bonjour (_localsendfinder._tcp) to Unified Finder Storage on your Mac.",
                fontSize = 13.sp,
                color = colors.textSecondary,
            )

            TvToggleRow(
                label = "Enable Mac Finder Storage",
                description = if (enabled) {
                    val port = LocalSendCore.finderServer?.listeningPort ?: 0
                    if (port > 0) "Listening via TLS on port $port" else "Starting Finder TLS server..."
                } else {
                    "Off — Mac cannot browse this phone wirelessly"
                },
                checked = enabled,
                onCheckedChange = onToggleEnabled,
            )

            if (!hasFullStorage) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "All-Files Access not granted (limited to LocalSend folder)",
                        fontSize = 12.sp,
                        color = colors.warning,
                        modifier = Modifier.weight(1f),
                    )
                    TvButton(
                        label = "Grant",
                        compact = true,
                        onClick = { StorageAccess.openFullAccessSettings(context) },
                    )
                }
            }

            activeChallenge?.let { challenge ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.accent.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Pairing request from ${challenge.clientName}",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = "Enter this code on your Mac: ${challenge.code}",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.accent,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Paired Macs: $pairedCount",
                    fontSize = 13.sp,
                    color = colors.textSecondary,
                )
                if (pairedCount > 0) {
                    TvButton(
                        label = "Revoke All",
                        compact = true,
                        containerColor = colors.surface,
                        onClick = { pairingManager.revokeAll() },
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            TvButton(
                label = "Done",
                fillWidth = true,
                onClick = onClose,
            )
        }
    }
}
