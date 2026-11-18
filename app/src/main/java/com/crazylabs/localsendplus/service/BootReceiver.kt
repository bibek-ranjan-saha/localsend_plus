package com.crazylabs.localsendplus.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences

/**
 * Starts the receive service after device boot — only if the user
 * previously had it enabled. Never auto-starts by default on first run.
 *
 * Uses SharedPreferences (not DataStore) to avoid coroutine overhead
 * in a BroadcastReceiver's limited execution window.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        val prefs: SharedPreferences =
            context.getSharedPreferences("localsend_prefs", Context.MODE_PRIVATE)

        // Only auto-start if user explicitly enabled "start on boot"
        if (prefs.getBoolean("start_on_boot", false)) {
            LocalSendService.start(context)
        }
    }
}
