@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.core.FirebaseEvents
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.data.model.TransferDirection
import com.crazylabs.localsendplus.data.model.TransferStatus
import com.crazylabs.localsendplus.service.LocalSendService
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.LiveDot
import com.crazylabs.localsendplus.ui.components.StaggeredAppear
import com.crazylabs.localsendplus.ui.components.WindowClass
import com.crazylabs.localsendplus.ui.components.screenInsetsFor
import com.crazylabs.localsendplus.ui.components.windowClassFor
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.util.NetworkMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(
    onNavigateToFiles: (startInReceived: Boolean) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToSend: () -> Unit,
    onSendToDevice: (String) -> Unit,
) {
    val context = LocalContext.current
    val peers by LocalSendCore.discovery.peers.collectAsState()
    val receiveSessions by LocalSendCore.receive.sessionFlow.collectAsState()
    val sendSessions by LocalSendCore.send.sessionFlow.collectAsState()
    val isReceiving by LocalSendService.runningFlow.collectAsState()
    val deviceName = LocalSendCore.settings.deviceName

    val incoming = remember(receiveSessions) { receiveSessions.firstOrNull { it.status == TransferStatus.PENDING } }
    val activeSessions = remember(receiveSessions, sendSessions) {
        (receiveSessions + sendSessions)
            .filter { it.status == TransferStatus.IN_PROGRESS }
            .sortedByDescending { it.startedAt }
    }
    val completedReceives = remember(receiveSessions) { receiveSessions.count { it.status == TransferStatus.COMPLETED } }
    val scope = rememberCoroutineScope()

    var hasNetwork by remember { mutableStateOf(true) }
    fun refreshNetwork() {
        scope.launch { hasNetwork = withContext(Dispatchers.IO) { NetworkMonitor.hasLocalNetwork(context) } }
    }

    var recentFiles by remember { mutableStateOf<List<RecentFile>>(emptyList()) }
    fun refreshRecent() {
        scope.launch {
            recentFiles = withContext(Dispatchers.IO) { loadRecentFiles(LocalSendCore.settings.saveDirectory, limit = 4) }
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
        activeSessions.isNotEmpty() -> StatusState.Busy(activeSessions.first().sessionId, activeSessions.size - 1)
        !hasNetwork -> StatusState.NoNetwork
        isReceiving -> StatusState.Receiving
        else -> StatusState.Off
    }

    val sendFocus = remember { FocusRequester() }
    val acceptFocus = remember { FocusRequester() }
    val rejectFocus = remember { FocusRequester() }
    val windowInfo = LocalWindowInfo.current
    LaunchedEffect(incoming?.sessionId) {
        snapshotFlow { windowInfo.isWindowFocused }.first { it }
        val target = when {
            incoming == null -> sendFocus
            incoming.insufficientStorage -> rejectFocus
            else -> acceptFocus
        }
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
        val compact = windowClassFor(maxWidth) == WindowClass.COMPACT
        val tightTopBar = maxWidth < 760.dp
        val insets = screenInsetsFor(maxWidth)

        Column(modifier = Modifier.fillMaxSize()) {
            if (!compact) {
                HomeTopBar(
                    deviceName = deviceName,
                    isReceiving = isReceiving,
                    tight = tightTopBar,
                    onFiles = { onNavigateToFiles(false) },
                    onSettings = onNavigateToSettings,
                    modifier = Modifier.padding(start = insets.horizontal, end = insets.horizontal, top = insets.vertical),
                )
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = insets.horizontal, end = insets.horizontal, top = if (compact) insets.vertical else 10.dp, bottom = insets.vertical),
                verticalArrangement = Arrangement.spacedBy(if (compact) 16.dp else 14.dp),
            ) {
                if (compact) item(key = "brand") { Brand() }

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
                            rejectFocus = rejectFocus,
                            onSend = onNavigateToSend,
                            onToggleReceive = onToggleReceive,
                            onAccept = { incoming?.let { LocalSendCore.receive.approve(it.sessionId) } },
                            onReject = { incoming?.let { LocalSendCore.receive.reject(it.sessionId) } },
                            onCancelTransfer = { session ->
                                if (session.direction == TransferDirection.RECEIVING) LocalSendCore.receive.cancel(session.sessionId)
                                else LocalSendCore.send.cancel(session.sessionId)
                            },
                            onSkipChecksum = { session ->
                                if (session.direction == TransferDirection.RECEIVING) LocalSendCore.receive.skipChecksum(session.sessionId)
                            },
                        )
                    }
                }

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

            if (compact) BottomNavBar(onFiles = { onNavigateToFiles(false) }, onSettings = onNavigateToSettings)
        }
    }
}

internal sealed interface StatusState {
    data class Busy(val sessionId: String, val extraCount: Int) : StatusState
    data object NoNetwork : StatusState
    data object Receiving : StatusState
    data object Off : StatusState
}

internal val HeroMinHeight: Dp = 144.dp

@Composable
private fun Brand(modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Image(painter = painterResource(R.drawable.ic_app_icon), contentDescription = null, modifier = Modifier.size(28.dp))
        Text(text = stringResource(R.string.app_name), fontSize = 21.sp, fontWeight = FontWeight.Bold, color = AppTheme.colors.textPrimary, maxLines = 1)
    }
}

@Composable
private fun HomeTopBar(
    deviceName: String,
    isReceiving: Boolean,
    tight: Boolean,
    onFiles: () -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (tight) 4.dp else 6.dp)) {
        Brand(modifier = Modifier.padding(end = if (tight) 8.dp else 18.dp))
        NavTab(label = stringResource(R.string.nav_home), selected = true, compact = tight, icon = AppIconKind.HOME, onClick = {})
        NavTab(label = stringResource(R.string.nav_files), selected = false, compact = tight, icon = AppIconKind.FOLDER, onClick = onFiles)
        NavTab(label = stringResource(R.string.nav_settings), selected = false, compact = tight, icon = AppIconKind.SETTINGS, onClick = onSettings)
        Spacer(Modifier.weight(1f))
        LiveDot(active = isReceiving, color = if (isReceiving) colors.success else colors.textMuted)
        Text(text = deviceName, modifier = Modifier.widthIn(max = if (tight) 110.dp else 220.dp), fontSize = if (tight) 14.sp else 15.sp, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
