@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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
import androidx.tv.material3.Border
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.TransferSession
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.WaitingVisual
import com.crazylabs.localsendplus.ui.theme.AppTheme

@Composable
internal fun IncomingCard(
    session: TransferSession,
    compact: Boolean,
    acceptFocus: FocusRequester,
    rejectFocus: FocusRequester,
    onAccept: () -> Unit,
    onReject: () -> Unit,
) {
    val colors = AppTheme.colors
    val lowSpace = session.insufficientStorage
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.card),
        border = Border(BorderStroke(2.dp, if (lowSpace) colors.warning else colors.accent)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 18.dp else 32.dp, vertical = if (compact) 18.dp else 26.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = stringResource(R.string.incoming_transfer), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = if (lowSpace) colors.warning else colors.accentSecondary)
                Spacer(Modifier.height(6.dp))
                Text(text = session.peerAlias, fontSize = if (compact) 24.sp else 30.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(6.dp))
                Text(
                    text = pluralStringResource(R.plurals.file_count_plural, session.fileCount, session.fileCount) +
                        " · " + stringResource(R.string.total_size, formatBytes(session.totalBytes)),
                    fontSize = 17.sp,
                    color = colors.textSecondary,
                )
                if (lowSpace) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(
                            R.string.incoming_insufficient_storage,
                            formatBytes(session.totalBytes),
                            formatBytes(session.availableStorageBytes ?: 0L),
                        ),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.warning,
                    )
                }
                val names = session.files.values.take(3)
                if (names.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    names.forEach { file ->
                        Text(text = file.fileName, fontSize = 15.sp, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TvButton(
                        label = stringResource(R.string.accept),
                        modifier = Modifier.focusRequester(acceptFocus),
                        primary = !lowSpace,
                        onClick = onAccept,
                    )
                    TvButton(
                        label = stringResource(R.string.reject),
                        modifier = Modifier.focusRequester(rejectFocus),
                        containerColor = if (lowSpace) colors.error else colors.track,
                        contentColor = if (lowSpace) androidx.compose.ui.graphics.Color.White else colors.textPrimary,
                        onClick = onReject,
                    )
                }
            }
            if (!compact) {
                Box(contentAlignment = Alignment.Center) {
                    WaitingVisual(icon = AppIconKind.RECEIVE, size = 120.dp, searching = true)
                }
            }
        }
    }
}
