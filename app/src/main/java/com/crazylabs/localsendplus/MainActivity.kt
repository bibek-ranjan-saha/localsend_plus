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
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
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
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.crazylabs.localsendplus.service.LocalSendService
import com.crazylabs.localsendplus.core.FirebaseEvents
import com.crazylabs.localsendplus.ui.components.AppBackground
import com.crazylabs.localsendplus.ui.files.FileManagerScreen
import com.crazylabs.localsendplus.ui.files.StorageAccess
import com.crazylabs.localsendplus.ui.home.HomeScreen
import com.crazylabs.localsendplus.ui.onboarding.OnboardingScreen
import com.crazylabs.localsendplus.ui.send.SendScreen
import com.crazylabs.localsendplus.ui.settings.SettingsScreen
import com.crazylabs.localsendplus.ui.theme.LocalSendPlusTheme
import com.crazylabs.localsendplus.ui.theme.ThemeController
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

    /** True when the file manager should open directly in the received folder. */
    private val filesStartReceived = mutableStateOf(false)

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
        super.onCreate(savedInstanceState)

        requestNotificationPermissionIfNeeded()
        requestStoragePermissionIfNeeded()

        val prefs = getSharedPreferences("localsend_prefs", MODE_PRIVATE)
        val firstLaunchDone = prefs.getBoolean("first_launch_done", false)
        FirebaseEvents.track("onboarding_state", "state" to if (firstLaunchDone) "already_completed" else "shown")

        // Returning user — re-start service automatically. First-timers meet the
        // onboarding first; the service starts when they finish it.
        if (!LocalSendService.isRunning.get() && firstLaunchDone) {
            LocalSendService.start(this)
        }

        // An AI assistant / notification may have asked us to open a specific tab
        val startOnFiles = intent?.requestsFileManager() == true
        val startOnSend = intent?.requestsSend() == true

        setContent {
            LocalSendPlusTheme {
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

                    // System back: pop while we have somewhere to go, otherwise
                    // let the platform handle it (which exits the app from Home).
                    BackHandler(enabled = backStack.size > 1) { back() }

                    // React to "open file manager" intents arriving while alive.
                    LaunchedEffect(fileNavSignal.value) {
                        if (fileNavSignal.value > 0) open(Screen.FILES)
                    }

                    // React to "send" intents arriving while alive.
                    LaunchedEffect(sendNavSignal.value) {
                        if (sendNavSignal.value > 0) open(Screen.SEND)
                    }

                    val current = backStack.last()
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
                                animationSpec = spring(dampingRatio = 0.9f, stiffness = 420f),
                            ) { width -> direction * width / 16 } +
                                fadeIn(tween(190))
                            val exit = slideOutHorizontally(
                                animationSpec = spring(dampingRatio = 1f, stiffness = 500f),
                            ) { width -> -direction * width / 20 } +
                                fadeOut(tween(150))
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
                                    open(Screen.SEND)
                                },
                                onSendToDevice = { peerId ->
                                    sendTargetId.value = peerId
                                    open(Screen.SEND)
                                },
                            )
                            Screen.SETTINGS -> SettingsScreen(onBack = { back() })
                            Screen.FILES -> FileManagerScreen(
                                onBack = {
                                    back()
                                    filesStartReceived.value = false
                                },
                                startInReceived = filesStartReceived.value,
                            )
                            Screen.SEND -> SendScreen(
                                onBack = {
                                    back()
                                    sendTargetId.value = null
                                },
                                initialPeerId = sendTargetId.value,
                            )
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
            sendNavSignal.value++
        }
    }

    override fun onResume() {
        super.onResume()
        // Ensure service is running while app is visible — but not before
        // first-timers have finished the onboarding.
        val onboarded = getSharedPreferences("localsend_prefs", MODE_PRIVATE)
            .getBoolean("first_launch_done", false)
        if (onboarded && !LocalSendService.isRunning.get()) {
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
