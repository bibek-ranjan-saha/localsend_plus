package com.crazylabs.localsendplus.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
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
import com.crazylabs.localsendplus.data.model.FileTransferState
import com.crazylabs.localsendplus.data.model.TransferDirection
import com.crazylabs.localsendplus.data.model.TransferSession
import com.crazylabs.localsendplus.data.model.TransferStatus
import com.crazylabs.localsendplus.ui.theme.AppTheme
import kotlinx.coroutines.delay

/**
 * The single completion moment for every transfer.
 *
 * It lives at the activity root rather than on the Home screen so the result
 * follows the transfer wherever the user is: sending, browsing files, or in
 * settings. Success, incomplete, and failed results share one spatial position
 * and one motion, and the failing file is named so the user has something
 * actionable to look at.
 *
 * A successful transfer additionally gets a confetti field made from the
 * transfer's own file thumbnails, with file-type icons for anything that has no
 * artwork. Receiving gets a direct shortcut to the received folder.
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
    val onView = onViewReceivedFiles
    val viewReceivedFiles: (() -> Unit)? = if (
        succeeded && result.direction == TransferDirection.RECEIVING
    ) {
        onView?.let { action ->
            {
                onDismiss()
                action()
            }
        }
    } else {
        null
    }

    if (succeeded && !AppTheme.simpleUi) {
        SuccessCelebration(
            result = result,
            visible = visible,
            onDismiss = onDismiss,
            onViewReceivedFiles = viewReceivedFiles,
            files = result.files.values.toList(),
        )
    } else {
        AnimatedPopupDialog(
            visible = visible,
            onDismissRequest = onDismiss,
        ) {
            ResultCard(
                result = result,
                succeeded = succeeded,
                onDismiss = onDismiss,
                onViewReceivedFiles = viewReceivedFiles,
            )
        }
    }
}

@Composable
private fun SuccessCelebration(
    result: TransferSession,
    visible: Boolean,
    onDismiss: () -> Unit,
    onViewReceivedFiles: (() -> Unit)?,
    files: List<FileTransferState>,
) {
    val colors = AppTheme.colors
    AnimatedFullscreenPopupDialog(
        visible = visible,
        onDismissRequest = onDismiss,
    ) {
        // This effect lives inside the dialog content so the card animates from
        // its small state after the full-screen surface is composed.
        var cardVisible by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { cardVisible = true }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.42f)),
        ) {
            // A soft success glow keeps the card grounded in the celebration
            // instead of floating over an anonymous scrim.
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(560.dp)
                    .background(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                colors.success.copy(alpha = 0.16f),
                                Color.Transparent,
                            ),
                        ),
                        shape = CircleShape,
                    ),
            )
            CelebrationConfetti(
                sessionId = result.sessionId,
                files = files,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                PopupMotion(
                    visible = cardVisible && visible,
                    modifier = Modifier.padding(24.dp),
                ) {
                    ResultCard(
                        result = result,
                        succeeded = true,
                        onDismiss = onDismiss,
                        onViewReceivedFiles = onViewReceivedFiles,
                    )
                }
            }
        }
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

    LaunchedEffect(Unit) {
        delay(140)
        runCatching { primaryFocus.requestFocus() }
    }

    Surface(
        modifier = Modifier.widthIn(max = 520.dp),
        shape = RoundedCornerShape(22.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.card),
    ) {
        Column(
            modifier = Modifier.padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .background(tint.copy(alpha = 0.16f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (succeeded) "✓" else "!",
                    fontSize = 42.sp,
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
                    colors = SurfaceDefaults.colors(
                        containerColor = colors.error.copy(alpha = 0.10f),
                    ),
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
                        Text(
                            text = problemFile.error,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = colors.error,
                        )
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
                    TvButton(
                        label = stringResource(R.string.done),
                        onClick = onDismiss,
                    )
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
