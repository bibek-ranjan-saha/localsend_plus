package com.crazylabs.localsendplus.ui.send

import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.crazylabs.localsendplus.core.FirebaseDiagnostics
import com.crazylabs.localsendplus.data.model.Peer
import com.crazylabs.localsendplus.data.model.TransferSession
import com.crazylabs.localsendplus.data.model.TransferStatus
import com.crazylabs.localsendplus.ui.components.AnimatedAppear
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.components.consumeTaps
import com.crazylabs.localsendplus.ui.connect.EnterCodePanel
import com.crazylabs.localsendplus.ui.components.AppIcon
import com.crazylabs.localsendplus.ui.components.ScanningVisual
import com.crazylabs.localsendplus.ui.components.ScreenScaffold
import com.crazylabs.localsendplus.ui.components.SectionHeader
import com.crazylabs.localsendplus.ui.components.StatusPill
import com.crazylabs.localsendplus.ui.components.TransferLiveMetrics
import com.crazylabs.localsendplus.ui.components.TransferProgressLine
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvCard
import com.crazylabs.localsendplus.ui.components.TvProgressBar
import com.crazylabs.localsendplus.ui.components.transferBarProgress
import com.crazylabs.localsendplus.ui.components.iconForDeviceType
import com.crazylabs.localsendplus.ui.files.FileBrowser
import com.crazylabs.localsendplus.ui.files.StorageAccess
import com.crazylabs.localsendplus.ui.files.rememberFileBrowserState
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.MotionTokens
import com.crazylabs.localsendplus.ui.components.StaggeredAppear
import com.crazylabs.localsendplus.ui.home.deviceTypeLabel
import com.crazylabs.localsendplus.util.NetworkMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** The three stages of a send: pick device, pick files, watch it go. */
private enum class SendStep { DEVICE, FILES, SENDING }

