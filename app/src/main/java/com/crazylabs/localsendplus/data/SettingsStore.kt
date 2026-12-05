package com.crazylabs.localsendplus.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Environment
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

    /**
     * The save location is consulted from several screens and from the HTTP
     * receive server. Resolve it once (and create it on an IO thread at app
     * start) instead of asking the storage manager every time a screen opens.
     */
    @Volatile
    private var cachedSaveDirectory: File? = null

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

    /** Whether the user currently wants the receiver service running. */
    var receiveEnabled: Boolean
        get() = prefs.getBoolean(KEY_RECEIVE_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_RECEIVE_ENABLED, value).apply()

    /**
     * Trusted network: skip the SHA-256 check some senders request. Saves a
     * full re-read of every file, which is slow on low-end TV storage.
     */
    var skipVerification: Boolean
        get() = prefs.getBoolean(KEY_SKIP_VERIFICATION, false)
        set(value) = prefs.edit().putBoolean(KEY_SKIP_VERIFICATION, value).apply()

    /**
     * When files land in the app's private folder, also copy them into the
     * shared Movies/Music/Pictures/Downloads so other apps can open them.
     * Turning it off avoids a second full copy (time and storage).
     */
    var publishSharedCopy: Boolean
        get() = prefs.getBoolean(KEY_PUBLISH_SHARED_COPY, true)
        set(value) = prefs.edit().putBoolean(KEY_PUBLISH_SHARED_COPY, value).apply()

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
     * Prefer shared Downloads when Android grants all-files access so received
     * media is visible to other apps. Fall back to the app folder otherwise.
     */
    val saveDirectory: File
        get() = cachedSaveDirectory ?: synchronized(this) {
            cachedSaveDirectory ?: resolveSaveDirectory().also { cachedSaveDirectory = it }
        }

    /** Resolve and create the receive folder. Call from a background scope. */
    fun prepareSaveDirectory(): File = saveDirectory.apply { mkdirs() }

    fun invalidateSaveDirectory() {
        cachedSaveDirectory = null
    }

    private fun resolveSaveDirectory(): File {
        val custom = prefs.getString(KEY_SAVE_PATH, null)
        if (!custom.isNullOrBlank()) return File(custom)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()) {
            @Suppress("DEPRECATION")
            return File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "LocalSend",
            )
        }
        val external = appContext.getExternalFilesDir("LocalSend")
        return external ?: File(appContext.filesDir, "LocalSend")
    }

    var savePathOverride: String?
        get() = prefs.getString(KEY_SAVE_PATH, null)
        set(value) {
            prefs.edit().putString(KEY_SAVE_PATH, value).apply()
            cachedSaveDirectory = null
        }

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
        private const val KEY_SKIP_VERIFICATION = "skip_verification"
        private const val KEY_PUBLISH_SHARED_COPY = "publish_shared_copy"
        private const val KEY_START_ON_BOOT = "start_on_boot"
        private const val KEY_RECEIVE_ENABLED = "receive_enabled"
        private const val KEY_NOTIFY_INCOMING = "notify_incoming"
        private const val KEY_NOTIFY_COMPLETE = "notify_complete"
        private const val KEY_NOTIFY_INCOMPLETE = "notify_incomplete"
        private const val KEY_SAVE_PATH = "save_path"
        private const val KEY_LAST_FOLDER = "last_folder"
        private const val KEY_FIRST_LAUNCH = "first_launch_done"
    }
}
