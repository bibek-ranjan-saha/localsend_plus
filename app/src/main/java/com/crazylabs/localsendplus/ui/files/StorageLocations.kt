package com.crazylabs.localsendplus.ui.files

import android.content.Context
import android.os.Environment
import android.os.storage.StorageManager
import java.io.File

data class StorageLocation(val root: File, val label: String)

/** Discover mounted removable volumes through this app's mounted external-file directories. */
fun discoverUsbLocations(context: Context): List<StorageLocation> {
    @Suppress("DEPRECATION")
    val primary = Environment.getExternalStorageDirectory().canonicalFile
    val storageManager = context.getSystemService(StorageManager::class.java)
    val volumes = runCatching { storageManager?.storageVolumes.orEmpty() }.getOrDefault(emptyList())
    val marker = "/Android/data/"

    return context.getExternalFilesDirs(null)
        .filterNotNull()
        .mapNotNull { appDirectory ->
            val path = appDirectory.absolutePath
            val markerIndex = path.indexOf(marker, ignoreCase = true)
            if (markerIndex <= 0) return@mapNotNull null
            val volumeRoot = runCatching { File(path.substring(0, markerIndex)).canonicalFile }.getOrNull()
                ?: return@mapNotNull null
            if (volumeRoot == primary || !volumeRoot.exists()) return@mapNotNull null
            if (runCatching { Environment.getExternalStorageState(volumeRoot) }.getOrNull() != Environment.MEDIA_MOUNTED) {
                return@mapNotNull null
            }

            val volume = volumes.firstOrNull { it.uuid.equals(volumeRoot.name, ignoreCase = true) }
            if (volume != null && !volume.isRemovable) return@mapNotNull null
            val description = runCatching { volume?.getDescription(context) }.getOrNull()
                ?.takeIf { it.isNotBlank() } ?: volumeRoot.name
            val label = if (description.contains("usb", ignoreCase = true)) description
            else context.getString(com.crazylabs.localsendplus.R.string.usb_drive_label, description)
            StorageLocation(volumeRoot, label)
        }
        .distinctBy { it.root.absolutePath }
}
