package com.crazylabs.localsendplus.ui.home

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.core.FirebaseEvents
import com.crazylabs.localsendplus.data.model.TransferStatus
import com.crazylabs.localsendplus.service.LocalSendService
import com.crazylabs.localsendplus.ui.components.AnimatedAppear
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.SectionHeader
import com.crazylabs.localsendplus.ui.components.TvButton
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
            if (activeSessions.isEmpty()) {
                item(key = "nearby") {
                    SectionHeader(stringResource(R.string.section_nearby))
                    Spacer(Modifier.height(8.dp))
                    when {
                        !hasNetwork -> OfflineDevicesHint(
                            title = stringResource(R.string.no_network),
                            description = stringResource(R.string.no_network_hint),
                        )
                        peers.isNotEmpty() -> LazyRow(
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
