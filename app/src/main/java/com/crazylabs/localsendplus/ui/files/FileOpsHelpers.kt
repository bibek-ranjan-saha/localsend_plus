package com.crazylabs.localsendplus.ui.files

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.os.Environment
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.core.FirebaseDiagnostics
import com.crazylabs.localsendplus.data.files.FileTrash
import com.crazylabs.localsendplus.data.files.TrashedFile
import java.io.File
import java.util.Locale

internal data class DashboardSnapshot(
    val storageStats: StorageStats?,
    val usbStorageStats: Map<String, StorageStats?>,
    val receivedSummary: ReceivedSummary,
    val recentFiles: List<RecentMediaItem>,
    val recycleBin: List<TrashedFile>,
    val categoryCounts: CategoryCounts,
)

internal fun openFileWithTv(context: Context, file: File): String? = try {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "*/*"
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.open_with_title)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    null
} catch (_: ActivityNotFoundException) {
    context.getString(R.string.open_failed)
} catch (e: Exception) {
    e.message ?: context.getString(R.string.error_unknown)
}

internal fun shareFiles(context: Context, files: List<File>) {
    if (files.isEmpty()) return
    val uris = files.map { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) }
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).apply {
            type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(files.first().extension.lowercase()) ?: "*/*"
            putExtra(Intent.EXTRA_STREAM, uris.first())
        }
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }
    }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_file)))
}

internal fun videoSiblings(file: File): List<File> {
    val parent = file.parentFile ?: return listOf(file)
    return runCatching {
        parent.listFiles()?.filter { it.isFile && !it.name.startsWith(".") && isVideoFile(it) }?.sortedBy { it.name.lowercase() }
    }.getOrNull().orEmpty().ifEmpty { listOf(file) }
}

internal fun FileFilter.labelResource(): Int = when (this) {
    FileFilter.ALL -> R.string.category_all
    FileFilter.IMAGES -> R.string.category_image
    FileFilter.VIDEOS -> R.string.category_video
    FileFilter.MUSIC -> R.string.category_audio
    FileFilter.DOCUMENTS -> R.string.category_document
}

internal fun cleanupTemporaryFiles(context: Context, receiveDirectory: File): Int {
    var deleted = 0
    fun removeTemporaryFiles(folder: File, depth: Int = 0) {
        if (depth > 12) return
        folder.listFiles()?.forEach { file ->
            if (file.isDirectory) removeTemporaryFiles(file, depth + 1)
            else if (file.extension.lowercase(Locale.US) in PartialTransferExtensions && runCatching { file.delete() }.getOrDefault(false)) deleted++
        }
    }
    removeTemporaryFiles(receiveDirectory)
    context.cacheDir.listFiles()?.forEach { file ->
        if (runCatching { if (file.isDirectory) file.deleteRecursively() else file.delete() }.getOrDefault(false)) deleted++
    }
    return deleted
}

internal fun loadDashboardSnapshot(
    context: Context,
    saveDir: File,
    root: File,
    usbLocations: List<StorageLocation>,
    hasBasic: Boolean,
    hasFull: Boolean,
): DashboardSnapshot {
    @Suppress("DEPRECATION")
    val primaryDir = Environment.getExternalStorageDirectory() ?: saveDir
    return DashboardSnapshot(
        readStorageStats(primaryDir),
        usbLocations.associate { it.root.absolutePath to readStorageStats(it.root) },
        readReceivedSummary(saveDir),
        RecentFilesStore.loadRecentlyUsed(context, saveDir, hasBasic, 10),
        FileTrash.list(context),
        MediaLibrary.loadCategoryCounts(context, saveDir, root, usbLocations, hasBasic, hasFull),
    )
}

internal fun trashSelectedFiles(context: Context, files: List<File>): Boolean {
    val trashed = files.filter { FileTrash.moveToTrash(context, it) }
    if (trashed.isNotEmpty()) RecentFilesStore.removePaths(context, trashed.map { it.absolutePath })
    return trashed.size == files.size
}

internal fun deleteFilesForever(context: Context, files: List<File>): Boolean {
    val deleted = files.filter { file ->
        (!file.exists() || runCatching { file.deleteRecursively() }.getOrDefault(false)) && !file.exists()
    }
    if (deleted.isNotEmpty()) {
        RecentFilesStore.removePaths(context, deleted.map { it.absolutePath })
        MediaScannerConnection.scanFile(context, deleted.map { it.absolutePath }.toTypedArray(), null, null)
    }
    return deleted.size == files.size
}

internal fun pasteFileEntries(sources: List<File>, targetDir: File, move: Boolean): Boolean = sources.all { src ->
    try {
        val dst = File(targetDir, src.name)
        if (move) src.renameTo(dst).also { if (!it) error("Move failed") } else { src.copyRecursively(dst, overwrite = true); true }
    } catch (e: Exception) {
        FirebaseDiagnostics.recordException(e); false
    }
}
