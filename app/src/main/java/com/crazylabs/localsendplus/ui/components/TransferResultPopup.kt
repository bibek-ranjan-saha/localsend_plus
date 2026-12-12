package com.crazylabs.localsendplus.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.TransferDirection
import com.crazylabs.localsendplus.data.model.TransferSession
import com.crazylabs.localsendplus.data.model.TransferStatus
import com.crazylabs.localsendplus.ui.theme.AppTheme

/**
 * Clean, calm transfer result dialog shown at the activity root.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TransferResultPopup(
    result: TransferSession?,
    visible: Boolean,
    onDismiss: () -> Unit,
    onViewReceivedFiles: (() -> Unit)? = null,
) {
    if (result == null) return
    val succeeded = result.status == TransferStatus.COMPLETED
    val viewReceivedFiles: (() -> Unit)? = if (succeeded && result.direction == TransferDirection.RECEIVING) {
        onViewReceivedFiles?.let { action -> { onDismiss(); action() } }
    } else null

    AnimatedPopupDialog(visible = visible, onDismissRequest = onDismiss) {
        ResultCard(
            result = result,
            succeeded = succeeded,
            onDismiss = onDismiss,
            onViewReceivedFiles = viewReceivedFiles,
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ResultCard(
    result: TransferSession,
    succeeded: Boolean,
    onDismiss: () -> Unit,
    onViewReceivedFiles: (() -> Unit)?,
) {
    val colors = AppTheme.colors
    val incomplete = result.status == TransferStatus.INCOMPLETE
    val tint = when {
        succeeded -> colors.success
        incomplete -> colors.warning
        else -> colors.error
    }
    val title = when (result.status) {
        TransferStatus.COMPLETED -> stringResource(R.string.transfer_result_success)
        TransferStatus.INCOMPLETE -> stringResource(R.string.transfer_incomplete)
        else -> stringResource(R.string.transfer_failed)
    }
    val failedCount = result.files.values.count { it.status != TransferStatus.COMPLETED }
    val description = if (succeeded) {
        stringResource(R.string.transfer_result_success_desc, result.fileCount)
    } else {
        stringResource(R.string.transfer_result_failure_desc, failedCount.coerceAtLeast(1))
    }
    val peerLine = stringResource(
        if (result.direction == TransferDirection.RECEIVING) R.string.incoming_from else R.string.send_to,
        result.peerAlias,
    )
    val problemFile = result.files.values.firstOrNull { !it.error.isNullOrBlank() }
    val primaryFocus = remember { FocusRequester() }
    RequestInitialFocus(primaryFocus)

    Surface(
        modifier = Modifier.widthIn(max = 500.dp).fillMaxWidth(0.92f),
        shape = RoundedCornerShape(20.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.card),
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(tint.copy(alpha = 0.14f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (succeeded) "\u2713" else "!",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = tint,
                )
            }
            Text(
                text = title,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = peerLine,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = description,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = colors.textMuted,
                textAlign = TextAlign.Center,
            )

            if (!succeeded && problemFile?.error != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = SurfaceDefaults.colors(containerColor = colors.error.copy(alpha = 0.10f)),
                ) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text(
                            text = problemFile.fileName,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.size(2.dp))
                        Text(text = problemFile.error, fontSize = 12.sp, lineHeight = 17.sp, color = colors.error)
                    }
                }
            }

            Spacer(Modifier.size(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onViewReceivedFiles != null) {
                    TvButton(label = stringResource(R.string.done), onClick = onDismiss)
                    TvButton(
                        label = stringResource(R.string.transfer_view_received_files),
                        modifier = Modifier.focusRequester(primaryFocus),
                        primary = true,
                        onClick = onViewReceivedFiles,
                    )
                } else {
                    TvButton(
                        label = stringResource(R.string.done),
                        modifier = Modifier.focusRequester(primaryFocus),
                        primary = true,
                        onClick = onDismiss,
                    )
                }
            }
        }
    }
}
