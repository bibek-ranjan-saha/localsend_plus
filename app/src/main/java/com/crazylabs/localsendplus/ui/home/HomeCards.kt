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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.TransferDirection
import com.crazylabs.localsendplus.data.model.TransferSession
import com.crazylabs.localsendplus.data.model.TransferStage
import com.crazylabs.localsendplus.ui.components.AppIcon
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.LiveDot
import com.crazylabs.localsendplus.ui.components.ReceivingBasketVisual
import com.crazylabs.localsendplus.ui.components.ScanningVisual
import com.crazylabs.localsendplus.ui.components.TransferLiveMetrics
import com.crazylabs.localsendplus.ui.components.TransferProgressLine
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvFocusFrame
import com.crazylabs.localsendplus.ui.components.TvProgressBar
import com.crazylabs.localsendplus.ui.components.readableOn
import com.crazylabs.localsendplus.ui.components.rememberClickSound
import com.crazylabs.localsendplus.ui.components.rememberIdleWave
import com.crazylabs.localsendplus.ui.components.touchClickable
import com.crazylabs.localsendplus.ui.components.transferBarProgress
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.MotionTokens
import com.crazylabs.localsendplus.util.NetworkMonitor

@Composable
internal fun TopRow(
    incoming: TransferSession?,
    status: StatusState,
    activeSessions: List<TransferSession>,
    compact: Boolean,
    deviceName: String,
    peerCount: Int,
    sendFocus: FocusRequester,
    acceptFocus: FocusRequester,
    rejectFocus: FocusRequester,
    onSend: () -> Unit,
    onToggleReceive: () -> Unit,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onCancelTransfer: (TransferSession) -> Unit,
    onSkipChecksum: (TransferSession) -> Unit,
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
            IncomingCard(session = request, compact = compact, acceptFocus = acceptFocus, rejectFocus = rejectFocus, onAccept = onAccept, onReject = onReject)
        } else if (compact) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SendCard(focusRequester = sendFocus, onClick = onSend, modifier = Modifier.fillMaxWidth())
                StatusCard(status = status, activeSessions = activeSessions, deviceName = deviceName, peerCount = peerCount, compact = true, onToggleReceive = onToggleReceive, onCancelTransfer = onCancelTransfer, onSkipChecksum = onSkipChecksum, modifier = Modifier.fillMaxWidth())
            }
        } else {
            Row(modifier = Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SendCard(focusRequester = sendFocus, onClick = onSend, modifier = Modifier.weight(1f).fillMaxHeight())
                StatusCard(status = status, activeSessions = activeSessions, deviceName = deviceName, peerCount = peerCount, compact = false, onToggleReceive = onToggleReceive, onCancelTransfer = onCancelTransfer, onSkipChecksum = onSkipChecksum, modifier = Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@Composable
internal fun SendCard(focusRequester: FocusRequester, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    var focused by remember { mutableStateOf(false) }
    val wave = rememberIdleWave(focused)
    val clickSound = rememberClickSound()
    val content = readableOn(colors.accent)
    val shape = RoundedCornerShape(18.dp)
    val sendLabel = stringResource(R.string.send_title)

    TvFocusFrame(focused = focused, cornerRadius = 18.dp, ringColor = colors.focusRing, modifier = modifier) {
        val activate = { clickSound(); onClick() }
        Surface(
            onClick = activate,
            modifier = Modifier
                .fillMaxWidth().fillMaxHeight().heightIn(min = HeroMinHeight)
                .semantics { contentDescription = sendLabel; role = Role.Button }
                .touchClickable(onClick = activate)
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(shape),
            colors = ClickableSurfaceDefaults.colors(containerColor = colors.accent, focusedContainerColor = colors.accent, pressedContainerColor = colors.accent),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.985f),
        ) {
            Column(modifier = Modifier.fillMaxWidth().fillMaxHeight().heightIn(min = HeroMinHeight).padding(horizontal = 24.dp, vertical = 20.dp), verticalArrangement = Arrangement.Center) {
                AppIcon(kind = AppIconKind.SEND, tint = content, size = 34.dp, modifier = Modifier.graphicsLayer { translationX = wave * 4.dp.toPx(); translationY = -wave * 4.dp.toPx() })
                Spacer(Modifier.height(12.dp))
                Text(text = sendLabel, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text(text = stringResource(R.string.send_select_hint), fontSize = 15.sp, color = content.copy(alpha = 0.9f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun StatusCard(
    status: StatusState,
    activeSessions: List<TransferSession>,
    deviceName: String,
    peerCount: Int,
    compact: Boolean,
    onToggleReceive: () -> Unit,
    onCancelTransfer: (TransferSession) -> Unit,
    onSkipChecksum: (TransferSession) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val context = LocalContext.current
    Surface(
        modifier = modifier.padding(5.dp).fillMaxHeight(),
        shape = RoundedCornerShape(18.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.card),
        border = Border(BorderStroke(1.dp, colors.cardBorder)),
    ) {
        Column(modifier = Modifier.fillMaxWidth().fillMaxHeight().heightIn(min = HeroMinHeight).padding(horizontal = 22.dp, vertical = 16.dp), verticalArrangement = Arrangement.Center) {
            when (status) {
                is StatusState.Busy -> activeSessions.firstOrNull { it.sessionId == status.sessionId }?.let {
                    BusyContent(it, status.extraCount, compact, onCancelTransfer, onSkipChecksum)
                }
                StatusState.NoNetwork -> {
                    StatusLine(text = stringResource(R.string.no_network), on = false)
                    Spacer(Modifier.height(6.dp))
                    BodyText(stringResource(R.string.no_network_hint))
                    Spacer(Modifier.height(14.dp))
                    TvButton(label = stringResource(R.string.open_settings), primary = true, onClick = { NetworkMonitor.openWirelessSettings(context) })
                }
                StatusState.Receiving, StatusState.Off -> {
                    val receiving = status == StatusState.Receiving
                    StatusLine(text = stringResource(if (receiving) R.string.tile_label_active else R.string.tile_label_inactive), on = receiving)
                    Spacer(Modifier.height(6.dp))
                    if (receiving) {
                        Text(text = deviceName, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        BodyText(stringResource(R.string.devices_online, peerCount))
                    } else {
                        BodyText(stringResource(R.string.monitor_offline_desc, deviceName))
                    }
                    Spacer(Modifier.height(14.dp))
                    TvButton(
                        label = stringResource(if (receiving) R.string.monitor_disable else R.string.monitor_enable),
                        primary = !receiving,
                        containerColor = if (receiving) colors.track else Color.Unspecified,
                        contentColor = if (receiving) colors.textPrimary else Color.Unspecified,
                        onClick = onToggleReceive,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusLine(text: String, on: Boolean) {
    val colors = AppTheme.colors
    val color = if (on) colors.success else colors.textSecondary
    Row(verticalAlignment = Alignment.CenterVertically) {
        LiveDot(active = on, color = color)
        Text(text = text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BodyText(text: String) {
    Text(text = text, fontSize = 15.sp, color = AppTheme.colors.textSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BusyContent(
    session: TransferSession,
    extraCount: Int,
    compact: Boolean,
    onCancel: (TransferSession) -> Unit,
    onSkipChecksum: (TransferSession) -> Unit,
) {
    val colors = AppTheme.colors
    val receiving = session.direction == TransferDirection.RECEIVING
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        if (!compact) {
            if (receiving) ReceivingBasketVisual(size = 72.dp) else ScanningVisual(size = 72.dp, active = true)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(if (receiving) R.string.monitor_receiving_from else R.string.monitor_sending_to, session.peerAlias),
                fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (extraCount > 0) BodyText(stringResource(R.string.transfers_running, extraCount + 1))
            Spacer(Modifier.height(10.dp))
            val barProgress = session.transferBarProgress()
            TvProgressBar(progress = barProgress ?: 0f, indeterminate = barProgress == null, stage = session.stage)
            Spacer(Modifier.height(8.dp))
            TransferProgressLine(session, compact = true)
            TransferLiveMetrics(session, compact = true)
            if (session.hasPendingChecksum && session.stage == TransferStage.TRANSFERRING) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.transfer_checksum_checking),
                    fontSize = 11.sp,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else if (receiving && session.checksumSkipped && session.stage == TransferStage.TRANSFERRING) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.transfer_checksum_skipped),
                    fontSize = 11.sp,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TvButton(
                    label = stringResource(R.string.cancel_transfer),
                    compact = true,
                    containerColor = colors.error,
                    onClick = { onCancel(session) },
                )
                if (session.hasPendingChecksum) {
                    TvButton(
                        label = stringResource(R.string.skip_checksum_action),
                        compact = true,
                        containerColor = colors.track,
                        contentColor = colors.textPrimary,
                        onClick = { onSkipChecksum(session) },
                    )
                }
            }
        }
    }
}