/**
 * Sending flow, designed for a remote.
 *
 * 1. Choose the target device (live discovery list, with a manual subnet scan
 *    for networks that block multicast).
 * 2. Choose files from local storage.
 * 3. Watch the transfer, or cancel it.
 *
 * The actual protocol work lives in [com.crazylabs.localsendplus.data.transfer.SendManager];
 * this screen only observes its session flow.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun SendScreen(
    onBack: () -> Unit,
    initialPeerId: String? = null,
    /** A device resolved from a share code; skips the device list. */
    initialPeer: Peer? = null,
    /** Files already chosen elsewhere (e.g. the File Manager's Send action). */
    initialFiles: List<String> = emptyList(),
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val peers by LocalSendCore.discovery.peers.collectAsState()
    val sendSessions by LocalSendCore.send.sessionFlow.collectAsState()

    // Sending is LAN-only, so a missing Wi-Fi/Ethernet link is surfaced before
    // the user ever waits on an empty device list. Re-checked on every return
    // to the foreground, because fixing it happens in system settings. The
    // lookup itself is a binder call, so it runs off-main.
    var hasNetwork by remember { mutableStateOf(true) }
    val activity = context as? androidx.activity.ComponentActivity
    fun refreshNetwork() {
        scope.launch {
            hasNetwork = withContext(Dispatchers.IO) { NetworkMonitor.hasLocalNetwork(context) }
        }
    }
    LaunchedEffect(Unit) { refreshNetwork() }
    DisposableEffect(activity) {
        if (activity == null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshNetwork()
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }

    var step by remember {
        mutableStateOf(if (initialPeerId != null || initialPeer != null) SendStep.FILES else SendStep.DEVICE)
    }
    var target by remember { mutableStateOf(initialPeer) }
    var selected by remember { mutableStateOf(initialFiles.toSet()) }
    var showCodeEntry by remember { mutableStateOf(false) }
    var localSessionId by remember { mutableStateOf<String?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var scanFailed by remember { mutableStateOf(false) }

    suspend fun scanDevices() {
        scanning = true
        scanFailed = false
        try {
            LocalSendCore.discovery.scanSubnet()
            FirebaseEvents.track("device_scan_finished", "success" to true)
        } catch (error: Exception) {
            scanFailed = true
            FirebaseDiagnostics.recordException(error)
            FirebaseEvents.track("device_scan_finished", "success" to false)
        } finally {
            scanning = false
        }
    }

    // Preselect a device when the user came from a "send to this device" tap.
    LaunchedEffect(initialPeerId, peers) {
        if (target == null && initialPeerId != null) {
            peers.firstOrNull { it.id == initialPeerId }?.let { target = it }
        }
    }

    // Nudge discovery once when the device list is opened empty-handed (only
    // meaningful when there is a network to scan).
    LaunchedEffect(step, hasNetwork) {
        if (step == SendStep.DEVICE && hasNetwork && peers.isEmpty() && !scanning) {
            scanDevices()
        }
    }

    val activeSession: TransferSession? = localSessionId?.let { id ->
        sendSessions.firstOrNull { it.sessionId == id }
    }

    BackHandler(enabled = step != SendStep.DEVICE || showCodeEntry) {
        if (showCodeEntry) {
            showCodeEntry = false
            return@BackHandler
        }
        when (step) {
            SendStep.FILES -> step = SendStep.DEVICE
            SendStep.SENDING -> Unit // stay until the transfer settles
            else -> Unit
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    CompositionLocalProvider(LocalControlsFocusable provides !showCodeEntry) {
        ScreenScaffold(
            title = stringResource(R.string.send_title),
            onBack = {
                // The header Back mirrors system Back: step out of the file picker
                // first, and only leave the send flow from the device list.
                if (step == SendStep.FILES) step = SendStep.DEVICE else onBack()
            },
            actions = {
                StepIndicator(
                    currentStep = when (step) {
                        SendStep.DEVICE -> 1
                        SendStep.FILES -> 2
                        SendStep.SENDING -> 3
                    },
                )
            },
        ) {
            when (step) {
                SendStep.DEVICE -> DevicePicker(
                    modifier = Modifier.fillMaxSize(),
                    peers = peers,
                    scanning = scanning,
                    scanFailed = scanFailed,
                    hasNetwork = hasNetwork,
                    onScan = {
                        scope.launch {
                            FirebaseEvents.track("feature_used", "feature_name" to "device_scan")
                            scanDevices()
                        }
                    },
                    onOpenNetworkSettings = { NetworkMonitor.openWirelessSettings(context) },
                    onUseCode = { showCodeEntry = true },
                    onPick = { peer ->
                        target = peer
                        step = SendStep.FILES
                    },
                )

                SendStep.FILES -> FilePicker(
                    modifier = Modifier.fillMaxSize(),
                    targetName = target?.info?.alias,
                    onChangeDevice = { step = SendStep.DEVICE },
                    selected = selected,
                    onToggle = { file ->
                        val path = file.absolutePath
                        selected = if (path in selected) selected - path else selected + path
                    },
                    onSelectAll = { files ->
                        selected = selected + files.map { it.absolutePath }
                    },
                    onClearSelection = { selected = emptySet() },
                    onSend = {
                        val peer = target ?: return@FilePicker
                        val files = selected.map { File(it) }
                        if (files.isNotEmpty()) {
                            localSessionId = LocalSendCore.send.send(peer, files)
                            step = SendStep.SENDING
                        }
                    },
                )

                SendStep.SENDING -> TransferProgress(
                    modifier = Modifier.fillMaxSize(),
                    session = activeSession,
                    waitingText = stringResource(R.string.send_waiting_peer),
                    onCancel = {
                        localSessionId?.let { LocalSendCore.send.cancel(it) }
                        onBack()
                    },
                    onDone = onBack,
                )
            }
        }
    }
    if (showCodeEntry) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .consumeTaps { showCodeEntry = false }
                .background(Color.Black.copy(alpha = 0.75f))
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            EnterCodePanel(
                modifier = Modifier.consumeTaps().widthIn(max = 560.dp),
                onCancel = { showCodeEntry = false },
                onResolved = { peer ->
                    showCodeEntry = false
                    target = peer
                    step = SendStep.FILES
                },
            )
        }
    }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun DevicePicker(
    peers: List<Peer>,
    scanning: Boolean,
    scanFailed: Boolean,
    hasNetwork: Boolean,
    onScan: () -> Unit,
    onOpenNetworkSettings: () -> Unit,
    onUseCode: () -> Unit,
    onPick: (Peer) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val firstPeerFocus = remember { FocusRequester() }
    val scanFocus = remember { FocusRequester() }
    val networkFocus = remember { FocusRequester() }

    // Land on the first device as soon as discovery finds one; without a
    // network the only useful control is the one that fixes that; otherwise
    // it is "Scan network".
    LaunchedEffect(peers.isNotEmpty(), hasNetwork) {
        runCatching {
            when {
                peers.isNotEmpty() -> firstPeerFocus.requestFocus()
                !hasNetwork -> networkFocus.requestFocus()
                else -> scanFocus.requestFocus()
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.send_choose_device),
                modifier = Modifier.weight(1f),
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TvButton(
                label = stringResource(R.string.connect_send_with_code),
                containerColor = colors.card,
                contentColor = colors.textPrimary,
                onClick = onUseCode,
            )
            TvButton(
                label = if (scanning) stringResource(R.string.scanning)
                else stringResource(R.string.send_scan),
                modifier = Modifier.focusRequester(scanFocus),
                onClick = onScan,
            )
        }

        Spacer(Modifier.height(14.dp))

        if (peers.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = SurfaceDefaults.colors(containerColor = colors.card),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                ) {
                    ScanningVisual(
                        size = 128.dp,
                        active = hasNetwork,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                !hasNetwork -> stringResource(R.string.no_network)
                                scanFailed -> stringResource(R.string.error_network)
                                scanning -> stringResource(R.string.scanning)
                                else -> stringResource(R.string.no_devices_found)
                            },
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (!hasNetwork) {
                                stringResource(R.string.no_network_hint)
                            } else {
                                stringResource(R.string.no_devices_hint)
                            },
                            fontSize = 15.sp,
                            color = colors.textSecondary,
                        )
                        if (!hasNetwork) {
                            Spacer(Modifier.height(12.dp))
                            TvButton(
                                label = stringResource(R.string.open_settings),
                                modifier = Modifier.focusRequester(networkFocus),
                                primary = true,
                                onClick = onOpenNetworkSettings,
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(peers, key = { _, peer -> peer.id }) { index, peer ->
                    StaggeredAppear(index = index) {
                        TvCard(
                            onClick = { onPick(peer) },
                            modifier = if (peer == peers.first()) {
                                Modifier.focusRequester(firstPeerFocus)
                            } else {
                                Modifier
                            },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                Box(
                                    modifier = Modifier.padding(end = 4.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    AppIcon(
                                        kind = iconForDeviceType(peer.info.deviceType),
                                        tint = colors.accent,
                                        size = 28.dp,
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = peer.info.alias,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = deviceTypeLabel(peer),
                                        fontSize = 14.sp,
                                        color = colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                StatusPill(text = stringResource(R.string.cd_status_online), active = true)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun FilePicker(
    targetName: String?,
    onChangeDevice: () -> Unit,
    selected: Set<String>,
    onToggle: (File) -> Unit,
    onSelectAll: (List<File>) -> Unit,
    onClearSelection: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val context = LocalContext.current
    val saveDir = remember { LocalSendCore.settings.saveDirectory }
    var root by remember { mutableStateOf<File?>(null) }
    var visibleFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    LaunchedEffect(Unit) {
        root = withContext(Dispatchers.IO) {
            saveDir.mkdirs()
            @Suppress("DEPRECATION")
            val external = Environment.getExternalStorageDirectory()
            if (StorageAccess.hasFullAccess(context) && external != null) external else saveDir
        }
    }
    val browserRoot = root
    if (browserRoot == null) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.media_preparing),
                fontSize = 15.sp,
                color = colors.textMuted,
            )
        }
        return
    }
    val rootLabel = if (browserRoot.absolutePath == saveDir.absolutePath) {
        stringResource(R.string.breadcrumb_received)
    } else {
        stringResource(R.string.breadcrumb_root)
    }
    val receivedLabel = stringResource(R.string.breadcrumb_received)
    val crumbLabels = mapOf(
        browserRoot.absolutePath to rootLabel,
        saveDir.absolutePath to receivedLabel,
    )
    val state = rememberFileBrowserState(browserRoot)

    BackHandler(enabled = state.canGoUp) { state.up() }

    Column(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.send_choose_files),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    targetName?.let {
                        Text(
                            text = stringResource(R.string.send_to, it),
                            fontSize = 15.sp,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                TvButton(
                    label = stringResource(R.string.send_change),
                    compact = true,
                    containerColor = colors.card,
                    onClick = onChangeDevice,
                )
            }
            Text(
                text = stringResource(R.string.send_pick_hint),
                fontSize = 13.sp,
                color = colors.textMuted,
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TvButton(
                    label = stringResource(R.string.file_manager_received),
                    compact = true,
                    containerColor = colors.card,
                ) { state.open(saveDir) }
                TvButton(
                    label = stringResource(R.string.file_manager_storage),
                    compact = true,
                    containerColor = colors.card,
                ) { state.reset() }
            }
        }

        Spacer(Modifier.height(12.dp))

        Box(modifier = Modifier.weight(1f)) {
            FileBrowser(
                state = state,
                emptyText = stringResource(R.string.folder_empty),
                modifier = Modifier.fillMaxSize(),
                labels = crumbLabels,
                allowMultiSelect = true,
                selectedPaths = selected,
                onToggleSelect = onToggle,
                onVisibleFilesChanged = { visibleFiles = it },
            )
        }

        Spacer(Modifier.height(12.dp))
        SelectionBar(
            selected = selected,
            visibleFileCount = visibleFiles.size,
            onSelectAll = { onSelectAll(visibleFiles) },
            onClearSelection = onClearSelection,
            onSend = onSend,
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TransferProgress(
    session: TransferSession?,
    waitingText: String,
    onCancel: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val finished = session != null &&
        session.status != TransferStatus.PENDING &&
        session.status != TransferStatus.IN_PROGRESS

    val actionFocus = remember { FocusRequester() }
    LaunchedEffect(finished) { runCatching { actionFocus.requestFocus() } }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary,
            text = when (session?.status) {
                TransferStatus.COMPLETED -> stringResource(R.string.transfer_complete)
                TransferStatus.FAILED -> stringResource(R.string.transfer_failed)
                TransferStatus.CANCELLED -> stringResource(R.string.transfer_cancelled)
                TransferStatus.INCOMPLETE -> stringResource(R.string.transfer_incomplete)
                TransferStatus.PENDING -> stringResource(R.string.transfer_starting)
                else -> stringResource(R.string.transfer_in_progress)
            },
        )

        Spacer(Modifier.height(16.dp))

        if (session == null) {
            Text(waitingText, fontSize = 15.sp, color = colors.textMuted)
        } else {
            Text(
                text = stringResource(R.string.send_to, session.peerAlias),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
            )
            Spacer(Modifier.height(10.dp))
            val barProgress = session.transferBarProgress()
            val percent by animateIntAsState(
                targetValue = ((barProgress ?: 0f) * 100).toInt().coerceIn(0, 100),
                animationSpec = if (AppTheme.simpleUi) snap() else tween(MotionTokens.ProgressDurationMs * 2),
                label = "sendPercent",
            )
            if (barProgress != null) {
                Text(
                    text = "$percent%",
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(6.dp))
            }
            TvProgressBar(
                progress = barProgress ?: 0f,
                indeterminate = barProgress == null,
                stage = session.stage,
            )
            Spacer(Modifier.height(8.dp))
            TransferProgressLine(session)
            TransferLiveMetrics(session)

            Spacer(Modifier.height(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                session.files.values.forEach { file ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = file.fileName,
                            modifier = Modifier.weight(1f),
                            fontSize = 16.sp,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = file.error ?: statusLabel(file.status),
                            modifier = Modifier.weight(0.55f),
                            fontSize = 14.sp,
                            color = if (file.error != null) colors.error else statusColor(file.status),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (finished) {
                TvButton(
                    label = stringResource(R.string.done),
                    modifier = Modifier.focusRequester(actionFocus),
                    onClick = onDone,
                )
            } else {
                TvButton(
                    label = stringResource(R.string.cancel_transfer),
                    modifier = Modifier.focusRequester(actionFocus),
                    containerColor = colors.error,
                    onClick = onCancel,
                )
            }
        }
    }
}

@Composable
private fun statusLabel(status: TransferStatus): String = when (status) {
    TransferStatus.PENDING -> stringResource(R.string.status_pending)
    TransferStatus.IN_PROGRESS -> stringResource(R.string.transfer_in_progress)
    TransferStatus.COMPLETED -> stringResource(R.string.status_complete)
    TransferStatus.INCOMPLETE -> stringResource(R.string.status_incomplete)
    TransferStatus.FAILED -> stringResource(R.string.status_failed)
    TransferStatus.CANCELLED -> stringResource(R.string.status_cancelled)
}

@Composable
private fun statusColor(status: TransferStatus): Color {
    val colors = AppTheme.colors
    return when (status) {
        TransferStatus.COMPLETED -> colors.success
        TransferStatus.FAILED, TransferStatus.INCOMPLETE -> colors.error
        else -> colors.textMuted
    }
}
