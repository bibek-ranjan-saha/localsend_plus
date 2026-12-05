package com.crazylabs.localsendplus.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import com.crazylabs.localsendplus.core.FirebaseEvents
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.data.model.Peer
import com.crazylabs.localsendplus.data.model.TransferDirection
import com.crazylabs.localsendplus.data.model.TransferSession
import com.crazylabs.localsendplus.data.model.TransferStatus
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.service.LocalSendService
import com.crazylabs.localsendplus.ui.components.AppIcon
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.LiveDot
import com.crazylabs.localsendplus.ui.components.ReceivingBasketVisual
import com.crazylabs.localsendplus.ui.components.ScanningVisual
import com.crazylabs.localsendplus.ui.components.SectionHeader
import com.crazylabs.localsendplus.ui.components.StaggeredAppear
import com.crazylabs.localsendplus.ui.components.TransferLiveMetrics
import com.crazylabs.localsendplus.ui.components.TransferProgressLine
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvCard
import com.crazylabs.localsendplus.ui.components.TvFocusFrame
import com.crazylabs.localsendplus.ui.components.TvProgressBar
import com.crazylabs.localsendplus.ui.components.WaitingVisual
import com.crazylabs.localsendplus.ui.components.WindowClass
import com.crazylabs.localsendplus.ui.components.iconForDeviceType
import com.crazylabs.localsendplus.ui.components.readableOn
import com.crazylabs.localsendplus.ui.components.rememberClickSound
import com.crazylabs.localsendplus.ui.components.rememberFocusScale
import com.crazylabs.localsendplus.ui.components.rememberIdleWave
import com.crazylabs.localsendplus.ui.components.screenInsetsFor
import com.crazylabs.localsendplus.ui.components.transferBarProgress
import com.crazylabs.localsendplus.ui.components.windowClassFor
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.MotionTokens
import com.crazylabs.localsendplus.util.NetworkMonitor
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Home: one clear main action, the receiving status beside it, then what is
 * nearby and what arrived recently.
 *
 * - TVs and tablets get a slim top bar (Home, Files, Settings) so the content
 *   uses the full width; phones get a bottom bar instead.
 * - The remote lands on **Send files** first. An incoming request replaces
 *   the top row and takes focus on Accept, so it is never missed.
 * - Margins keep everything inside the TV's title-safe area.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun HomeScreen(
    onNavigateToFiles: (startInReceived: Boolean) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToSend: () -> Unit,
    onSendToDevice: (String) -> Unit,
    onConnectWithCode: () -> Unit = {},
) {
    val context = LocalContext.current
    val peers by LocalSendCore.discovery.peers.collectAsState()
    val receiveSessions by LocalSendCore.receive.sessionFlow.collectAsState()
    val sendSessions by LocalSendCore.send.sessionFlow.collectAsState()
    val isReceiving by LocalSendService.runningFlow.collectAsState()
    val deviceName = LocalSendCore.settings.deviceName

    val incoming = receiveSessions.firstOrNull { it.status == TransferStatus.PENDING }
    val activeSessions = (receiveSessions + sendSessions)
        .filter { it.status == TransferStatus.IN_PROGRESS }
        .sortedByDescending { it.startedAt }
    val completedReceives = receiveSessions.count { it.status == TransferStatus.COMPLETED }

    val scope = rememberCoroutineScope()

    // Network state is re-checked whenever Home comes back (the user may have
    // fixed Wi-Fi in system settings). Assume a network briefly so the status
    // card does not flash "offline" while the check runs.
    var hasNetwork by remember { mutableStateOf(true) }
    fun refreshNetwork() {
        scope.launch {
            hasNetwork = withContext(Dispatchers.IO) { NetworkMonitor.hasLocalNetwork(context) }
        }
    }

    // The newest finished files in the receive folder.
    var recentFiles by remember { mutableStateOf<List<RecentFile>>(emptyList()) }
    fun refreshRecent() {
        scope.launch {
            recentFiles = withContext(Dispatchers.IO) {
                loadRecentFiles(LocalSendCore.settings.saveDirectory, limit = 4)
            }
        }
    }

    LaunchedEffect(Unit) { refreshNetwork() }
    LaunchedEffect(completedReceives) { refreshRecent() }
    val activity = context as? androidx.activity.ComponentActivity
    DisposableEffect(activity) {
        if (activity == null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshNetwork()
                refreshRecent()
            }
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }

    var scanning by remember { mutableStateOf(false) }
    fun scan() {
        if (scanning) return
        scope.launch {
            scanning = true
            val success = runCatching { LocalSendCore.discovery.scanSubnet() }.isSuccess
            FirebaseEvents.track("device_scan_finished", "success" to success)
            scanning = false
        }
    }

    val status: StatusState = when {
        activeSessions.isNotEmpty() -> StatusState.Busy(
            sessionId = activeSessions.first().sessionId,
            extraCount = activeSessions.size - 1,
        )
        !hasNetwork -> StatusState.NoNetwork
        isReceiving -> StatusState.Receiving
        else -> StatusState.Off
    }

    // Focus lands on Send as soon as Home is shown. The window may not be
    // focused yet on a cold launch, and the card is in a lazy list, so wait
    // for window focus and retry for a few frames.
    val sendFocus = remember { FocusRequester() }
    val acceptFocus = remember { FocusRequester() }
    val windowInfo = LocalWindowInfo.current
    LaunchedEffect(incoming?.sessionId) {
        snapshotFlow { windowInfo.isWindowFocused }.first { it }
        val target = if (incoming != null) acceptFocus else sendFocus
        repeat(6) {
            if (runCatching { target.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            withFrameNanos { }
        }
    }

    val onToggleReceive: () -> Unit = {
        FirebaseEvents.track("feature_used", "feature_name" to "receiving_toggle", "enabled" to !isReceiving)
        if (isReceiving) LocalSendService.stop(context) else LocalSendService.start(context)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val windowClass = windowClassFor(maxWidth)
        val compact = windowClass == WindowClass.COMPACT
        val insets = screenInsetsFor(maxWidth)

        Column(modifier = Modifier.fillMaxSize()) {
            if (!compact) {
                HomeTopBar(
                    deviceName = deviceName,
                    isReceiving = isReceiving,
                    onFiles = { onNavigateToFiles(false) },
                    onSettings = onNavigateToSettings,
                    modifier = Modifier.padding(
                        start = insets.horizontal,
                        end = insets.horizontal,
                        top = insets.vertical,
                    ),
                )
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = insets.horizontal,
                    end = insets.horizontal,
                    top = if (compact) insets.vertical else 10.dp,
                    bottom = insets.vertical,
                ),
                verticalArrangement = Arrangement.spacedBy(if (compact) 16.dp else 14.dp),
            ) {
                if (compact) {
                    item(key = "brand") { Brand() }
                }

                item(key = "top") {
                    StaggeredAppear(index = 0) {
                        TopRow(
                            incoming = incoming,
                            status = status,
                            activeSessions = activeSessions,
                            compact = compact,
                            deviceName = deviceName,
                            peerCount = peers.size,
                            sendFocus = sendFocus,
                            acceptFocus = acceptFocus,
                            onSend = onNavigateToSend,
                            onToggleReceive = onToggleReceive,
                            onAccept = { incoming?.let { LocalSendCore.receive.approve(it.sessionId) } },
                            onReject = { incoming?.let { LocalSendCore.receive.reject(it.sessionId) } },
                        )
                    }
                }

                // Keep the screen about the transfer while one is running.
                if (activeSessions.isEmpty() && incoming == null) {
                    item(key = "nearby") {
                        StaggeredAppear(index = 1) {
                            NearbyDevices(
                                peers = peers,
                                hasNetwork = hasNetwork,
                                scanning = scanning,
                                compact = compact,
                                onScan = ::scan,
                                onPick = { onSendToDevice(it.id) },
                            )
                        }
                    }
                    item(key = "code") {
                        StaggeredAppear(index = 2) {
                            ConnectCodeCard(onClick = onConnectWithCode)
                        }
                    }
                }

                if (recentFiles.isNotEmpty()) {
                    item(key = "recent") {
                        StaggeredAppear(index = 2) {
                            RecentlyReceived(
                                files = recentFiles,
                                compact = compact,
                                onOpenReceived = { onNavigateToFiles(true) },
                            )
                        }
                    }
                }
            }

            if (compact) {
                BottomNavBar(
                    onFiles = { onNavigateToFiles(false) },
                    onSettings = onNavigateToSettings,
                )
            }
        }
    }
}

/** What the receiving status card shows. */
internal sealed interface StatusState {
    data class Busy(val sessionId: String, val extraCount: Int) : StatusState
    data object NoNetwork : StatusState
    data object Receiving : StatusState
    data object Off : StatusState
}

internal val HeroMinHeight: Dp = 144.dp

// ── Navigation ───────────────────────────────────────────────────────────────

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun Brand(modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Image(
            painter = painterResource(R.drawable.ic_app_icon),
            contentDescription = null,
            modifier = Modifier.size(28.dp),
        )
        Text(
            text = stringResource(R.string.app_name),
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary,
            maxLines = 1,
        )
    }
}

/** Slim bar for TVs and tablets: brand, the three destinations, live status. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun HomeTopBar(
    deviceName: String,
    isReceiving: Boolean,
    onFiles: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Brand(modifier = Modifier.padding(end = 18.dp))
        NavTab(label = stringResource(R.string.nav_home), selected = true, onClick = {})
        NavTab(label = stringResource(R.string.nav_files), selected = false, onClick = onFiles)
        NavTab(label = stringResource(R.string.nav_settings), selected = false, onClick = onSettings)
        Spacer(Modifier.weight(1f))
        // Display only: the status card owns the receiving control.
        LiveDot(
            active = isReceiving,
            color = if (isReceiving) colors.success else colors.textMuted,
        )
        Text(
            text = deviceName,
            modifier = Modifier.widthIn(max = 220.dp),
            fontSize = 15.sp,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
