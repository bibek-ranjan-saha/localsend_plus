package com.crazylabs.localsendplus.ui.files

import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import com.crazylabs.localsendplus.R
import java.io.File

@Composable
internal fun fileFilters(): List<Pair<FileFilter, String>> = listOf(
    FileFilter.ALL to stringResource(R.string.category_all),
    FileFilter.IMAGES to stringResource(R.string.category_image),
    FileFilter.VIDEOS to stringResource(R.string.category_video),
    FileFilter.MUSIC to stringResource(R.string.category_audio),
    FileFilter.DOCUMENTS to stringResource(R.string.category_document),
    FileFilter.FAVORITES to stringResource(R.string.file_filter_favorites),
)

internal fun FileFilter.labelResource(): Int = when (this) {
    FileFilter.ALL -> R.string.category_all
    FileFilter.IMAGES -> R.string.category_image
    FileFilter.VIDEOS -> R.string.category_video
    FileFilter.MUSIC -> R.string.category_audio
    FileFilter.DOCUMENTS -> R.string.category_document
    FileFilter.FAVORITES -> R.string.file_filter_favorites
}

private fun loadFavorites(context: Context): Set<String> = context
    .getSharedPreferences("localsend_prefs", Context.MODE_PRIVATE)
    .getStringSet("favorite_paths", emptySet())?.toSet().orEmpty()

private fun saveFavorites(context: Context, paths: Set<String>) {
    context.getSharedPreferences("localsend_prefs", Context.MODE_PRIVATE)
        .edit().putStringSet("favorite_paths", paths).apply()
}

internal fun cleanupTemporaryFiles(context: Context, receiveDirectory: File): Int {
    var deleted = 0
    fun removeTemporaryFiles(folder: File, depth: Int = 0) {
        if (depth > 12) return
        folder.listFiles()?.forEach { file ->
            if (file.isDirectory) removeTemporaryFiles(file, depth + 1)
            else if (file.extension.lowercase() in setOf("tmp", "part", "temp", "download") &&
                runCatching { file.delete() }.getOrDefault(false)
            ) deleted++
        }
    }
    removeTemporaryFiles(receiveDirectory)
    context.cacheDir.listFiles()?.forEach { file ->
        if (runCatching { if (file.isDirectory) file.deleteRecursively() else file.delete() }.getOrDefault(false)) deleted++
    }
    return deleted
}

internal fun shareFiles(context: Context, files: List<File>) {
    if (files.isEmpty()) return
    val uris = files.map { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) }
    val intent = if (uris.size == 1) Intent(Intent.ACTION_SEND).apply {
        type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(files.first().extension.lowercase()) ?: "*/*"
        putExtra(Intent.EXTRA_STREAM, uris.first())
    } else Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "*/*"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_file)))
}
