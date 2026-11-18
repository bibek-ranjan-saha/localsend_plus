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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.TransferDirection
import com.crazylabs.localsendplus.data.model.TransferSession
import com.crazylabs.localsendplus.data.model.formatBytes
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
import com.crazylabs.localsendplus.ui.components.WaitingVisual
import com.crazylabs.localsendplus.ui.components.readableOn
import com.crazylabs.localsendplus.ui.components.rememberClickSound
import com.crazylabs.localsendplus.ui.components.rememberFocusScale
import com.crazylabs.localsendplus.ui.components.rememberIdleWave
import com.crazylabs.localsendplus.ui.components.transferBarProgress
import com.crazylabs.localsendplus.ui.components.touchClickable
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.MotionTokens
import com.crazylabs.localsendplus.util.NetworkMonitor

/**
 * The top row of Home. Normally Send beside the receiving status; an incoming
 * request takes over the whole row so it cannot be missed. The two layouts
 * cross-fade into each other.
 */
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
    onSend: () -> Unit,
    onToggleReceive: () -> Unit,
    onAccept: () -> Unit,
    onReject: () -> Unit,
) {
    val simpleUi = AppTheme.simpleUi
    AnimatedContent(
        targetState = incoming,
        contentKey = { it?.sessionId ?: "normal" },
        transitionSpec = {
            if (simpleUi) {
                EnterTransition.None togetherWith ExitTransition.None
            } else {
                (slideInVertically(tween(MotionTokens.ComponentEnterMs, easing = FastOutSlowInEasing)) { it / 10 } +
                    fadeIn(tween(MotionTokens.ComponentEnterMs))) togetherWith
                    (slideOutVertically(tween(MotionTokens.ComponentExitMs, easing = FastOutSlowInEasing)) { -it / 10 } +
                        fadeOut(tween(MotionTokens.ComponentExitMs)))
            }
        },
        label = "homeTopRow",
    ) { request ->
        if (request != null) {
            IncomingCard(
                session = request,
                compact = compact,
                acceptFocus = acceptFocus,
                onAccept = onAccept,
                onReject = onReject,
            )
        } else if (compact) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SendCard(focusRequester = sendFocus, onClick = onSend, modifier = Modifier.fillMaxWidth())
                StatusCard(
                    status = status,
                    activeSessions = activeSessions,
                    deviceName = deviceName,
                    peerCount = peerCount,
                    compact = true,
                    onToggleReceive = onToggleReceive,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            // Measure the row to its tallest child and let both cards fill that
            // height. The Send card and the receiving card are a pair; a 2dp
            // mismatch between them reads as a broken layout.
            Row(
                modifier = Modifier.height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SendCard(
                    focusRequester = sendFocus,
                    onClick = onSend,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                StatusCard(
                    status = status,
                    activeSessions = activeSessions,
                    deviceName = deviceName,
                    peerCount = peerCount,
                    compact = false,
                    onToggleReceive = onToggleReceive,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

/** The main action. Accent-filled; its icon drifts gently while focused. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun SendCard(
    focusRequester: FocusRequester,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    var focused by remember { mutableStateOf(false) }
    val scale = rememberFocusScale(focused)
    val wave = rememberIdleWave(focused)
    val clickSound = rememberClickSound()
    val content = readableOn(colors.accent)
    val shape = RoundedCornerShape(18.dp)

    TvFocusFrame(
        focused = focused,
        cornerRadius = 18.dp,
        ringColor = colors.focusRing,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
    ) {
        val activate = {
            clickSound()
            onClick()
        }
        Surface(
            onClick = activate,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .heightIn(min = HeroMinHeight)
                .touchClickable(onClick = activate)
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(shape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = colors.accent,
                focusedContainerColor = colors.accent,
                pressedContainerColor = colors.accent,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.985f),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .heightIn(min = HeroMinHeight)
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                AppIcon(
                    kind = AppIconKind.SEND,
                    tint = content,
                    size = 34.dp,
                    modifier = Modifier.graphicsLayer {
                        translationX = wave * 4.dp.toPx()
                        translationY = -wave * 4.dp.toPx()
                    },
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.send_title),
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.send_select_hint),
                    fontSize = 15.sp,
                    color = content.copy(alpha = 0.9f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Receiving status with the one control that changes it. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun StatusCard(
    status: StatusState,
    activeSessions: List<TransferSession>,
    deviceName: String,
    peerCount: Int,
    compact: Boolean,
    onToggleReceive: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val context = LocalContext.current
    // The card's own padding matches the ring inset of the Send card beside
    // it, so the two cards line up after the Send card's focus frame.
    Surface(
        modifier = modifier.padding(5.dp).fillMaxHeight(),
        shape = RoundedCornerShape(18.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.card),
        border = Border(BorderStroke(1.dp, colors.cardBorder)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .heightIn(min = HeroMinHeight)
                .padding(horizontal = 22.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            when (status) {
                is StatusState.Busy -> {
                    val session = activeSessions.firstOrNull { it.sessionId == status.sessionId }
                    if (session != null) BusyContent(session, status.extraCount, compact)
                }

                StatusState.NoNetwork -> {
                    StatusLine(text = stringResource(R.string.no_network), on = false)
                    Spacer(Modifier.height(6.dp))
                    BodyText(stringResource(R.string.no_network_hint))
                    Spacer(Modifier.height(14.dp))
                    TvButton(
                        label = stringResource(R.string.open_settings),
                        primary = true,
                        onClick = { NetworkMonitor.openWirelessSettings(context) },
                    )
                }

                // Both states share one branch on purpose. Toggling receiving
                // used to swap the button between two separate composables,
                // which dropped focus to the top of the screen. Keeping the
                // same button node alive and only swapping its label/colours
                // leaves the remote exactly where the user pressed OK.
                StatusState.Receiving, StatusState.Off -> {
                    val receiving = status == StatusState.Receiving
                    StatusLine(
                        text = stringResource(
                            if (receiving) R.string.tile_label_active else R.string.tile_label_inactive,
                        ),
                        on = receiving,
                    )
                    Spacer(Modifier.height(6.dp))
                    if (receiving) {
                        DeviceNameText(deviceName)
                        BodyText(stringResource(R.string.devices_online, peerCount))
                    } else {
                        BodyText(stringResource(R.string.monitor_offline_desc, deviceName))
                    }
                    Spacer(Modifier.height(14.dp))
                    TvButton(
                        label = stringResource(
                            if (receiving) R.string.monitor_disable else R.string.monitor_enable,
                        ),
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

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun StatusLine(text: String, on: Boolean) {
    val colors = AppTheme.colors
    val color = if (on) colors.success else colors.textSecondary
    Row(verticalAlignment = Alignment.CenterVertically) {
        LiveDot(active = on, color = color)
        Text(
            text = text,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun DeviceNameText(name: String) {
    Text(
        text = name,
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        color = AppTheme.colors.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun BodyText(text: String) {
    Text(
        text = text,
        fontSize = 15.sp,
        color = AppTheme.colors.textSecondary,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
    )
}

/** A transfer in progress: who, how far, how fast. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun BusyContent(session: TransferSession, extraCount: Int, compact: Boolean) {
    val colors = AppTheme.colors
    val receiving = session.direction == TransferDirection.RECEIVING
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (!compact) {
            if (receiving) {
                ReceivingBasketVisual(size = 72.dp)
            } else {
                ScanningVisual(size = 72.dp, active = true)
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (receiving) {
                    stringResource(R.string.monitor_receiving_from, session.peerAlias)
                } else {
                    stringResource(R.string.monitor_sending_to, session.peerAlias)
                },
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (extraCount > 0) {
                BodyText(stringResource(R.string.transfers_running, extraCount + 1))
            }
            Spacer(Modifier.height(10.dp))
            val barProgress = session.transferBarProgress()
            TvProgressBar(
                progress = barProgress ?: 0f,
                indeterminate = barProgress == null,
                stage = session.stage,
            )
            Spacer(Modifier.height(8.dp))
            TransferProgressLine(session, compact = true)
            TransferLiveMetrics(session, compact = true)
        }
    }
}

/** Someone wants to send files: who, what, and Accept/Reject in reach. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun IncomingCard(
    session: TransferSession,
    compact: Boolean,
    acceptFocus: FocusRequester,
    onAccept: () -> Unit,
    onReject: () -> Unit,
) {
    val colors = AppTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.card),
        border = Border(BorderStroke(2.dp, colors.accent)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 18.dp else 32.dp, vertical = if (compact) 18.dp else 26.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.incoming_transfer),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.accentSecondary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = session.peerAlias,
                    fontSize = if (compact) 24.sp else 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = pluralStringResource(R.plurals.file_count_plural, session.fileCount, session.fileCount) +
                        " · " + stringResource(R.string.total_size, formatBytes(session.totalBytes)),
                    fontSize = 17.sp,
                    color = colors.textSecondary,
                )
                // A short preview of what is coming, so the decision is informed.
                val names = session.files.values.take(3)
                if (names.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    names.forEach { file ->
                        Text(
                            text = file.fileName,
                            fontSize = 15.sp,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TvButton(
                        label = stringResource(R.string.accept),
                        modifier = Modifier.focusRequester(acceptFocus),
                        primary = true,
                        onClick = onAccept,
                    )
                    TvButton(
                        label = stringResource(R.string.reject),
                        containerColor = colors.track,
                        contentColor = colors.textPrimary,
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
