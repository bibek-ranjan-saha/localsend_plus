@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.core.FirebaseEvents
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.data.model.Peer
import com.crazylabs.localsendplus.data.model.TransferDirection
import com.crazylabs.localsendplus.data.model.TransferSession
import com.crazylabs.localsendplus.data.model.TransferStatus
import com.crazylabs.localsendplus.service.LocalSendService
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.RequestInitialFocus
import com.crazylabs.localsendplus.ui.components.StaggeredAppear
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.WindowClass
import com.crazylabs.localsendplus.ui.components.screenInsetsFor
import com.crazylabs.localsendplus.ui.components.windowClassFor
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.util.NetworkMonitor
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun HomeScreen(
    onNavigateToFiles: (startInReceived: Boolean, file: File?) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToSend: () -> Unit,
    onSendToDevice: (String) -> Unit,
    initialDestination: HomeDestination = HomeDestination.SEND,
    filesVersion: Int = 0,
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
    var recentRefresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(completedReceives, filesVersion, recentRefresh) {
        recentFiles = withContext(Dispatchers.IO) { loadRecentFiles(LocalSendCore.settings.receiveDirectories(), limit = 4) }
    }

    LaunchedEffect(Unit) { refreshNetwork() }
    val activity = context as? androidx.activity.ComponentActivity
    DisposableEffect(activity) {
        if (activity == null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshNetwork()
                recentRefresh++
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
        activeSessions.isNotEmpty() -> StatusState.Busy(activeSessions.first(), activeSessions.size - 1)
        !hasNetwork -> StatusState.NoNetwork
        isReceiving -> StatusState.Receiving
        else -> StatusState.Off
    }

    val sendFocus = remember { FocusRequester() }
    val filesFocus = remember { FocusRequester() }
    val settingsFocus = remember { FocusRequester() }
    val acceptFocus = remember { FocusRequester() }
    val rejectFocus = remember { FocusRequester() }
    val listState = rememberLazyListState()
    LaunchedEffect(incoming?.sessionId) {
        if (incoming != null) listState.scrollToItem(0)
    }
    RequestInitialFocus(
        when {
            incoming == null -> when (initialDestination) {
                HomeDestination.FILES -> filesFocus
                HomeDestination.SETTINGS -> settingsFocus
                HomeDestination.SEND -> sendFocus
            }
            incoming.insufficientStorage -> rejectFocus
            else -> acceptFocus
        },
        incoming?.sessionId,
    )

    val onToggleReceive: () -> Unit = {
        FirebaseEvents.track("feature_used", "feature_name" to "receiving_toggle", "enabled" to !isReceiving)
        if (isReceiving) LocalSendService.stop(context) else LocalSendService.start(context)
    }

    HomeLayout(
        listState = listState,
        peers = peers,
        showNearby = hasNetwork && activeSessions.isEmpty() && incoming == null,
        scanning = scanning,
        recentFiles = recentFiles,
        onScan = ::scan,
        onPick = { onSendToDevice(it.id) },
        onFiles = { onNavigateToFiles(false, null) },
        filesFocus = filesFocus,
        settingsFocus = settingsFocus,
        onOpenReceived = { onNavigateToFiles(true, it) },
        onSettings = onNavigateToSettings,
        onHome = { scope.launch { listState.scrollToItem(0) } },
    ) { compact ->
        TopRow(
            incoming = incoming,
            status = status,
            compact = compact,
            deviceName = deviceName,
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

@Composable
internal fun HomeLayout(
    listState: LazyListState,
    peers: List<Peer>,
    showNearby: Boolean,
    scanning: Boolean,
    recentFiles: List<RecentFile>,
    onScan: () -> Unit,
    onPick: (Peer) -> Unit,
    onFiles: () -> Unit,
    onOpenReceived: (File?) -> Unit,
    onSettings: () -> Unit,
    onHome: () -> Unit,
    filesFocus: FocusRequester? = null,
    settingsFocus: FocusRequester? = null,
    status: @Composable (compact: Boolean) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val safeDrawing = WindowInsets.safeDrawing
        val layoutDirection = LocalLayoutDirection.current
        val safePadding = safeDrawing.asPaddingValues()
        val contentWidth = maxWidth - safePadding.calculateLeftPadding(layoutDirection) -
            safePadding.calculateRightPadding(layoutDirection)
        val window = windowClassFor(contentWidth)
        val compact = window == WindowClass.COMPACT
        val split = window == WindowClass.EXPANDED && showNearby
        val insets = screenInsetsFor(contentWidth)
        Column(
            Modifier
                .fillMaxSize()
                .homeBackdrop(AppTheme.colors, compact)
                .windowInsetsPadding(safeDrawing),
        ) {
            if (!compact) {
                HomeTopBar(
                    tight = contentWidth < 760.dp, onFiles = onFiles, onSettings = onSettings,
                    filesFocus = filesFocus, settingsFocus = settingsFocus,
                    modifier = Modifier.padding(start = insets.horizontal, end = insets.horizontal, top = insets.vertical),
                )
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = insets.horizontal, vertical = if (compact) 16.dp else 22.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 18.dp else 26.dp),
            ) {
                if (compact) item(key = "brand") { Brand() }
                item(key = "top") {
                    StaggeredAppear(index = 0) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                            Box(Modifier.weight(1f)) { status(compact) }
                            if (split) {
                                Box(Modifier.weight(0.78f)) {
                                    NearbyDevices(peers, scanning, true, onScan, onPick)
                                }
                            }
                        }
                    }
                }
                if (showNearby && !split) item(key = "nearby") {
                    StaggeredAppear(index = 1) { NearbyDevices(peers, scanning, false, onScan, onPick) }
                }
                if (recentFiles.isNotEmpty()) item(key = "recent") {
                    StaggeredAppear(index = 2) { RecentlyReceived(recentFiles, compact, onOpenReceived) }
                }
            }
            if (compact) BottomNavBar(onHome, onFiles, onSettings, filesFocus, settingsFocus)
        }
    }
}

internal enum class HomeDestination { SEND, FILES, SETTINGS }

internal sealed interface StatusState {
    data class Busy(val session: TransferSession, val extraCount: Int) : StatusState
    data object NoNetwork : StatusState
    data object Receiving : StatusState
    data object Off : StatusState
}

@Composable
private fun Brand(modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Image(painter = painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, modifier = Modifier.size(32.dp).scale(1.85f))
        Text(text = stringResource(R.string.app_name), fontSize = 21.sp, letterSpacing = (-0.5).sp, fontWeight = FontWeight.SemiBold, color = AppTheme.colors.textPrimary, maxLines = 1)
    }
}

@Composable
private fun HomeTopBar(
    tight: Boolean,
    onFiles: () -> Unit,
    onSettings: () -> Unit,
    filesFocus: FocusRequester?,
    settingsFocus: FocusRequester?,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (tight) 4.dp else 6.dp)) {
        Brand(modifier = Modifier.padding(end = if (tight) 8.dp else 18.dp))
        Spacer(Modifier.weight(1f))
        TvButton(label = stringResource(R.string.nav_files), modifier = Modifier.forFocus(filesFocus), compact = tight, containerColor = Color.Transparent, icon = AppIconKind.FOLDER, onClick = onFiles)
        TvButton(label = stringResource(R.string.nav_settings), modifier = Modifier.forFocus(settingsFocus), compact = tight, containerColor = Color.Transparent, icon = AppIconKind.SETTINGS, onClick = onSettings)
    }
}

internal fun Modifier.forFocus(requester: FocusRequester?): Modifier =
    if (requester != null) focusRequester(requester) else this
