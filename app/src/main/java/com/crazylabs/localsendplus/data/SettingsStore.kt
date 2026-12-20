package com.crazylabs.localsendplus.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.SharedPreferences
import android.os.Build
import android.os.Environment
import com.crazylabs.localsendplus.data.files.SharedDownload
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

    /** Whether the user currently wants the receiver service running. */
    var receiveEnabled: Boolean
        get() = prefs.getBoolean(KEY_RECEIVE_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_RECEIVE_ENABLED, value).apply()

    var notifyIncoming: Boolean
        get() = prefs.getBoolean(KEY_NOTIFY_INCOMING, true)
        set(value) = prefs.edit().putBoolean(KEY_NOTIFY_INCOMING, value).apply()

    var notifyComplete: Boolean
        get() = prefs.getBoolean(KEY_NOTIFY_COMPLETE, true)
        set(value) = prefs.edit().putBoolean(KEY_NOTIFY_COMPLETE, value).apply()

    var notifyIncomplete: Boolean
        get() = prefs.getBoolean(KEY_NOTIFY_INCOMPLETE, true)
        set(value) = prefs.edit().putBoolean(KEY_NOTIFY_INCOMPLETE, value).apply()

    // ── Files ─────────────────────────────────────────────────────────────────

    var fileManagerGridView: Boolean
        get() = prefs.getBoolean(KEY_FILE_MANAGER_GRID_VIEW, false)
        set(value) = prefs.edit().putBoolean(KEY_FILE_MANAGER_GRID_VIEW, value).apply()

    @Suppress("DEPRECATION")
    val publicReceiveDirectory: File
        get() = File(Environment.getExternalStorageDirectory(), SharedDownload.relativePath)

    val legacyReceiveDirectory: File
        get() = appContext.getExternalFilesDir("LocalSend") ?: File(appContext.filesDir, "LocalSend")

    val receivesThroughMediaStore: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && savePathOverride.isNullOrBlank()

    internal fun createSharedDownload(displayName: String, mimeType: String): SharedDownload? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && receivesThroughMediaStore) {
            SharedDownload.create(appContext, displayName, mimeType)
        } else null

    val saveDirectory: File
        get() {
            val custom = savePathOverride
            if (!custom.isNullOrBlank()) return File(custom)
            val canWriteShared = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ||
                appContext.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
            return if (canWriteShared) publicReceiveDirectory else legacyReceiveDirectory
        }

    /** MediaStore creates the shared folder with its first insertion. */
    fun prepareSaveDirectory(): File = saveDirectory.apply { if (!receivesThroughMediaStore) mkdirs() }

    var savePathOverride: String?
        get() = prefs.getString(KEY_SAVE_PATH, null)
        set(value) = prefs.edit().putString(KEY_SAVE_PATH, value).apply()

    fun receiveDirectories(primary: File = saveDirectory): List<File> =
        listOf(primary, legacyReceiveDirectory).distinct()

    /** Skip SHA-256 checksum verification on receive for faster transfers on trusted LANs. */
    var skipChecksumVerification: Boolean
        get() = prefs.getBoolean(KEY_SKIP_CHECKSUM, false)
        set(value) = prefs.edit().putBoolean(KEY_SKIP_CHECKSUM, value).apply()

    var firstLaunchDone: Boolean
        get() = prefs.getBoolean(KEY_FIRST_LAUNCH, false)
        set(value) = prefs.edit().putBoolean(KEY_FIRST_LAUNCH, value).apply()

    /** Mobile-only: shares readable storage with macOS Finder over HTTPS WebDAV. */
    var finderStorageEnabled: Boolean
        get() = prefs.getBoolean(KEY_FINDER_STORAGE_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_FINDER_STORAGE_ENABLED, value).apply()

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
        private const val KEY_RECEIVE_ENABLED = "receive_enabled"
        private const val KEY_NOTIFY_INCOMING = "notify_incoming"
        private const val KEY_NOTIFY_COMPLETE = "notify_complete"
        private const val KEY_NOTIFY_INCOMPLETE = "notify_incomplete"
        private const val KEY_FILE_MANAGER_GRID_VIEW = "file_manager_grid_view"
        private const val KEY_SAVE_PATH = "save_path"
        private const val KEY_FIRST_LAUNCH = "first_launch_done"
        private const val KEY_SKIP_CHECKSUM = "skip_checksum_verification"
        private const val KEY_FINDER_STORAGE_ENABLED = "finder_storage_enabled"
    }
}
