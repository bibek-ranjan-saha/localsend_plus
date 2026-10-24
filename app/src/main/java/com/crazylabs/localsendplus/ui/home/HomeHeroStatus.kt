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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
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
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvProgressBar
import com.crazylabs.localsendplus.ui.components.WaitingVisual
import com.crazylabs.localsendplus.ui.theme.AppTheme
import kotlinx.coroutines.flow.first

/** What the status banner can say. Exactly one renders at a time. */
internal sealed interface HeroState {
    data class Incoming(val session: TransferSession) : HeroState
    data class Busy(val sessions: List<TransferSession>) : HeroState
    data class NoNetwork(val dummy: Boolean = true) : HeroState
    data class Waiting(val deviceName: String) : HeroState
    data class Off(val deviceName: String) : HeroState
}

/**
 * The banner. One control, one state, always labelled:
 * - incoming → who wants to send what, with Accept/Reject;
 * - busy → direction + peer + progress of the newest transfer;
 * - waiting → pulsing dot, "on", and the name senders must pick;
 * - off → grey dot, "off", and the single button that turns it on.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun StatusHero(
    state: HeroState,
    peerCount: Int,
    primaryFocus: FocusRequester,
    onToggleReceive: () -> Unit,
    onAccept: () -> Unit,
    onReject: () -> Unit,
    onSend: () -> Unit,
) {
    val simpleUi = AppTheme.simpleUi
    val colors = AppTheme.colors
    val heroShape = RoundedCornerShape(22.dp)
    val start = colors.accent.copy(alpha = if (colors.isLight) 0.22f else 0.30f)
    val end = colors.accentGlow.copy(alpha = if (colors.isLight) 0.12f else 0.22f)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, colors.cardBorder, heroShape),
        shape = heroShape,
        colors = SurfaceDefaults.colors(containerColor = Color.Transparent),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                // The gradient must be clipped to the same shape, or its
                // square corners poke out past the rounded banner.
                .clip(heroShape)
                .background(Brush.horizontalGradient(listOf(start, end))),
        ) {
            AnimatedContent(
                targetState = state,
                transitionSpec = {
                    if (simpleUi) {
                        EnterTransition.None togetherWith ExitTransition.None
                    } else {
                    (slideInVertically(tween(210, easing = FastOutSlowInEasing)) { it / 12 } +
                        fadeIn(tween(170))) togetherWith
                        (slideOutVertically(tween(190, easing = FastOutSlowInEasing)) { -it / 16 } +
                            fadeOut(tween(140)))
                    }
                },
                label = "hero",
            ) { hero ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    when (hero) {
                        is HeroState.Incoming -> HeroIncoming(
                            session = hero.session,
                            primaryFocus = primaryFocus,
                            onAccept = onAccept,
                            onReject = onReject,
                        )

                        is HeroState.Busy -> HeroBusy(
                            session = hero.sessions.first(),
                            extraCount = hero.sessions.size - 1,
                        )

                        is HeroState.NoNetwork -> HeroNoNetwork(primaryFocus = primaryFocus)

                        is HeroState.Waiting -> HeroIdle(
                            on = true,
                            deviceName = hero.deviceName,
                            peerCount = peerCount,
                            primaryFocus = primaryFocus,
                            toggleLabel = stringResource(R.string.monitor_disable),
                            onToggle = onToggleReceive,
                            onSend = onSend,
                        )

                        is HeroState.Off -> HeroIdle(
                            on = false,
                            deviceName = hero.deviceName,
                            peerCount = peerCount,
                            primaryFocus = primaryFocus,
                            toggleLabel = stringResource(R.string.monitor_enable),
                            onToggle = onToggleReceive,
                            onSend = onSend,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun RowScope.HeroIncoming(
    session: TransferSession,
    primaryFocus: FocusRequester,
    onAccept: () -> Unit,
    onReject: () -> Unit,
) {
    val colors = AppTheme.colors
    WaitingVisual(icon = AppIconKind.RECEIVE, size = 88.dp, searching = true)
    Column(modifier = Modifier.weight(1f)) {
        Text(
            text = stringResource(R.string.monitor_incoming_title, session.peerAlias),
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = pluralStringResource(R.plurals.file_count_plural, session.fileCount, session.fileCount) +
                " · " + stringResource(R.string.total_size, formatBytes(session.totalBytes)),
            fontSize = 14.sp,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TvButton(
                label = stringResource(R.string.accept),
                modifier = Modifier.focusRequester(primaryFocus),
                primary = true,
                onClick = onAccept,
            )
            TvButton(
                label = stringResource(R.string.reject),
                containerColor = colors.error,
                onClick = onReject,
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun RowScope.HeroBusy(session: TransferSession, extraCount: Int) {
    val colors = AppTheme.colors
    val receiving = session.direction == TransferDirection.RECEIVING
    WaitingVisual(
        icon = if (receiving) AppIconKind.RECEIVE else AppIconKind.SEND,
        size = 108.dp,
        searching = true,
    )
    Column(modifier = Modifier.weight(1f)) {
        Text(
            text = if (receiving) {
                stringResource(R.string.monitor_receiving_from, session.peerAlias)
            } else {
                stringResource(R.string.monitor_sending_to, session.peerAlias)
            },
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (extraCount > 0) {
            Text(
                text = stringResource(R.string.transfers_running, extraCount + 1),
                fontSize = 13.sp,
                color = colors.textSecondary,
            )
        }
        val currentFile = session.files.values.firstOrNull { it.status == TransferStatus.IN_PROGRESS }
            ?: session.files.values.firstOrNull()
        Text(
            text = pluralStringResource(R.plurals.file_count_plural, session.fileCount, session.fileCount) +
                (currentFile?.let { " · ${it.fileName}" } ?: ""),
            fontSize = 13.sp,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(10.dp))
        TvProgressBar(progress = session.progressPercent / 100f)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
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
            Text("${session.progressPercent}%", fontSize = 15.sp, fontWeight = FontWeight.Bold,
                color = colors.accent)
        }
    }
}
