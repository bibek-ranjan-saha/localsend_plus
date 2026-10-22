package com.crazylabs.localsendplus.ui.files

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * Storage access, in one place.
 *
 * Android's storage rules changed three times across our range (API 24–36):
 * - API 24–28: one `READ_EXTERNAL_STORAGE` covers shared storage.
 * - API 29–32: same permission, but scoped storage hides most of shared
 *   storage; listing the external root needs all-files access.
 * - API 33+: granular media permissions replace the blanket one, and the
 *   external root still needs all-files access.
 *
 * So there are two levels: *basic* (media, requested in-app) and *full*
 * (every folder, granted in system settings). The File Manager always works —
 * received files live in our own folder — and shows a banner offering each
 * missing level, instead of failing silently or demanding everything up front.
 */
object StorageAccess {

    /** Permissions requested with the standard runtime dialog. */
    fun basicPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO,
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

    fun hasBasicAccess(context: Context): Boolean =
        basicPermissions().all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }

    /**
     * True when browsing the whole shared storage needs the all-files access
     * screen. Below API 30 the blanket read permission is enough.
     */
    fun needsFullAccess(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            !Environment.isExternalStorageManager()

    fun hasFullAccess(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            hasBasicAccess(context)
        }

    /** Opens this app's all-files-access page, with a safe fallback. */
    fun openFullAccessSettings(context: Context) {
        val appSettings = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val generalSettings = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val appDetails = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        // Some Android TV 11 Settings builds do not implement the per-app
        // all-files page. Try the system list, then at least open app details.
        if (runCatching { context.startActivity(appSettings); true }.getOrDefault(false)) return
        if (runCatching { context.startActivity(generalSettings); true }.getOrDefault(false)) return
        runCatching { context.startActivity(appDetails) }
    }

    /** Opens this app's page in system settings (for permanently denied permissions). */
    fun openAppSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }
}
