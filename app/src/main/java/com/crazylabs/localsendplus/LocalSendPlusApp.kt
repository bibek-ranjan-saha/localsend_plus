package com.crazylabs.localsendplus

import android.app.Application
import android.content.ComponentCallbacks2
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.core.FirebaseDiagnostics
import com.crazylabs.localsendplus.core.FirebaseEvents
import com.crazylabs.localsendplus.notification.NotificationHelper
import com.crazylabs.localsendplus.ui.files.FileThumbnails
import com.crazylabs.localsendplus.ui.theme.ThemeController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Application class - minimal initialisation to keep startup fast on slow TV hardware.
 *
 * Initialisation order:
 * 1. Notification channels (must be registered before any notification can appear)
 * 2. Appearance preferences (theme mode / accent / language — read synchronously,
 *    it is one small SharedPreferences read and avoids a flash of the wrong theme)
 * 3. Core graph (settings, protocol client/server — created lazily, no I/O yet)
 */
class LocalSendPlusApp : Application() {

    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        FirebaseEvents.initialize(applicationContext)
        FirebaseEvents.track("app_opened")
        FirebaseDiagnostics.log("Application startup")
        NotificationHelper.createChannels(this)
        ThemeController.init(this)
        FirebaseDiagnostics.log(
            "Preferences loaded: theme=${ThemeController.config.value.themeMode.key}, " +
                "accent=${ThemeController.config.value.accent.key}, " +
                "language=${ThemeController.config.value.languageTag ?: "system"}"
        )
        FirebaseEvents.track(
            "app_preferences_loaded",
            "theme" to ThemeController.config.value.themeMode.key,
            "accent" to ThemeController.config.value.accent.key,
            "language" to (ThemeController.config.value.languageTag ?: "system"),
        )
        LocalSendCore.init(this)
        // Resolve the storage manager and create the receive folder before the
        // first screen asks for it, without putting either on the main thread.
        backgroundScope.launch { LocalSendCore.settings.prepareSaveDirectory() }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            FileThumbnails.clear()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        FileThumbnails.clear()
    }
}
