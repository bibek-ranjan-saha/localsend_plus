package com.crazylabs.localsendplus.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.crazylabs.localsendplus.data.model.DeviceInfo
import java.io.File
import java.util.UUID

/**
 * Single source of truth for user preferences and this device's identity.
 *
 * Uses SharedPreferences rather than DataStore on purpose: reads are synchronous
 * and allocation-free, which matters when they happen inside a broadcast receiver
 * or an HTTP request thread on a slow TV. Values are tiny and written rarely.
 */
class SettingsStore(private val appContext: Context) {

    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // ── Identity ──────────────────────────────────────────────────────────────

    /** Stable per-install identifier. Generated once and never changes. */
    val fingerprint: String
        get() = prefs.getString(KEY_FINGERPRINT, null) ?: run {
            val generated = UUID.randomUUID().toString().replace("-", "")
            prefs.edit().putString(KEY_FINGERPRINT, generated).apply()
            generated
        }

    var deviceName: String
        get() = prefs.getString(KEY_DEVICE_NAME, null) ?: defaultDeviceName()
        set(value) = prefs.edit().putString(KEY_DEVICE_NAME, value).apply()

    /** The protocol view of this device, shared with every peering node. */
    fun deviceInfo(): DeviceInfo = DeviceInfo(
        alias = deviceName,
        deviceModel = Build.MODEL ?: "Android TV",
        deviceType = "tv",
        fingerprint = fingerprint,
        protocol = "http",
        download = true,
    )

    // ── Behaviour ─────────────────────────────────────────────────────────────

    var autoAccept: Boolean
        get() = prefs.getBoolean(KEY_AUTO_ACCEPT, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_ACCEPT, value).apply()

    var startOnBoot: Boolean
        get() = prefs.getBoolean(KEY_START_ON_BOOT, false)
        set(value) = prefs.edit().putBoolean(KEY_START_ON_BOOT, value).apply()

    var notifyIncoming: Boolean
        get() = prefs.getBoolean(KEY_NOTIFY_INCOMING, true)
        set(value) = prefs.edit().putBoolean(KEY_NOTIFY_INCOMING, value).apply()

    var notifyComplete: Boolean
        get() = prefs.getBoolean(KEY_NOTIFY_COMPLETE, true)
        set(value) = prefs.edit().putBoolean(KEY_NOTIFY_COMPLETE, value).apply()

    var notifyIncomplete: Boolean
        get() = prefs.getBoolean(KEY_NOTIFY_INCOMPLETE, true)
        set(value) = prefs.edit().putBoolean(KEY_NOTIFY_INCOMPLETE, value).apply()

    /** Last folder the user browsed in the File Manager (session convenience). */
    var lastFolder: String?
        get() = prefs.getString(KEY_LAST_FOLDER, null)
        set(value) = prefs.edit().putString(KEY_LAST_FOLDER, value).apply()

    // ── Files ─────────────────────────────────────────────────────────────────

    /**
     * Where received files land.
     *
     * Defaults to the app-specific external directory, which needs no storage
     * permission on any API level and is always writable — critical for a
     * receiver that must work unattended on a TV. Users can point it elsewhere
     * in Settings.
     */
    val saveDirectory: File
        get() {
            val custom = prefs.getString(KEY_SAVE_PATH, null)
            if (!custom.isNullOrBlank()) return File(custom)
            val external = appContext.getExternalFilesDir("LocalSend")
            return external ?: File(appContext.filesDir, "LocalSend")
        }

    var savePathOverride: String?
        get() = prefs.getString(KEY_SAVE_PATH, null)
        set(value) = prefs.edit().putString(KEY_SAVE_PATH, value).apply()

    var firstLaunchDone: Boolean
        get() = prefs.getBoolean(KEY_FIRST_LAUNCH, false)
        set(value) = prefs.edit().putBoolean(KEY_FIRST_LAUNCH, value).apply()

    private fun defaultDeviceName(): String {
        val model = Build.MODEL
        return if (model.isNullOrBlank()) "Android TV" else model
    }

    companion object {
        const val PREFS_NAME = "localsend_prefs"

        private const val KEY_FINGERPRINT = "fingerprint"
        private const val KEY_DEVICE_NAME = "device_name"
        private const val KEY_AUTO_ACCEPT = "auto_accept"
        private const val KEY_START_ON_BOOT = "start_on_boot"
        private const val KEY_NOTIFY_INCOMING = "notify_incoming"
        private const val KEY_NOTIFY_COMPLETE = "notify_complete"
        private const val KEY_NOTIFY_INCOMPLETE = "notify_incomplete"
        private const val KEY_SAVE_PATH = "save_path"
        private const val KEY_LAST_FOLDER = "last_folder"
        private const val KEY_FIRST_LAUNCH = "first_launch_done"
    }
}
