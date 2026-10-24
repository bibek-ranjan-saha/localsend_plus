package com.crazylabs.localsendplus.ui.send

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.TransferSession
import com.crazylabs.localsendplus.data.model.TransferStatus
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.components.SectionHeader
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvProgressBar
import com.crazylabs.localsendplus.ui.theme.AppTheme

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TransferProgress(
    session: TransferSession?,
    waitingText: String,
    onCancel: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val finished = session != null &&
        session.status != TransferStatus.PENDING &&
        session.status != TransferStatus.IN_PROGRESS

    val actionFocus = remember { FocusRequester() }
    LaunchedEffect(finished) { runCatching { actionFocus.requestFocus() } }

    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            when (session?.status) {
                TransferStatus.COMPLETED -> stringResource(R.string.transfer_complete)
                TransferStatus.FAILED -> stringResource(R.string.transfer_failed)
                TransferStatus.CANCELLED -> stringResource(R.string.transfer_cancelled)
                TransferStatus.INCOMPLETE -> stringResource(R.string.transfer_incomplete)
                TransferStatus.PENDING -> stringResource(R.string.transfer_starting)
                else -> stringResource(R.string.transfer_in_progress)
            }
        )

        Spacer(Modifier.height(16.dp))

        if (session == null) {
            Text(waitingText, fontSize = 15.sp, color = colors.textMuted)
        } else {
            Text(
                text = stringResource(R.string.send_to, session.peerAlias),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = pluralStringResource(R.plurals.file_count_plural, session.fileCount, session.fileCount),
                fontSize = 14.sp,
                color = colors.textSecondary,
            )
            TvProgressBar(progress = session.progressPercent / 100f)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        R.string.progress_label,
                        formatBytes(session.transferredBytes),
                        formatBytes(session.totalBytes),
                    ),
                    modifier = Modifier.weight(1f),
                    fontSize = 14.sp,
                    color = colors.textSecondary,
                )
                Text(
                    text = "${session.progressPercent}%",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.accent,
                )
            }

            Spacer(Modifier.height(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                session.files.values.forEach { file ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = file.fileName,
                            modifier = Modifier.weight(1f),
                            fontSize = 14.sp,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = statusLabel(file.status),
                            fontSize = 13.sp,
                            color = statusColor(file.status),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (finished) {
                TvButton(
                    label = stringResource(R.string.done),
                    modifier = Modifier.focusRequester(actionFocus),
                    onClick = onDone,
                )
            } else {
                TvButton(
                    label = stringResource(R.string.cancel_transfer),
                    modifier = Modifier.focusRequester(actionFocus),
                    containerColor = colors.error,
                    onClick = onCancel,
                )
            }
        }
    }
}

@Composable
private fun statusLabel(status: TransferStatus): String = when (status) {
    TransferStatus.PENDING -> stringResource(R.string.status_pending)
    TransferStatus.IN_PROGRESS -> stringResource(R.string.transfer_in_progress)
    TransferStatus.COMPLETED -> stringResource(R.string.status_complete)
    TransferStatus.INCOMPLETE -> stringResource(R.string.status_incomplete)
    TransferStatus.FAILED -> stringResource(R.string.status_failed)
    TransferStatus.CANCELLED -> stringResource(R.string.status_cancelled)
}

@Composable
private fun statusColor(status: TransferStatus): Color {
    val colors = AppTheme.colors
    return when (status) {
        TransferStatus.COMPLETED -> colors.success
        TransferStatus.FAILED, TransferStatus.INCOMPLETE -> colors.error
        else -> colors.textMuted
    }
}
