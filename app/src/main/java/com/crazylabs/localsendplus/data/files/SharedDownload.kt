package com.crazylabs.localsendplus.data.files

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.RequiresApi
import java.io.File
import java.io.IOException
import java.io.OutputStream

/** A single file in Downloads, hidden by MediaStore until the transfer commits. */
internal class SharedDownload private constructor(
    private val resolver: ContentResolver,
    private val uri: Uri,
) {
    fun openOutputStream(): OutputStream =
        resolver.openOutputStream(uri, "w") ?: throw IOException("Could not open Downloads destination")

    @RequiresApi(Build.VERSION_CODES.Q)
    @Suppress("DEPRECATION") // The file browser and player use filesystem paths.
    fun commit(): File {
        val changed = resolver.update(uri, ContentValues().apply {
            put(MediaStore.MediaColumns.IS_PENDING, 0)
        }, null, null)
        if (changed != 1) throw IOException("Could not finish saving the received file")
        val path = resolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }?.takeIf(String::isNotBlank) ?: throw IOException("Could not locate the received file")

        return File(path)
    }

    fun discard() {
        runCatching { resolver.delete(uri, null, null) }
            .onFailure { Log.w("SharedDownload", "Could not remove unfinished download", it) }
    }

    companion object {
        val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/LocalSend/"

        @RequiresApi(Build.VERSION_CODES.Q)
        fun create(context: Context, displayName: String, mimeType: String): SharedDownload {
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType.takeIf { '/' in it } ?: "application/octet-stream")
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }) ?: throw IOException("Could not create a file in Downloads")
            return SharedDownload(resolver, uri)
        }
    }
}
