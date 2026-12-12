@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.send

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.TransferSession
import com.crazylabs.localsendplus.data.model.TransferStatus
import com.crazylabs.localsendplus.ui.components.TransferLiveMetrics
import com.crazylabs.localsendplus.ui.components.TransferProgressLine
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvProgressBar
import com.crazylabs.localsendplus.ui.components.transferBarProgress
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.MotionTokens

@Composable
internal fun TransferProgress(
    session: TransferSession?,
    waitingText: String,
    onCancel: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val finished = session != null && session.status != TransferStatus.PENDING && session.status != TransferStatus.IN_PROGRESS
    val actionFocus = remember { FocusRequester() }
    LaunchedEffect(finished) { runCatching { actionFocus.requestFocus() } }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary,
            text = when (session?.status) {
                TransferStatus.COMPLETED -> stringResource(R.string.transfer_complete)
                TransferStatus.FAILED -> stringResource(R.string.transfer_failed)
                TransferStatus.CANCELLED -> stringResource(R.string.transfer_cancelled)
                TransferStatus.INCOMPLETE -> stringResource(R.string.transfer_incomplete)
                TransferStatus.PENDING -> stringResource(R.string.transfer_starting)
                else -> stringResource(R.string.transfer_in_progress)
            },
        )
        Spacer(Modifier.height(16.dp))

        if (session == null) {
            Text(waitingText, fontSize = 15.sp, color = colors.textMuted)
        } else {
            Text(text = stringResource(R.string.send_to, session.peerAlias), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
            Spacer(Modifier.height(10.dp))
            val barProgress = session.transferBarProgress()
            val percent by animateIntAsState(
                targetValue = ((barProgress ?: 0f) * 100).toInt().coerceIn(0, 100),
                animationSpec = if (AppTheme.simpleUi) snap() else tween(MotionTokens.ProgressDurationMs * 2),
                label = "sendPercent",
            )
            if (barProgress != null) {
                Text(text = "$percent%", fontSize = 44.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                Spacer(Modifier.height(6.dp))
            }
            TvProgressBar(progress = barProgress ?: 0f, indeterminate = barProgress == null, stage = session.stage)
            Spacer(Modifier.height(8.dp))
            TransferProgressLine(session)
            TransferLiveMetrics(session)

            Spacer(Modifier.height(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                session.files.values.forEach { file ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(text = file.fileName, modifier = Modifier.weight(1f), fontSize = 16.sp, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = file.error ?: statusLabel(file.status),
                            modifier = Modifier.weight(0.55f),
                            fontSize = 14.sp,
                            color = if (file.error != null) colors.error else statusColor(file.status),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (finished) {
                TvButton(label = stringResource(R.string.done), modifier = Modifier.focusRequester(actionFocus), onClick = onDone)
            } else {
                TvButton(label = stringResource(R.string.cancel_transfer), modifier = Modifier.focusRequester(actionFocus), containerColor = colors.error, onClick = onCancel)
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
