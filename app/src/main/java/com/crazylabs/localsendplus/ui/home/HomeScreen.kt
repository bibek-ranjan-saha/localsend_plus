package com.crazylabs.localsendplus.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.core.FirebaseEvents
import com.crazylabs.localsendplus.data.model.Peer
import com.crazylabs.localsendplus.data.model.TransferDirection
import com.crazylabs.localsendplus.data.model.TransferSession
import com.crazylabs.localsendplus.data.model.TransferStatus
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.service.LocalSendService
import com.crazylabs.localsendplus.ui.components.AnimatedAppear
import com.crazylabs.localsendplus.ui.components.AppIcon
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.ScanningVisual
import com.crazylabs.localsendplus.ui.components.SectionHeader
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvCard
import com.crazylabs.localsendplus.ui.components.TvFocusFrame
import com.crazylabs.localsendplus.ui.components.TvProgressBar
import com.crazylabs.localsendplus.ui.components.WaitingVisual
import com.crazylabs.localsendplus.ui.components.iconForDeviceType
import com.crazylabs.localsendplus.ui.components.rememberClickSound
import com.crazylabs.localsendplus.ui.components.rememberFocusScale
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.util.NetworkMonitor
import kotlinx.coroutines.flow.first

/**
 * Home, laid out like a TV app rather than a settings page.
 *
 * YouTube/Netflix grammar: a slim nav rail on the left, then one big status
 * banner and horizontal rails on the right. The banner is the *only* place
 * that controls receiving, and it always says what the current state is — on
 * or off, sending to whom, receiving from whom — so the old "which button
 * does what" confusion goes away. Banner states cross-fade into each other
 * instead of swapping abruptly.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavigateToFiles: (startInReceived: Boolean) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToSend: () -> Unit,
    onSendToDevice: (String) -> Unit,
) {
    val context = LocalContext.current
    val simpleUi = AppTheme.simpleUi
    val peers by LocalSendCore.discovery.peers.collectAsState()
    val receiveSessions by LocalSendCore.receive.sessionFlow.collectAsState()
    val sendSessions by LocalSendCore.send.sessionFlow.collectAsState()
    val isReceiving by LocalSendService.runningFlow.collectAsState()
    val deviceName = LocalSendCore.settings.deviceName
    var completedPrompt by remember { mutableStateOf(false) }
    val promptedSessions = remember { mutableSetOf<String>() }
    LaunchedEffect(receiveSessions, sendSessions) {
        val completed = (receiveSessions + sendSessions).firstOrNull {
            it.status == TransferStatus.COMPLETED && it.sessionId !in promptedSessions
        }
        if (completed != null) {
            promptedSessions += completed.sessionId
            completedPrompt = true
        }
    }

    val incoming = receiveSessions.firstOrNull { it.status == TransferStatus.PENDING }
    val activeSessions = (receiveSessions + sendSessions)
        .filter { it.status == TransferStatus.IN_PROGRESS }
        .sortedByDescending { it.startedAt }

    // Re-checked whenever Home regains focus (the user may have toggled Wi-Fi
    // in settings and come back).
    var hasNetwork by remember { mutableStateOf(NetworkMonitor.hasLocalNetwork(context)) }
    val activity = context as? androidx.activity.ComponentActivity
    DisposableEffect(activity) {
        if (activity == null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNetwork = NetworkMonitor.hasLocalNetwork(context)
            }
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }

    val heroState: HeroState = when {
        incoming != null -> HeroState.Incoming(incoming)
        activeSessions.isNotEmpty() -> HeroState.Busy(activeSessions)
        !hasNetwork -> HeroState.NoNetwork()
        isReceiving -> HeroState.Waiting(deviceName)
        else -> HeroState.Off(deviceName)
    }

    // The banner's primary action takes focus the moment Home appears, so the
    // right pane is alive and visibly interactive instead of sitting inert
    // until the first D-pad press. Two hazards to dodge: the banner lives in a
    // lazily-composed slot (the button may not exist on the first frame), and
    // on a cold launch the window is not focused yet — a request then is
    // ignored. So: wait for window focus, then retry across frames.
    val heroFocus = remember { FocusRequester() }
    val windowInfo = LocalWindowInfo.current
    LaunchedEffect(Unit) {
        snapshotFlow { windowInfo.isWindowFocused }.first { it }
        repeat(5) {
            val granted = runCatching { heroFocus.requestFocus() }.getOrDefault(false)
            if (granted) return@LaunchedEffect
            withFrameNanos { }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        @Composable
        fun HomeList(modifier: Modifier) {
        LazyColumn(
            modifier = modifier,
            // Compact sections with tight gaps: the whole pane — banner,
            // transfers, devices and browse — fits a single 1080p screen, so
            // nothing important is ever hidden below the fold.
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ── Status banner: the one and only receiving control ─────────
            item(key = "hero") {
                AnimatedAppear {
                    StatusHero(
                        state = heroState,
                        peerCount = peers.size,
                        primaryFocus = heroFocus,
                        onToggleReceive = {
                            FirebaseEvents.track("feature_used", "feature_name" to "receiving_toggle", "enabled" to !isReceiving)
                            if (isReceiving) LocalSendService.stop(context)
                            else LocalSendService.start(context)
                        },
                        onAccept = { incoming?.let { LocalSendCore.receive.approve(it.sessionId) } },
                        onReject = { incoming?.let { LocalSendCore.receive.reject(it.sessionId) } },
                        onSend = onNavigateToSend,
                    )
                }
            }

            // ── Live transfers, with direction and peer spelled out ───────
            if (activeSessions.isNotEmpty()) {
                item(key = "transfers") {
                    SectionHeader(stringResource(R.string.section_active_transfers))
                    Spacer(Modifier.height(8.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        items(activeSessions, key = { it.sessionId }) { session ->
                            TransferCard(session)
                        }
                    }
                }
            }

            // ── Nearby devices rail ─────────────────────────────────────
            item(key = "nearby") {
                SectionHeader(stringResource(R.string.section_nearby))
                Spacer(Modifier.height(8.dp))
                when {
                    !hasNetwork -> OfflineDevicesHint(
                        title = stringResource(R.string.no_network),
                        description = stringResource(R.string.no_network_hint),
                    )

                    peers.isNotEmpty() -> LazyRow(
                        // Wider gap than a plain list: focused tiles grow a
                        // little, and they must never touch their neighbours.
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        items(peers, key = { it.id }) { peer ->
                            DeviceTile(peer = peer, onClick = { onSendToDevice(peer.id) })
                        }
                    }

                    isReceiving -> SearchingRow()

                    else -> OfflineDevicesHint(
                        title = stringResource(R.string.monitor_no_devices),
                        description = stringResource(R.string.no_devices_hint),
                    )
                }
            }

            // ── Browse rail ─────────────────────────────────────────────
            item(key = "browse") {
                SectionHeader(stringResource(R.string.section_browse))
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    BrowseTile(
                        icon = AppIconKind.RECEIVE,
                        title = stringResource(R.string.file_manager_received),
                        onClick = { onNavigateToFiles(true) },
                    )
                    BrowseTile(
                        icon = AppIconKind.FOLDER,
                        title = stringResource(R.string.file_manager_title),
                        onClick = { onNavigateToFiles(false) },
                    )
                }
            }

            item(key = "tail") { Spacer(Modifier.height(4.dp)) }
        }
        }

        if (maxWidth < 720.dp) {
            Column(modifier = Modifier.fillMaxSize()) {
                CompactHomeNav(
                    onNavigateToSend = onNavigateToSend,
                    onNavigateToFiles = { onNavigateToFiles(false) },
                    onNavigateToSettings = onNavigateToSettings,
                )
                HomeList(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp))
            }
        } else {
            Row(modifier = Modifier.fillMaxSize()) {
                NavRail(
                    deviceName = deviceName,
                    isReceiving = isReceiving,
                    onNavigateToSend = onNavigateToSend,
                    onNavigateToFiles = { onNavigateToFiles(false) },
                    onNavigateToSettings = onNavigateToSettings,
                )
                HomeList(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 32.dp, vertical = 16.dp))
            }
        }
    }
    if (completedPrompt) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { completedPrompt = false }) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                colors = SurfaceDefaults.colors(containerColor = AppTheme.colors.card),
            ) {
                Column(Modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(stringResource(R.string.transfer_feedback_title), fontSize = 21.sp,
                        fontWeight = FontWeight.Bold, color = AppTheme.colors.textPrimary)
                    Text(stringResource(R.string.transfer_feedback_message), fontSize = 15.sp,
                        color = AppTheme.colors.textSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TvButton(label = stringResource(R.string.feedback_share_app), onClick = {
                            completedPrompt = false
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "LocalSend Plus — send files between devices on your local network. https://play.google.com/store/apps/details?id=${context.packageName}")
                            }
                            runCatching { context.startActivity(Intent.createChooser(send, context.getString(R.string.feedback_share_app))) }
                        })
                        TvButton(label = stringResource(R.string.feedback_send), onClick = {
                            completedPrompt = false
                            val mail = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
                                .putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.feedback_subject))
                            runCatching { context.startActivity(Intent.createChooser(mail, context.getString(R.string.feedback_send))) }
                        })
                        TvButton(label = stringResource(R.string.feedback_later), onClick = { completedPrompt = false })
                    }
                }
            }
        }
    }
}

/** What the status banner can say. Exactly one renders at a time. */
private sealed interface HeroState {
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
private fun StatusHero(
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
private fun RowScope.HeroIncoming(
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
private fun RowScope.HeroBusy(session: TransferSession, extraCount: Int) {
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
        Spacer(Modifier.height(10.dp))
        TvProgressBar(progress = session.progressPercent / 100f)
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(
                R.string.progress_label,
                formatBytes(session.transferredBytes),
                formatBytes(session.totalBytes),
            ) + " · ${session.progressPercent}%",
            fontSize = 14.sp,
            color = colors.textSecondary,
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun RowScope.HeroIdle(
    on: Boolean,
    deviceName: String,
    peerCount: Int,
    primaryFocus: FocusRequester,
    toggleLabel: String,
    onToggle: () -> Unit,
    onSend: () -> Unit,
) {
    val colors = AppTheme.colors
    PulseDot(active = on, modifier = Modifier.size(76.dp))
    Column(modifier = Modifier.weight(1f)) {
        Text(
            text = if (on) {
                stringResource(R.string.tile_label_active)
            } else {
                stringResource(R.string.tile_label_inactive)
            },
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (on) {
                stringResource(R.string.monitor_waiting_sender_desc, deviceName)
            } else {
                stringResource(R.string.monitor_offline_desc, deviceName)
            },
            fontSize = 14.sp,
            color = colors.textSecondary,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.devices_online, peerCount),
            fontSize = 13.sp,
            color = if (peerCount > 0) colors.success else colors.textMuted,
            maxLines = 1,
        )
    }
    // The buttons must own an exact width: `fillWidth` buttons otherwise eat
    // every pixel of the row, squeezing the text column to zero width — the
    // text then wraps one character per line and stretches the banner to the
    // height of the screen. Fixed column, fixed problem.
    Column(
        modifier = Modifier.width(196.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TvButton(
            label = toggleLabel,
            modifier = Modifier.focusRequester(primaryFocus),
            primary = !on,
            fillWidth = true,
            onClick = onToggle,
        )
        TvButton(
            label = stringResource(R.string.send_title),
            containerColor = colors.card,
            fillWidth = true,
            onClick = onSend,
        )
    }
}

/**
 * No Wi-Fi or Ethernet: sending and receiving are both impossible (everything
 * is LAN, there is no cloud fallback), so the banner says so outright and
 * offers the wireless settings instead of leaving an empty device list.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun RowScope.HeroNoNetwork(primaryFocus: FocusRequester) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    WaitingVisual(icon = AppIconKind.LINK, size = 88.dp, searching = false)
    Column(modifier = Modifier.weight(1f)) {
        Text(
            text = stringResource(R.string.no_network),
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            color = colors.textPrimary,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.no_network_hint),
            fontSize = 14.sp,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(12.dp))
        TvButton(
            label = stringResource(R.string.open_settings),
            modifier = Modifier.focusRequester(primaryFocus),
            primary = true,
            fillWidth = true,
            onClick = { NetworkMonitor.openWirelessSettings(context) },
        )
    }
}

/**
 * The state beacon: a solid core wrapped in sonar rings that keep expanding
 * outwards while receiving is on. It speaks the same accent-coloured language
 * as the waiting visuals — three rings on the same 2.6s cycle, a soft bloom
 * breathing underneath — so the banner belongs to the family instead of being
 * a fixed-coloured one-off.
 *
 * When receiving is off the rings stop and the core simply dims: readable from
 * across the room without reading a word.
 */
@Composable
private fun PulseDot(active: Boolean, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors

    // Simple UI mode: the rings and bloom hold one still frame instead of
    // looping — the beacon still reads at a glance, with zero per-frame cost.
    val simple = AppTheme.simpleUi
    val phase: Float
    val breathe: Float
    if (simple) {
        phase = 0.35f
        breathe = 0.5f
    } else {
        val transition = rememberInfiniteTransition(label = "pulse")

        // One linear phase drives all three rings; each ring reads it a third of a
        // cycle apart, so a new ring leaves as the previous one fades.
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "pulsePhase",
        )
        phase = p
        val b by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "pulseBreathe",
        )
        breathe = b
    }

    val accent = colors.accent
    val core = if (active) accent else colors.textMuted
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (active) {
            // Ambient bloom — the same soft radial wash the other visuals use.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val s = 0.80f + breathe * 0.20f
                        scaleX = s
                        scaleY = s
                        alpha = 0.45f + breathe * 0.30f
                    }
                    .background(
                        Brush.radialGradient(
                            listOf(accent.copy(alpha = 0.30f), accent.copy(alpha = 0f)),
                        ),
                        CircleShape,
                    ),
            )
            // Three staggered sonar rings.
            listOf(0f, 1f / 3f, 2f / 3f).forEach { offset ->
                val t = (phase + offset) % 1f
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val s = 0.38f + t * 0.62f
                            scaleX = s
                            scaleY = s
                            alpha = (1f - t) * 0.55f
                        }
                        .border(2.dp, accent, CircleShape),
                )
            }
        }
        // The core bead: lit from above and ringed like the waiting disc, so
        // "on" still reads as a small physical object, not a flat dot.
        Box(
            modifier = Modifier
                .size(32.dp)
                .graphicsLayer { alpha = if (active) 1f else 0.5f }
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(lerp(core, Color.White, if (active) 0.32f else 0.12f), core),
                    ),
                )
                .border(
                    width = 1.dp,
                    color = core.copy(alpha = 0.55f),
                    shape = CircleShape,
                ),
        )
    }
}

