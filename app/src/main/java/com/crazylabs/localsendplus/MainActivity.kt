package com.crazylabs.localsendplus

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.LocaleList
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.crazylabs.localsendplus.service.LocalSendService
import com.crazylabs.localsendplus.core.FirebaseEvents
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.data.model.TransferSession
import com.crazylabs.localsendplus.data.model.TransferStatus
import com.crazylabs.localsendplus.ui.components.AppBackground
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.AnimatedPopupDialog
import com.crazylabs.localsendplus.ui.components.POPUP_EXIT_DURATION_MS
import com.crazylabs.localsendplus.ui.components.TransferResultPopup
import com.crazylabs.localsendplus.ui.connect.ConnectCodeScreen
import com.crazylabs.localsendplus.ui.files.FileManagerScreen
import com.crazylabs.localsendplus.ui.files.StorageAccess
import com.crazylabs.localsendplus.ui.home.HomeScreen
import com.crazylabs.localsendplus.ui.onboarding.OnboardingScreen
import com.crazylabs.localsendplus.ui.send.SendScreen
import com.crazylabs.localsendplus.ui.settings.SettingsScreen
import com.crazylabs.localsendplus.ui.theme.LocalSendPlusTheme
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.MotionTokens
import com.crazylabs.localsendplus.ui.theme.ThemeController
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Single-activity architecture — uses a lightweight Compose back stack for
 * screen transitions (no Jetpack Navigation dependency on purpose: it keeps
 * cold start and memory low on old TVs).
 *
 * Extends [AppCompatActivity] so the platform can apply a per-app language
 * chosen in Settings; the Compose tree is unchanged.
 *
 * Old-TV compatibility:
 * - No WindowCompat API (API 30+) calls — uses simple setContent
 * - Permissions requested at runtime only where needed
 * - START_STICKY service survives activity lifecycle on resource-constrained TVs
 *
 * Navigation stack:
 *   [Home]                 -> system back exits the app
 *   [Home, Files]          -> back returns to Home
 *   [Home, Settings]       -> back returns to Home
 */
class MainActivity : AppCompatActivity() {

    /**
     * Screens in the app. [depth] drives the forward/back transition direction
     * (0 = root, >0 = pushed over the root).
     */
    private enum class Screen(val depth: Int) {
        HOME(0),
        SETTINGS(1),
        FILES(1),
        SEND(1),
        CONNECT(1),
    }

