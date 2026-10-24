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


    // Permission launcher for API 33+ POST_NOTIFICATIONS
    internal val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> FirebaseEvents.track("permission_result", "permission" to "notifications", "granted" to granted) }

    // Storage/file access for the file manager and the send flow.
    internal val storagePermLauncher = registerForActivityResult(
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
            MainAppContent(
                activity = this@MainActivity,
                lifecycle = lifecycle,
                prefs = prefs,
                startOnFiles = startOnFiles,
                startOnSend = startOnSend,
                fileNavSignal = fileNavSignal,
                sendNavSignal = sendNavSignal,
                sendTargetId = sendTargetId,
                filesStartReceived = filesStartReceived,
            )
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
}