@Composable
private fun CompactHomeNav(
    onNavigateToSend: () -> Unit,
    onNavigateToFiles: () -> Unit,
    onNavigateToSettings: () -> Unit,
) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TvButton(label = stringResource(R.string.nav_home), compact = true, primary = true, onClick = {})
        TvButton(label = stringResource(R.string.send_title), compact = true, onClick = onNavigateToSend)
        TvButton(label = stringResource(R.string.file_manager_title), compact = true, onClick = onNavigateToFiles)
        TvButton(label = stringResource(R.string.settings_title), compact = true, onClick = onNavigateToSettings)
    }
}

/** Slim nav rail: logo, where you are, where you can go, and the live state. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun NavRail(
    deviceName: String,
    isReceiving: Boolean,
    onNavigateToSend: () -> Unit,
    onNavigateToFiles: () -> Unit,
    onNavigateToSettings: () -> Unit,
) {
    val colors = AppTheme.colors
    Column(
        modifier = Modifier
            .width(280.dp)
            .fillMaxHeight()
            .background(colors.surface)
            .padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(
                painter = painterResource(R.drawable.ic_app_logo),
                contentDescription = null,
                modifier = Modifier.size(30.dp),
            )
            Text(
                text = stringResource(R.string.app_name),
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                color = colors.textPrimary,
            )
        }

        Spacer(Modifier.height(20.dp))

        RailItem(
            icon = AppIconKind.TV,
            label = stringResource(R.string.nav_home),
            selected = true,
            onClick = {},
        )
        RailItem(
            icon = AppIconKind.SEND,
            label = stringResource(R.string.send_title),
            selected = false,
            onClick = onNavigateToSend,
        )
        RailItem(
            icon = AppIconKind.FOLDER,
            label = stringResource(R.string.file_manager_title),
            selected = false,
            onClick = onNavigateToFiles,
        )
        RailItem(
            icon = AppIconKind.SLIDERS,
            label = stringResource(R.string.settings_title),
            selected = false,
            onClick = onNavigateToSettings,
        )

        Spacer(Modifier.weight(1f))

        // Live state, display-only: the banner owns the control.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(
                        if (isReceiving) colors.success else colors.textMuted,
                        CircleShape,
                    ),
            )
            Text(
                text = deviceName,
                fontSize = 13.sp,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = if (isReceiving) {
                stringResource(R.string.ready_to_receive)
            } else {
                stringResource(R.string.tile_label_inactive)
            },
            fontSize = 12.sp,
            color = colors.textMuted,
        )
    }
}

/** Rail entry. Home is marked selected; the rail never toggles anything. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun RailItem(
    icon: AppIconKind,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = AppTheme.colors
    var focused by remember { mutableStateOf(false) }
    val clickSound = rememberClickSound()

    // Tabs use the exact same focus motion as every other control — same
    // growth, same spring — with the shared ring marking the spot. No shadows:
    // on cheap TV GPUs a coloured glow renders as a grey smear.
    val scale = rememberFocusScale(focused)
    val tint by animateColorAsState(
        targetValue = when {
            selected && focused -> colors.accent.copy(alpha = 0.30f)
            selected -> colors.accent.copy(alpha = 0.20f)
            focused -> colors.accent.copy(alpha = 0.14f)
            else -> Color.Transparent
        },
        animationSpec = if (AppTheme.simpleUi) snap() else tween(140, easing = FastOutSlowInEasing),
        label = "railTint",
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected || focused) colors.accent else colors.textSecondary,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(140, easing = FastOutSlowInEasing),
        label = "railIcon",
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected || focused) colors.textPrimary else colors.textSecondary,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(140, easing = FastOutSlowInEasing),
        label = "railLabel",
    )

    TvFocusFrame(
        focused = focused,
        cornerRadius = 12.dp,
        ringColor = colors.accent,
        modifier = Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
    ) {
        Surface(
            onClick = {
                clickSound()
                onClick()
            },
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = tint,
                focusedContainerColor = tint,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.97f),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                AppIcon(kind = icon, tint = iconTint, size = 22.dp)
                Text(
                    text = label,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** One device on the rail: glyph, name, address — short so rails stay compact. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun DeviceTile(peer: Peer, onClick: () -> Unit) {
    val colors = AppTheme.colors
    TvCard(onClick = onClick, modifier = Modifier.width(240.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppIcon(
                kind = iconForDeviceType(peer.info.deviceType),
                tint = colors.accent,
                size = 30.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = peer.info.alias,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${peer.info.deviceModel ?: peer.info.deviceType} · ${peer.ip}",
                    fontSize = 11.sp,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** One live transfer: direction, peer, progress, bytes — a rail card. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TransferCard(session: TransferSession) {
    val colors = AppTheme.colors
    val receiving = session.direction == TransferDirection.RECEIVING
    Surface(
        modifier = Modifier.width(330.dp),
        shape = RoundedCornerShape(14.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.card),
        border = Border(BorderStroke(1.dp, colors.cardBorder)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppIcon(
                    kind = if (receiving) AppIconKind.RECEIVE else AppIconKind.SEND,
                    tint = colors.accent,
                    size = 26.dp,
                )
                Text(
                    text = if (receiving) {
                        stringResource(R.string.monitor_receiving_from, session.peerAlias)
                    } else {
                        stringResource(R.string.monitor_sending_to, session.peerAlias)
                    },
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(10.dp))
            TvProgressBar(progress = session.progressPercent / 100f)
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(
                    R.string.progress_label,
                    formatBytes(session.transferredBytes),
                    formatBytes(session.totalBytes),
                ) + " · ${session.progressPercent}%",
                fontSize = 13.sp,
                color = colors.textMuted,
            )
        }
    }
}

/** Live discovery indicator shown while the device rail is still empty. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun SearchingRow() {
    val colors = AppTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.card),
        border = Border(BorderStroke(1.dp, colors.cardBorder)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            ScanningVisual(size = 104.dp)
            Column {
                Text(
                    text = stringResource(R.string.monitor_searching),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.monitor_searching_desc),
                    fontSize = 13.sp,
                    color = colors.textMuted,
                )
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun OfflineDevicesHint(title: String, description: String) {
    val colors = AppTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.card),
        border = Border(BorderStroke(1.dp, colors.cardBorder)),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = description,
                fontSize = 13.sp,
                color = colors.textMuted,
            )
        }
    }
}

/** A big browse tile: icon, title, and room to grow (counts, previews). */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun RowScope.BrowseTile(
    icon: AppIconKind,
    title: String,
    onClick: () -> Unit,
) {
    val colors = AppTheme.colors
    TvCard(onClick = onClick, modifier = Modifier.weight(1f)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AppIcon(kind = icon, tint = colors.accent, size = 28.dp)
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