    // Permission launcher for API 33+ POST_NOTIFICATIONS
    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> FirebaseEvents.track("permission_result", "permission" to "notifications", "granted" to granted) }

    // Storage/file access for the file manager and the send flow.
    private val storagePermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        FirebaseEvents.track("permission_result", "permission" to "storage_basic", "granted" to results.values.all { it })
    }

    /**
     * Bumped each time a *new* intent asks us to open the File Manager while the
     * activity is already alive (e.g. the "Open files" notification action).
     * The composable observes it and pushes a new entry onto the back stack.
     */
    private val fileNavSignal = mutableStateOf(0)

    /** Bumped when an intent asks for the send flow (e.g. the Send tile). */
    private val sendNavSignal = mutableIntStateOf(0)

    /** Fingerprint of a device to preselect when the send flow opens. */
    private val sendTargetId = mutableStateOf<String?>(null)

    /** A device resolved from a share code, handed to the send flow. */
    private val sendTargetPeer = mutableStateOf<com.crazylabs.localsendplus.data.model.Peer?>(null)

    /** Files picked in the File Manager that the send flow should start with. */
    private val sendInitialFiles = mutableStateOf<List<String>>(emptyList())

    /** True when the file manager should open directly in the received folder. */
    private val filesStartReceived = mutableStateOf(false)

    /**
     * A one-shot request for an already-open File Manager to jump to the
     * received folder. The screen consumes it and resets it to zero.
     */
    private val fileReceivedSignal = mutableIntStateOf(0)

    /**
     * Applies the language chosen in Settings.
     *
     * Android 13+ has a system-wide per-app language store that
     * [androidx.appcompat.app.AppCompatDelegate] uses for us, so nothing to do
     * there. On older versions there is no such store, so the saved tag is
     * wrapped into the base context here — the only reliable place, because it
     * runs before any resources are resolved.
     */
    override fun attachBaseContext(newBase: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            super.attachBaseContext(newBase)
            return
        }
        val tag = ThemeController.storedLanguageTag(newBase)
        if (tag == null) {
            super.attachBaseContext(newBase)
            return
        }
        val locale = Locale.forLanguageTag(tag)
        val config = Configuration(newBase.resources.configuration).apply {
            setLocales(LocaleList(locale))
            setLayoutDirection(locale)
        }
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Draw behind the system bars on every form factor. AppBackground pads
        // the actual content by WindowInsets.safeDrawing, so phones/tablets keep
        // controls clear of the status bar, navigation bar and display cutout,
        // while TVs simply report zero insets.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Let the app use the whole display in landscape on notched phones.
        // Content is safe-inset-padded, so nothing is placed inside the cutout.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        requestNotificationPermissionIfNeeded()
        requestStoragePermissionIfNeeded()

        val prefs = getSharedPreferences("localsend_prefs", MODE_PRIVATE)
        val firstLaunchDone = prefs.getBoolean("first_launch_done", false)
        FirebaseEvents.track("onboarding_state", "state" to if (firstLaunchDone) "already_completed" else "shown")

        // Returning user — re-start service automatically. First-timers meet the
        // onboarding first; the service starts when they finish it.
        if (!LocalSendService.isRunning.get() && firstLaunchDone &&
            prefs.getBoolean("receive_enabled", true)
        ) {
            LocalSendService.start(this)
        }

        // An AI assistant / notification may have asked us to open a specific tab
        val startOnFiles = intent?.requestsFileManager() == true
        val startOnSend = intent?.requestsSend() == true

        setContent {
            LocalSendPlusTheme {
                // Keep system-bar icons readable when the in-app theme differs
                // from the system setting (e.g. dark app on a light system).
                val lightSystemBars = AppTheme.colors.isLight
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = lightSystemBars
                        isAppearanceLightNavigationBars = lightSystemBars
                    }
                }

                val simpleUi = ThemeController.config.collectAsState().value.simpleUi
                // One shared backdrop behind every screen, so transitions blend
                // instead of flashing between two backgrounds.
                AppBackground {
                    var showOnboarding by rememberSaveable {
                        mutableStateOf(!prefs.getBoolean("first_launch_done", false))
                    }

                    if (showOnboarding) {
                        LaunchedEffect(Unit) {
                            FirebaseEvents.track("screen_opened", "screen_name" to "onboarding")
                        }
                        DisposableEffect(showOnboarding, lifecycle) {
                            var enteredAt = SystemClock.elapsedRealtime()
                            fun finishTiming() {
                                if (enteredAt == 0L) return
                                val elapsed = (SystemClock.elapsedRealtime() - enteredAt).coerceAtLeast(0L)
                                FirebaseEvents.track("screen_time", "screen_name" to "onboarding", "duration_seconds" to (elapsed / 1_000L))
                                enteredAt = 0L
                            }
                            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                                when (event) {
                                    androidx.lifecycle.Lifecycle.Event.ON_RESUME -> if (enteredAt == 0L) enteredAt = SystemClock.elapsedRealtime()
                                    androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> finishTiming()
                                    else -> Unit
                                }
                            }
                            lifecycle.addObserver(observer)
                            if (!lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) enteredAt = 0L
                            onDispose {
                                finishTiming()
                                lifecycle.removeObserver(observer)
                            }
                        }
                        OnboardingScreen(
                            onFinish = {
                                FirebaseEvents.track("onboarding_completed")
                                prefs.edit().putBoolean("first_launch_done", true).apply()
                                showOnboarding = false
                                if (!LocalSendService.isRunning.get()) {
                                    LocalSendService.start(this@MainActivity)
                                }
                            },
                        )
                    } else {
                        // Back stack of visited screens. Persisted across config
                        // changes so we never lose the user's place.
                        val backStack = rememberSaveable(
                        saver = listSaver(
                            save = { stack -> stack.map { it.name } },
                            restore = { names ->
                                mutableStateListOf(*names.map { Screen.valueOf(it) }.toTypedArray())
                            }
                        )
                    ) {
                        when {
                            startOnFiles -> mutableStateListOf(Screen.HOME, Screen.FILES)
                            startOnSend -> mutableStateListOf(Screen.HOME, Screen.SEND)
                            else -> mutableStateListOf(Screen.HOME)
                        }
                    }

                    /** Push a screen, ignoring accidental duplicates of the top. */
                    fun open(screen: Screen) {
                        if (backStack.lastOrNull() != screen) backStack.add(screen)
                    }

                    /** Pop one level. Returns false when already at the root. */
                    fun back(): Boolean {
                        if (backStack.size <= 1) return false
                        backStack.removeAt(backStack.lastIndex)
                        return true
                    }

                    var showExitConfirmation by rememberSaveable { mutableStateOf(false) }
                    val exitScope = rememberCoroutineScope()
                    // Back navigates normally inside the app; from Home it asks
                    // before stopping the receiver and interrupting transfers.
                    BackHandler(enabled = true) {
                        if (backStack.size > 1) back() else showExitConfirmation = true
                    }

                    // React to "open file manager" intents arriving while alive.
                    LaunchedEffect(fileNavSignal.value) {
                        if (fileNavSignal.value > 0) open(Screen.FILES)
                    }

                    // React to "send" intents arriving while alive.
                    LaunchedEffect(sendNavSignal.value) {
                        if (sendNavSignal.value > 0) open(Screen.SEND)
                    }

                    val current = backStack.last()
                    val receiveSessions by LocalSendCore.receive.sessionFlow.collectAsState()
                    val sendSessions by LocalSendCore.send.sessionFlow.collectAsState()
                    val activeTransferCount = (receiveSessions + sendSessions).count {
                        it.status == TransferStatus.PENDING || it.status == TransferStatus.IN_PROGRESS
                    }

                    // Completion feedback belongs to the activity, not one
                    // screen: a receive can finish while the user is browsing
                    // files, and a send finishes on the Send screen.
                    var resultPrompt by remember { mutableStateOf<TransferSession?>(null) }
                    var showResultPrompt by remember { mutableStateOf(false) }
                    var completionTrackingReady by remember { mutableStateOf(false) }
                    val promptedSessions = remember(prefs) {
                        prefs.getStringSet("completion_prompts_shown", emptySet())?.toMutableSet()
                            ?: mutableSetOf()
                    }
                    // Suppress completions that were already waiting when this
                    // activity was first composed. Otherwise reopening the app
                    // can replay old result cards one after another.
                    LaunchedEffect(Unit) {
                        val alreadyFinished = (receiveSessions + sendSessions)
                            .filter {
                                it.status in setOf(
                                    TransferStatus.COMPLETED,
                                    TransferStatus.FAILED,
                                    TransferStatus.INCOMPLETE,
                                )
                            }
                            .mapTo(HashSet()) { it.sessionId }
                        if (alreadyFinished.isNotEmpty()) {
                            promptedSessions += alreadyFinished
                            prefs.edit()
                                .putStringSet("completion_prompts_shown", promptedSessions.toSet())
                                .apply()
                        }
                        completionTrackingReady = true
                    }
                    LaunchedEffect(
                        receiveSessions,
                        sendSessions,
                        resultPrompt,
                        completionTrackingReady,
                    ) {
                        if (!completionTrackingReady || resultPrompt != null) return@LaunchedEffect
                        val finished = (receiveSessions + sendSessions).filter {
                            it.status in setOf(
                                TransferStatus.COMPLETED,
                                TransferStatus.FAILED,
                                TransferStatus.INCOMPLETE,
                            ) && it.sessionId !in promptedSessions
                        }
                        if (finished.isNotEmpty()) {
                            // Several sessions can settle in the same frame
                            // (for example a sender retry or a batch of files).
                            // Consume all of them and show one card for the
                            // newest, instead of stacking duplicate popups.
                            promptedSessions += finished.map { it.sessionId }
                            if (promptedSessions.size > 100) {
                                promptedSessions.firstOrNull()?.let(promptedSessions::remove)
                            }
                            prefs.edit()
                                .putStringSet("completion_prompts_shown", promptedSessions.toSet())
                                .apply()
                            resultPrompt = finished.maxByOrNull { it.startedAt }
                            showResultPrompt = true
                        }
                    }
                    LaunchedEffect(showResultPrompt, resultPrompt?.sessionId) {
                        if (!showResultPrompt && resultPrompt != null) {
                            delay(if (simpleUi) 0L else POPUP_EXIT_DURATION_MS.toLong())
                            resultPrompt = null
                        }
                    }
                    LaunchedEffect(current) {
                        FirebaseEvents.track("screen_opened", "screen_name" to current.name.lowercase())
                    }
                    DisposableEffect(current, lifecycle) {
                        var enteredAt = 0L
                        fun beginTiming() {
                            if (enteredAt == 0L) enteredAt = SystemClock.elapsedRealtime()
                        }
                        fun finishTiming() {
                            if (enteredAt == 0L) return
                            val elapsed = (SystemClock.elapsedRealtime() - enteredAt).coerceAtLeast(0L)
                            FirebaseEvents.track(
                                "screen_time",
                                "screen_name" to current.name.lowercase(),
                                "duration_seconds" to (elapsed / 1_000L),
                            )
                            enteredAt = 0L
                        }
                        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                            when (event) {
                                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> beginTiming()
                                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> finishTiming()
                                else -> Unit
                            }
                        }
                        lifecycle.addObserver(observer)
                        if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                            beginTiming()
                        }
                        onDispose {
                            finishTiming()
                            lifecycle.removeObserver(observer)
                        }
                    }
                    AnimatedContent(
                        targetState = current,
                        modifier = Modifier.fillMaxSize(),
                        transitionSpec = {
                            if (simpleUi) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else {
                            // Forward and back mirror each other, so the motion
                            // always tells the user which way they just went.
                            val forward = targetState.depth >= initialState.depth
                            val direction = if (forward) 1 else -1
                            val enter = slideInHorizontally(
                                animationSpec = spring(
                                    dampingRatio = MotionTokens.ScreenSpringDampingRatio,
                                    stiffness = MotionTokens.ScreenSpringStiffness,
                                ),
                            ) { width -> direction * width / MotionTokens.ScreenSlideDivisor } +
                                fadeIn(tween(MotionTokens.ComponentEnterMs))
                            val exit = slideOutHorizontally(
                                animationSpec = spring(
                                    dampingRatio = MotionTokens.ScreenSpringDampingRatio,
                                    stiffness = MotionTokens.ScreenSpringStiffness,
                                ),
                            ) { width -> -direction * width / MotionTokens.ScreenSlideDivisor } +
                                fadeOut(tween(MotionTokens.ComponentExitMs))
                            enter togetherWith exit
                            }
                        },
                        label = "screen"
                    ) { screen ->
                        when (screen) {
                            Screen.HOME -> HomeScreen(
                                onNavigateToFiles = { received ->
                                    filesStartReceived.value = received
                                    open(Screen.FILES)
                                },
                                onNavigateToSettings = { open(Screen.SETTINGS) },
                                onNavigateToSend = {
                                    sendTargetId.value = null
                                    sendTargetPeer.value = null
                                    sendInitialFiles.value = emptyList()
                                    open(Screen.SEND)
                                },
                                onConnectWithCode = { open(Screen.CONNECT) },
                                onSendToDevice = { peerId ->
                                    sendTargetId.value = peerId
                                    sendTargetPeer.value = null
                                    sendInitialFiles.value = emptyList()
                                    open(Screen.SEND)
                                },
                            )
                            Screen.SETTINGS -> SettingsScreen(onBack = { back() })
                            Screen.FILES -> FileManagerScreen(
                                onBack = {
                                    back()
                                    filesStartReceived.value = false
                                    fileReceivedSignal.intValue = 0
                                },
                                startInReceived = filesStartReceived.value,
                                openReceivedSignal = fileReceivedSignal.intValue,
                                onReceivedSignalHandled = { fileReceivedSignal.intValue = 0 },
                                onSendFiles = { files ->
                                    sendTargetId.value = null
                                    sendTargetPeer.value = null
                                    sendInitialFiles.value = files.map { it.absolutePath }
                                    open(Screen.SEND)
                                },
                            )
                            Screen.SEND -> SendScreen(
                                onBack = {
                                    back()
                                    sendTargetId.value = null
                                    sendTargetPeer.value = null
                                    sendInitialFiles.value = emptyList()
                                },
                                initialPeerId = sendTargetId.value,
                                initialPeer = sendTargetPeer.value,
                                initialFiles = sendInitialFiles.value,
                            )
                            Screen.CONNECT -> ConnectCodeScreen(
                                onBack = { back() },
                                onPeerResolved = { peer ->
                                    sendTargetId.value = null
                                    sendTargetPeer.value = peer
                                    // Replace the code screen so Back from Send returns Home.
                                    backStack.removeAt(backStack.lastIndex)
                                    open(Screen.SEND)
                                },
                            )
                        }
                    }
                    TransferResultPopup(
                        result = resultPrompt,
                        // Exit confirmation owns the window when open; the
                        // result returns after it is dismissed.
                        visible = showResultPrompt && !showExitConfirmation,
                        onDismiss = { showResultPrompt = false },
                        onViewReceivedFiles = {
                            exitScope.launch {
                                delay(if (simpleUi) 0L else POPUP_EXIT_DURATION_MS.toLong())
                                if (backStack.lastOrNull() == Screen.FILES) {
                                    fileReceivedSignal.intValue++
                                } else {
                                    filesStartReceived.value = true
                                    open(Screen.FILES)
                                }
                            }
                        },
                    )
                    AnimatedPopupDialog(
                        visible = showExitConfirmation,
                        onDismissRequest = { showExitConfirmation = false },
                    ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                colors = SurfaceDefaults.colors(containerColor = AppTheme.colors.card),
                            ) {
                                Column(Modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Text(
                                        stringResource(R.string.exit_confirmation_title),
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AppTheme.colors.textPrimary,
                                    )
                                    Text(
                                        text = if (activeTransferCount > 0) {
                                            stringResource(R.string.exit_confirmation_active, activeTransferCount)
                                        } else {
                                            stringResource(R.string.exit_confirmation_idle)
                                        },
                                        fontSize = 15.sp,
                                        color = AppTheme.colors.textSecondary,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        TvButton(
                                            label = stringResource(R.string.exit_cancel),
                                            onClick = { showExitConfirmation = false },
                                        )
                                        TvButton(
                                            label = stringResource(R.string.exit_confirm),
                                            primary = true,
                                            onClick = {
                                                showExitConfirmation = false
                                                exitScope.launch {
                                                    delay(if (simpleUi) 0L else POPUP_EXIT_DURATION_MS.toLong())
                                                    LocalSendCore.send.cancelAll()
                                                    LocalSendService.stop(this@MainActivity)
                                                    finish()
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                    }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.requestsFileManager()) fileNavSignal.value++
        if (intent.requestsSend()) {
            sendTargetId.value = null
            sendTargetPeer.value = null
            sendInitialFiles.value = emptyList()
            sendNavSignal.value++
        }
    }

    override fun onResume() {
        super.onResume()
        // Ensure service is running while app is visible — but not before
        // first-timers have finished the onboarding.
        val onboarded = getSharedPreferences("localsend_prefs", MODE_PRIVATE)
            .getBoolean("first_launch_done", false)
        val receiveEnabled = getSharedPreferences("localsend_prefs", MODE_PRIVATE)
            .getBoolean("receive_enabled", true)
        if (onboarded && receiveEnabled && !LocalSendService.isRunning.get()) {
            LocalSendService.start(this)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        // Asked exactly once. If it is denied, transfers still work and the
        // user can grant it later in system settings — re-prompting on every
        // launch is the nagging that gets apps uninstalled.
        val prefs = getSharedPreferences("localsend_prefs", MODE_PRIVATE)
        if (prefs.getBoolean("notif_permission_asked", false)) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            prefs.edit().putBoolean("notif_permission_asked", true).apply()
            FirebaseEvents.track("permission_requested", "permission" to "notifications")
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    /**
     * Asks for file access on launch — once.
     *
     * If the user denies, nothing breaks: the File Manager shows a banner that
     * explains why the permission is wanted and offers it again in one press
     * (or deep-links to app settings when the system won't re-prompt). That
     * banner is the "show why we need it" step; this launch prompt is just the
     * first, easiest offer.
     */
    private fun requestStoragePermissionIfNeeded() {
        val prefs = getSharedPreferences("localsend_prefs", MODE_PRIVATE)
        if (prefs.getBoolean("storage_permission_asked", false)) return
        if (!StorageAccess.hasBasicAccess(this)) {
            prefs.edit().putBoolean("storage_permission_asked", true).apply()
            FirebaseEvents.track("permission_requested", "permission" to "storage_basic")
            storagePermLauncher.launch(StorageAccess.basicPermissions())
        }
    }
}

/**
 * True when this intent came from an entry point that wants the File Manager
 * opened. Covers both the AppFunctions extra ("navigate_to") and the
 * notification actions ("open_files").
 */
private fun Intent.requestsFileManager(): Boolean =
    getStringExtra("navigate_to") == "files" || getBooleanExtra("open_files", false)

/** True when this intent wants the send flow opened (AppFunctions / Send tile). */
private fun Intent.requestsSend(): Boolean =
    getStringExtra("navigate_to") == "send"
