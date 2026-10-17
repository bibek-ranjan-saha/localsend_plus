package com.crazylabs.localsendplus

import android.app.Application
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.notification.NotificationHelper
import com.crazylabs.localsendplus.ui.theme.ThemeController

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

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannels(this)
        ThemeController.init(this)
        LocalSendCore.init(this)
    }
}