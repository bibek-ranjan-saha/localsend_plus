package com.crazylabs.localsendplus.finderstorage

import android.content.Context
import android.os.Environment
import com.crazylabs.localsendplus.data.SettingsStore
import com.crazylabs.localsendplus.ui.files.StorageAccess
import java.io.File

internal class FinderFileSystem(context: Context, settings: SettingsStore) {
    private val storageRoot = {
        if (StorageAccess.hasFullAccess(context)) Environment.getExternalStorageDirectory()
        else settings.publicReceiveDirectory.takeIf(File::isDirectory)
            ?: settings.legacyReceiveDirectory.apply { mkdirs() }
    }

    // Snapshot the root for a request so permission changes cannot mix paths from two roots.
    fun open() = FinderShare(storageRoot().canonicalFile)
}
