package com.crazylabs.localsendplus.ui.send

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.core.FirebaseDiagnostics
import com.crazylabs.localsendplus.core.FirebaseEvents
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.data.model.Peer
import com.crazylabs.localsendplus.data.model.TransferSession
import com.crazylabs.localsendplus.ui.components.AppSpinner
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.components.ScreenScaffold
import com.crazylabs.localsendplus.ui.components.blockFocusWhen
import com.crazylabs.localsendplus.ui.files.DialogOverlay
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.util.NetworkMonitor
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SendStep { DEVICE, FILES, SENDING }

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun SendScreen(
    onBack: () -> Unit,
    initialPeerId: String? = null,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val peers by LocalSendCore.discovery.peers.collectAsState()
    val sendSessions by LocalSendCore.send.sessionFlow.collectAsState()

    var hasNetwork by remember { mutableStateOf(true) }
    val activity = context as? androidx.activity.ComponentActivity
    fun refreshNetwork() {
        scope.launch { hasNetwork = withContext(Dispatchers.IO) { NetworkMonitor.hasLocalNetwork(context) } }
    }
    LaunchedEffect(Unit) { refreshNetwork() }
    DisposableEffect(activity) {
        if (activity == null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) refreshNetwork() }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }

    var step by remember { mutableStateOf(if (initialPeerId != null) SendStep.FILES else SendStep.DEVICE) }
    var target by remember { mutableStateOf<Peer?>(null) }
    // True only while the peer clicked on Home is being resolved from the
    // discovery list. If it never arrives (left the network mid-click), the
    // flow falls back to the device picker instead of a dead-end file list.
    var resolvingPeer by remember { mutableStateOf(initialPeerId != null) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var localSessionId by remember { mutableStateOf<String?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var scanFailed by remember { mutableStateOf(false) }
    var sendError by remember { mutableStateOf<String?>(null) }

    suspend fun scanDevices() {
        scanning = true; scanFailed = false
        try {
            LocalSendCore.discovery.scanSubnet()
            FirebaseEvents.track("device_scan_finished", "success" to true)
        } catch (error: Exception) {
            scanFailed = true; FirebaseDiagnostics.recordException(error)
            FirebaseEvents.track("device_scan_finished", "success" to false)
        } finally { scanning = false }
    }

    LaunchedEffect(initialPeerId, peers) {
        if (initialPeerId == null) {
            resolvingPeer = false
            return@LaunchedEffect
        }
        if (target == null) {
            peers.firstOrNull { it.id == initialPeerId }?.let {
                target = it
                resolvingPeer = false
            }
        } else {
            resolvingPeer = false
        }
    }
    LaunchedEffect(initialPeerId) {
        if (initialPeerId == null) return@LaunchedEffect
        delay(2_500)
        if (target == null) {
            resolvingPeer = false
            if (step == SendStep.FILES) step = SendStep.DEVICE
        }
    }
    LaunchedEffect(step, hasNetwork) {
        if (step == SendStep.DEVICE && hasNetwork && peers.isEmpty() && !scanning) scanDevices()
    }

    val activeSession: TransferSession? = localSessionId?.let { id -> sendSessions.firstOrNull { it.sessionId == id } }

    BackHandler(enabled = step != SendStep.DEVICE) {
        when (step) {
            SendStep.FILES -> step = SendStep.DEVICE
            SendStep.SENDING -> Unit
            else -> Unit
        }
    }

    CompositionLocalProvider(LocalControlsFocusable provides (LocalControlsFocusable.current && (sendError == null))) {
        ScreenScaffold(
            title = stringResource(R.string.send_title),
            modifier = Modifier.blockFocusWhen(sendError != null),
            onBack = { if (step == SendStep.FILES) step = SendStep.DEVICE else onBack() },
            actions = { StepIndicator(currentStep = when (step) { SendStep.DEVICE -> 1; SendStep.FILES -> 2; SendStep.SENDING -> 3 }) },
        ) {
            when (step) {
                SendStep.DEVICE -> DevicePicker(
                    modifier = Modifier.fillMaxSize(),
                    peers = peers,
                    scanning = scanning,
                    scanFailed = scanFailed,
                    hasNetwork = hasNetwork,
                    onScan = { scope.launch { FirebaseEvents.track("feature_used", "feature_name" to "device_scan"); scanDevices() } },
                    onOpenNetworkSettings = { NetworkMonitor.openWirelessSettings(context) },
                    onPick = { peer -> target = peer; step = SendStep.FILES },
                )
                SendStep.FILES -> {
                    val peerForFiles = target
                    when {
                        peerForFiles != null -> FilePicker(
                            modifier = Modifier.fillMaxSize(),
                            targetName = peerForFiles.info.alias,
                            onChangeDevice = { step = SendStep.DEVICE },
                            selected = selected,
                            onToggle = { file -> val p = file.absolutePath; selected = if (p in selected) selected - p else selected + p },
                            onSelectAll = { files -> selected = selected + files.map { it.absolutePath } },
                            onClearSelection = { selected = emptySet() },
                            onSend = {
                                val files = selected.map { File(it) }
                                if (files.isNotEmpty()) {
                                    scope.launch {
                                        val error = withContext(Dispatchers.IO) {
                                            LocalSendCore.send.checkFilesReadable(files) ?: LocalSendCore.send.checkSenderStorage(files)
                                        }
                                        if (error != null) sendError = error
                                        else { localSessionId = LocalSendCore.send.send(peerForFiles, files); step = SendStep.SENDING }
                                    }
                                }
                            },
                        )
                        resolvingPeer -> Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                AppSpinner(size = 34.dp)
                                Text(
                                    text = stringResource(R.string.send_opening_device),
                                    fontSize = 15.sp,
                                    color = AppTheme.colors.textSecondary,
                                )
                            }
                        }
                        else -> DevicePicker(
                            modifier = Modifier.fillMaxSize(),
                            peers = peers,
                            scanning = scanning,
                            scanFailed = scanFailed,
                            hasNetwork = hasNetwork,
                            onScan = { scope.launch { FirebaseEvents.track("feature_used", "feature_name" to "device_scan"); scanDevices() } },
                            onOpenNetworkSettings = { NetworkMonitor.openWirelessSettings(context) },
                            onPick = { peer -> target = peer; step = SendStep.FILES },
                        )
                    }
                }
                SendStep.SENDING -> TransferProgress(
                    modifier = Modifier.fillMaxSize(),
                    session = activeSession,
                    waitingText = stringResource(R.string.send_waiting_peer),
                    onCancel = {
                        val id = localSessionId
                        if (id == null) onBack() else LocalSendCore.send.cancel(id)
                    },
                    onDone = onBack,
                )
            }
        }
    }

    sendError?.let { msg ->
        DialogOverlay(title = stringResource(R.string.send_storage_error_title), message = msg, confirmLabel = stringResource(R.string.ok), onConfirm = { sendError = null })
    }
}
