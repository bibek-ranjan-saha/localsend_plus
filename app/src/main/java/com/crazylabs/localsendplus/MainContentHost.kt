package com.crazylabs.localsendplus

import android.content.SharedPreferences
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.core.FirebaseEvents
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.data.model.TransferSession
import com.crazylabs.localsendplus.data.model.TransferStatus
import com.crazylabs.localsendplus.ui.components.AnimatedPopupDialog
import com.crazylabs.localsendplus.ui.components.popupDuration
import com.crazylabs.localsendplus.ui.components.TransferResultPopup
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.blockFocusWhen
import com.crazylabs.localsendplus.ui.files.FileManagerScreen
import com.crazylabs.localsendplus.ui.home.HomeScreen
import com.crazylabs.localsendplus.ui.home.HomeDestination
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import androidx.compose.runtime.CompositionLocalProvider
import com.crazylabs.localsendplus.ui.send.SendScreen
import com.crazylabs.localsendplus.ui.settings.SettingsScreen
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.MotionTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class AppScreen(val depth: Int) { HOME(0), SETTINGS(1), FILES(1), SEND(1) }

@Composable
internal fun MainContentHost(
    prefs: SharedPreferences,
    lifecycleOwner: LifecycleOwner,
    startOnFiles: Boolean,
    startOnSend: Boolean,
    simpleUi: Boolean,
    fileNavSignal: State<Int>,
    sendNavSignal: State<Int>,
    onExitApp: () -> Unit,
) {
    val backStack = rememberSaveable(
        saver = listSaver(
            save = { stack -> stack.map { it.name } },
            restore = { names -> mutableStateListOf(*names.map { AppScreen.valueOf(it) }.toTypedArray()) },
        ),
    ) {
        when {
            startOnFiles -> mutableStateListOf(AppScreen.HOME, AppScreen.FILES)
            startOnSend -> mutableStateListOf(AppScreen.HOME, AppScreen.SEND)
            else -> mutableStateListOf(AppScreen.HOME)
        }
    }

    var homeDestination by rememberSaveable { mutableStateOf(HomeDestination.SEND) }
    var sendTargetId by remember { mutableStateOf<String?>(null) }
    var initialFile by remember { mutableStateOf<java.io.File?>(null) }
    var filesStartReceived by remember { mutableStateOf(false) }
    var fileReceivedSignal by remember { mutableIntStateOf(0) }
    var filesVersion by remember { mutableIntStateOf(0) }

    fun open(screen: AppScreen) { if (backStack.lastOrNull() != screen) backStack.add(screen) }
    fun back(): Boolean = if (backStack.size <= 1) false else { backStack.removeAt(backStack.lastIndex); true }

    var showExitConfirmation by rememberSaveable { mutableStateOf(false) }
    var isExiting by remember { mutableStateOf(false) }
    val exitScope = rememberCoroutineScope()
    BackHandler(enabled = !isExiting) { if (backStack.size > 1) back() else showExitConfirmation = true }

    LaunchedEffect(fileNavSignal.value) { if (fileNavSignal.value > 0) open(AppScreen.FILES) }
    LaunchedEffect(sendNavSignal.value) { if (sendNavSignal.value > 0) { sendTargetId = null; open(AppScreen.SEND) } }

    val current = backStack.last()
    val receiveSessions by LocalSendCore.receive.sessionFlow.collectAsState()
    val sendSessions by LocalSendCore.send.sessionFlow.collectAsState()
    val activeTransferCount = (receiveSessions + sendSessions).count {
        it.status == TransferStatus.PENDING || it.status == TransferStatus.IN_PROGRESS
    }

    var resultPrompt by remember { mutableStateOf<TransferSession?>(null) }
    var showResultPrompt by remember { mutableStateOf(false) }
    var completionReady by remember { mutableStateOf(false) }
    val promptedSessions = remember(prefs) {
        prefs.getStringSet("completion_prompts_shown", emptySet())?.toMutableSet() ?: mutableSetOf()
    }
    LaunchedEffect(Unit) {
        val settled = (receiveSessions + sendSessions).filter {
            it.status in setOf(TransferStatus.COMPLETED, TransferStatus.FAILED, TransferStatus.INCOMPLETE)
        }.mapTo(HashSet()) { it.sessionId }
        if (settled.isNotEmpty()) {
            promptedSessions += settled
            prefs.edit().putStringSet("completion_prompts_shown", promptedSessions.toSet()).apply()
        }
        completionReady = true
    }
    LaunchedEffect(receiveSessions, sendSessions, resultPrompt, completionReady, isExiting) {
        if (isExiting || !completionReady || resultPrompt != null) return@LaunchedEffect
        val finished = (receiveSessions + sendSessions).filter {
            it.status in setOf(TransferStatus.COMPLETED, TransferStatus.FAILED, TransferStatus.INCOMPLETE) && it.sessionId !in promptedSessions
        }
        if (finished.isNotEmpty()) {
            promptedSessions += finished.map { it.sessionId }
            if (promptedSessions.size > 100) promptedSessions.firstOrNull()?.let(promptedSessions::remove)
            prefs.edit().putStringSet("completion_prompts_shown", promptedSessions.toSet()).apply()
            resultPrompt = finished.maxByOrNull { it.startedAt }
            showResultPrompt = true
        }
    }
    LaunchedEffect(showResultPrompt, resultPrompt?.sessionId) {
        if (!showResultPrompt && resultPrompt != null) {
            delay(popupDuration(simpleUi).toLong())
            resultPrompt = null
        }
    }

    LaunchedEffect(current) { FirebaseEvents.track("screen_opened", "screen_name" to current.name.lowercase()) }
    TrackScreenTime(current.name.lowercase(), lifecycleOwner)

    AnimatedContent(
        targetState = current,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            if (simpleUi) EnterTransition.None togetherWith ExitTransition.None
            else {
                val dir = if (targetState.depth >= initialState.depth) 1 else -1
                val enter = slideInHorizontally(spring(MotionTokens.ScreenSpringDampingRatio, MotionTokens.ScreenSpringStiffness)) {
                    dir * it / MotionTokens.ScreenSlideDivisor
                } + fadeIn(tween(MotionTokens.ComponentEnterMs))
                val exit = slideOutHorizontally(spring(MotionTokens.ScreenSpringDampingRatio, MotionTokens.ScreenSpringStiffness)) {
                    -dir * it / MotionTokens.ScreenSlideDivisor
                } + fadeOut(tween(MotionTokens.ComponentExitMs))
                enter togetherWith exit
            }
        },
        label = "screen",
    ) { screen ->
        // These prompts use separate dialog windows. Leaving the active page's
        // focus intact lets Android hand it back when the dialog closes.
        val screenActive = screen == current
        val contentInsets = if (screen == AppScreen.HOME) Modifier else Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
        CompositionLocalProvider(LocalControlsFocusable provides screenActive) {
            Box(Modifier.fillMaxSize().then(contentInsets).blockFocusWhen(!screenActive)) {
                when (screen) {
                    AppScreen.HOME -> HomeScreen(
                        initialDestination = homeDestination,
                        filesVersion = filesVersion,
                        onNavigateToFiles = { received, file ->
                            homeDestination = HomeDestination.FILES
                            initialFile = file
                            filesStartReceived = received
                            open(AppScreen.FILES)
                        },
                        onNavigateToSettings = { homeDestination = HomeDestination.SETTINGS; open(AppScreen.SETTINGS) },
                        onNavigateToSend = { homeDestination = HomeDestination.SEND; sendTargetId = null; open(AppScreen.SEND) },
                        onSendToDevice = { peerId -> homeDestination = HomeDestination.SEND; sendTargetId = peerId; open(AppScreen.SEND) },
                    )
                    AppScreen.SETTINGS -> SettingsScreen(onBack = { back() })
                    AppScreen.FILES -> FileManagerScreen(
                        onBack = { back(); filesStartReceived = false; fileReceivedSignal = 0 },
                        startInReceived = filesStartReceived,
                        initialFile = initialFile,
                        onInitialFileHandled = { initialFile = null },
                        openReceivedSignal = fileReceivedSignal,
                        onReceivedSignalHandled = { fileReceivedSignal = 0 },
                        onFilesChanged = { filesVersion++ },
                    )
                    AppScreen.SEND -> SendScreen(onBack = { back(); sendTargetId = null }, initialPeerId = sendTargetId)
                }
            }
        }
    }

    TransferResultPopup(
        result = resultPrompt,
        visible = showResultPrompt && !showExitConfirmation && !isExiting,
        onDismiss = { showResultPrompt = false },
        onViewReceivedFiles = {
            exitScope.launch {
                delay(popupDuration(simpleUi).toLong())
                if (backStack.lastOrNull() == AppScreen.FILES) fileReceivedSignal++
                else { filesStartReceived = true; open(AppScreen.FILES) }
            }
        },
    )

    ExitConfirmDialog(
        visible = showExitConfirmation && !isExiting,
        activeTransferCount = activeTransferCount,
        onCancel = { showExitConfirmation = false },
        onConfirm = {
            isExiting = true
            showExitConfirmation = false
            showResultPrompt = false
            resultPrompt = null
            onExitApp()
        },
    )
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ExitConfirmDialog(
    visible: Boolean,
    activeTransferCount: Int,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val cancelFocus = remember { FocusRequester() }
    AnimatedPopupDialog(visible = visible, onDismissRequest = onCancel, initialFocus = cancelFocus) {
        Surface(
            modifier = Modifier.widthIn(max = 500.dp).fillMaxWidth(0.92f),
            shape = RoundedCornerShape(18.dp),
            colors = SurfaceDefaults.colors(containerColor = AppTheme.colors.card),
        ) {
            Column(Modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(stringResource(R.string.exit_confirmation_title), fontSize = 21.sp, fontWeight = FontWeight.Bold, color = AppTheme.colors.textPrimary)
                Text(
                    text = if (activeTransferCount > 0) stringResource(R.string.exit_confirmation_active, activeTransferCount)
                    else stringResource(R.string.exit_confirmation_idle),
                    fontSize = 15.sp,
                    color = AppTheme.colors.textSecondary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                    TvButton(label = stringResource(R.string.exit_cancel), modifier = Modifier.focusRequester(cancelFocus), onClick = onCancel)
                    TvButton(label = stringResource(R.string.exit_confirm), onClick = onConfirm)
                }
            }
        }
    }
}

@Composable
internal fun TrackScreenTime(screenName: String, lifecycleOwner: LifecycleOwner) {
    DisposableEffect(screenName, lifecycleOwner) {
        val lifecycle = lifecycleOwner.lifecycle
        var enteredAt = 0L
        fun begin() { if (enteredAt == 0L) enteredAt = SystemClock.elapsedRealtime() }
        fun finish() {
            if (enteredAt == 0L) return
            val elapsed = (SystemClock.elapsedRealtime() - enteredAt).coerceAtLeast(0L)
            FirebaseEvents.track("screen_time", "screen_name" to screenName, "duration_seconds" to (elapsed / 1_000L))
            enteredAt = 0L
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> begin()
                Lifecycle.Event.ON_PAUSE -> finish()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) begin()
        onDispose { finish(); lifecycle.removeObserver(observer) }
    }
}
