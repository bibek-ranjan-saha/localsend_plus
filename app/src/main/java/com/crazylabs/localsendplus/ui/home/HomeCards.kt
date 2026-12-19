@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.TransferDirection
import com.crazylabs.localsendplus.data.model.TransferSession
import com.crazylabs.localsendplus.data.model.TransferStage
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.LiveDot
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.MotionTokens
import com.crazylabs.localsendplus.util.NetworkMonitor

@Composable
internal fun TopRow(
    incoming: TransferSession?,
    status: StatusState,
    compact: Boolean,
    deviceName: String,
    sendFocus: FocusRequester,
    acceptFocus: FocusRequester,
    rejectFocus: FocusRequester,
    onSend: () -> Unit,
    onToggleReceive: () -> Unit,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onCancelTransfer: (TransferSession) -> Unit,
    onSkipChecksum: (TransferSession) -> Unit,
    onSkipPublish: (TransferSession) -> Unit,
) {
    val simpleUi = AppTheme.simpleUi
    AnimatedContent(
        targetState = incoming,
        contentKey = { it?.sessionId ?: "normal" },
        transitionSpec = {
            if (simpleUi) EnterTransition.None togetherWith ExitTransition.None
            else (slideInVertically(tween(MotionTokens.ComponentEnterMs, easing = FastOutSlowInEasing)) { it / 10 } +
                fadeIn(tween(MotionTokens.ComponentEnterMs))) togetherWith
                (slideOutVertically(tween(MotionTokens.ComponentExitMs, easing = FastOutSlowInEasing)) { -it / 10 } +
                    fadeOut(tween(MotionTokens.ComponentExitMs)))
        },
        label = "homeTopRow",
    ) { request ->
        if (request != null) {
            val lowSpace = request.insufficientStorage
            TransferHeader(request, compact, pending = true) {
                TvButton(
                    label = stringResource(R.string.accept),
                    icon = AppIconKind.CHECK,
                    modifier = Modifier.focusRequester(acceptFocus),
                    primary = !lowSpace,
                    onClick = onAccept,
                )
                TvButton(
                    label = stringResource(R.string.reject),
                    icon = AppIconKind.CLOSE,
                    modifier = Modifier.focusRequester(rejectFocus),
                    containerColor = if (lowSpace) AppTheme.colors.error else Color.Unspecified,
                    onClick = onReject,
                )
            }
        } else if (status is StatusState.Busy) {
            val session = status.session
            TransferHeader(session, compact, pending = false, extraCount = status.extraCount) {
                SendButton(sendFocus, compact, onSend)
                TvButton(
                    label = stringResource(R.string.cancel_transfer),
                    icon = AppIconKind.CLOSE,
                    compact = compact,
                    onClick = { onCancelTransfer(session) },
                )
                if (session.stage == TransferStage.PUBLISHING && session.direction == TransferDirection.RECEIVING) {
                    TvButton(stringResource(R.string.skip_playable_copy_action), compact = true, onClick = { onSkipPublish(session) })
                }
                if (session.hasPendingChecksum) {
                    TvButton(stringResource(R.string.skip_checksum_action), compact = true, onClick = { onSkipChecksum(session) })
                }
            }
        } else {
            val context = LocalContext.current
            val colors = AppTheme.colors
            val receiving = status == StatusState.Receiving
            val offline = status == StatusState.NoNetwork
            val indicator = if (receiving) colors.accent else colors.textSecondary
            val label = when {
                offline -> R.string.no_network
                receiving -> R.string.ready_to_receive
                else -> R.string.monitor_offline
            }
            Column(
                Modifier.fillMaxWidth().padding(vertical = if (compact) 16.dp else 26.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    LiveDot(active = receiving, color = indicator, size = 8.dp)
                    Text(stringResource(label), color = indicator, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = deviceName, fontSize = if (compact) 42.sp else 48.sp,
                    letterSpacing = (-1.7).sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (offline) BodyText(stringResource(R.string.no_network_hint))
                Spacer(Modifier.height(if (compact) 24.dp else 30.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SendButton(sendFocus, compact, onSend)
                    TvButton(
                        label = stringResource(when {
                            offline -> R.string.open_settings
                            receiving -> R.string.monitor_disable
                            else -> R.string.monitor_enable
                        }),
                        compact = compact,
                        icon = if (offline) AppIconKind.SETTINGS else AppIconKind.POWER,
                        containerColor = colors.textPrimary.copy(alpha = 0.09f),
                        onClick = if (offline) ({ NetworkMonitor.openWirelessSettings(context) }) else onToggleReceive,
                    )
                }
            }
        }
    }
}

@Composable
private fun SendButton(focus: FocusRequester, compact: Boolean, onClick: () -> Unit) {
    TvButton(
        label = stringResource(R.string.send_title),
        modifier = Modifier.focusRequester(focus),
        icon = AppIconKind.SEND,
        primary = true,
        compact = compact,
        onClick = onClick,
    )
}

@Composable
private fun BodyText(text: String) {
    Text(text = text, fontSize = 15.sp, color = AppTheme.colors.textSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
}
