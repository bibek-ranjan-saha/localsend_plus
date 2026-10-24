package com.crazylabs.localsendplus

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.crazylabs.localsendplus.core.FirebaseEvents
import com.crazylabs.localsendplus.ui.files.StorageAccess

internal fun MainActivity.requestNotificationPermissionIfNeeded() {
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
internal fun MainActivity.requestStoragePermissionIfNeeded() {
    val prefs = getSharedPreferences("localsend_prefs", MODE_PRIVATE)
    if (prefs.getBoolean("storage_permission_asked", false)) return
    if (!StorageAccess.hasBasicAccess(this)) {
        prefs.edit().putBoolean("storage_permission_asked", true).apply()
        FirebaseEvents.track("permission_requested", "permission" to "storage_basic")
        storagePermLauncher.launch(StorageAccess.basicPermissions())
    }
   
