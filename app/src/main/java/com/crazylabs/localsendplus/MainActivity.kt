package com.crazylabs.localsendplus

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.crazylabs.localsendplus.core.FirebaseEvents
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.service.LocalSendService
import com.crazylabs.localsendplus.ui.components.AppBackground
import com.crazylabs.localsendplus.ui.files.StorageAccess
import com.crazylabs.localsendplus.ui.onboarding.OnboardingScreen
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.LocalSendPlusTheme
import com.crazylabs.localsendplus.ui.theme.ThemeController
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        FirebaseEvents.track("permission_result", "permission" to "notifications", "granted" to granted)
        requestStartupPermission()
    }

    private val localNetworkPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        FirebaseEvents.track("permission_result", "permission" to "local_network", "granted" to granted)
        refreshLocalNetworkAccess()
        requestStartupPermission()
    }

    private var hadLocalNetworkAccess = false

    private val storagePermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { results -> FirebaseEvents.track("permission_result", "permission" to "storage_basic", "granted" to results.values.all { it }) }

    private val fileNavSignal = mutableIntStateOf(0)
    private val sendNavSignal = mutableIntStateOf(0)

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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            enableEdgeToEdge(
                navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            )
        } else {
            enableEdgeToEdge()
        }
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        hadLocalNetworkAccess = hasLocalNetworkAccess()
        requestStartupPermission()

        val prefs = getSharedPreferences("localsend_prefs", MODE_PRIVATE)
        val firstLaunchDone = prefs.getBoolean("first_launch_done", false)
        FirebaseEvents.track("onboarding_state", "state" to if (firstLaunchDone) "already_completed" else "shown")

        if (!LocalSendService.isRunning.get() && firstLaunchDone && prefs.getBoolean("receive_enabled", true)) {
            LocalSendService.start(this)
        }

        LocalSendCore.startFinderStorage()

        val startOnFiles = intent?.requestsFileManager() == true
        val startOnSend = intent?.requestsSend() == true

        setContent {
            LocalSendPlusTheme {
                val lightSystemBars = AppTheme.colors.isLight
                SideEffect {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        window.isNavigationBarContrastEnforced = false
                    }
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = lightSystemBars
                        isAppearanceLightNavigationBars = lightSystemBars
                    }
                }

                val simpleUi = ThemeController.config.collectAsState().value.simpleUi
                AppBackground {
                    var showOnboarding by rememberSaveable {
                        mutableStateOf(!prefs.getBoolean("first_launch_done", false))
                    }

                    if (showOnboarding) {
                        LaunchedEffect(Unit) { FirebaseEvents.track("screen_opened", "screen_name" to "onboarding") }
                        TrackScreenTime("onboarding", this@MainActivity)
                        Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
                            OnboardingScreen(
                                onFinish = {
                                    FirebaseEvents.track("onboarding_completed")
                                    prefs.edit().putBoolean("first_launch_done", true).apply()
                                    showOnboarding = false
                                    if (!LocalSendService.isRunning.get()) LocalSendService.start(this@MainActivity)
                                },
                            )
                        }
                    } else {
                        MainContentHost(
                            prefs = prefs,
                            lifecycleOwner = this@MainActivity,
                            startOnFiles = startOnFiles,
                            startOnSend = startOnSend,
                            simpleUi = simpleUi,
                            fileNavSignal = fileNavSignal,
                            sendNavSignal = sendNavSignal,
                            onExitApp = {
                                LocalSendCore.send.cancelAll()
                                LocalSendCore.receive.cancelAll()
                                LocalSendService.stop(this@MainActivity)
                                LocalSendCore.stop(stopFinderStorage = true)
                                finishAndRemoveTask()
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.requestsFileManager()) fileNavSignal.intValue++
        if (intent.requestsSend()) sendNavSignal.intValue++
    }

    override fun onResume() {
        super.onResume()
        if (isFinishing || isDestroyed) return
        refreshLocalNetworkAccess()
        val prefs = getSharedPreferences("localsend_prefs", MODE_PRIVATE)
        if (prefs.getBoolean("first_launch_done", false) && prefs.getBoolean("receive_enabled", true) && !LocalSendService.isRunning.get()) {
            LocalSendService.start(this)
        }
    }

    private fun hasLocalNetworkAccess(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED

    private fun refreshLocalNetworkAccess() {
        val allowed = hasLocalNetworkAccess()
        if (allowed && !hadLocalNetworkAccess && LocalSendService.isRunning.get()) {
            LocalSendCore.refreshDiscovery()
        }
        hadLocalNetworkAccess = allowed
    }

    private fun requestStartupPermission() {
        val prefs = getSharedPreferences("localsend_prefs", MODE_PRIVATE)
        if (!hasLocalNetworkAccess() && !prefs.getBoolean("local_network_permission_asked", false)) {
            prefs.edit().putBoolean("local_network_permission_asked", true).apply()
            FirebaseEvents.track("permission_requested", "permission" to "local_network")
            localNetworkPermLauncher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !prefs.getBoolean("notif_permission_asked", false) &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            prefs.edit().putBoolean("notif_permission_asked", true).apply()
            FirebaseEvents.track("permission_requested", "permission" to "notifications")
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        requestStoragePermissionIfNeeded()
    }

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

private fun Intent.requestsFileManager(): Boolean =
    getStringExtra("navigate_to") == "files" || getBooleanExtra("open_files", false)

private fun Intent.requestsSend(): Boolean =
    getStringExtra("navigate_to") == "send"
