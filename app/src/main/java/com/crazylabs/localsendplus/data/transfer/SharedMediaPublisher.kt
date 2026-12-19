package com.crazylabs.localsendplus.data.transfer

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.RequiresApi
import java.io.File

@RequiresApi(Build.VERSION_CODES.Q)
internal fun publishToSharedMediaStore(
    context: Context,
    source: File,
    mimeType: String,
    displayName: String,
    shouldCancel: () -> Boolean,
    onProgress: (Long, Long) -> Unit,
): Boolean {
    val (collection, relativePath) = when {
        mimeType.startsWith("video/") -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MOVIES}/LocalSend"
        mimeType.startsWith("audio/") -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_MUSIC}/LocalSend"
        mimeType.startsWith("image/") -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_PICTURES}/LocalSend"
        else -> MediaStore.Downloads.EXTERNAL_CONTENT_URI to "${Environment.DIRECTORY_DOWNLOADS}/LocalSend"
    }
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
        put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
        put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val resolver = context.contentResolver
    var uri: Uri? = null
    return try {
        uri = resolver.insert(collection, values) ?: return false
        resolver.openOutputStream(uri, "w")?.use { output ->
            source.inputStream().use { input ->
                // MediaStore writes go through FUSE on Android 11+; a large
                // buffer means far fewer round trips for big videos.
                val buffer = ByteArray(1024 * 1024)
                var copied = 0L
                var lastReport = System.currentTimeMillis()
                var count: Int
                while (input.read(buffer).also { count = it } != -1) {
                    if (shouldCancel()) error("Transfer cancelled")
                    output.write(buffer, 0, count)
                    copied += count
                    val now = System.currentTimeMillis()
                    if (now - lastReport >= 200L || copied == source.length()) {
                        onProgress(copied, source.length())
                        lastReport = now
                    }
                }
                onProgress(copied, source.length())
            }
        } ?: error("Could not open shared media destination")
        if (shouldCancel()) error("Transfer cancelled")
        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        true
    } catch (error: Exception) {
        if (!shouldCancel()) Log.w("SharedMediaPublisher", "could not publish playable media copy", error)
        uri?.let { runCatching { resolver.delete(it, null, null) } }
        false
    }
}
