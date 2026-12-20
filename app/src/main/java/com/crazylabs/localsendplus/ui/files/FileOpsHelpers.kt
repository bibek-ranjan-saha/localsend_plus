package com.crazylabs.localsendplus.ui.files

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.os.Environment
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.core.FirebaseDiagnostics
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.data.files.FileTrash
import com.crazylabs.localsendplus.data.files.TrashedFile
import com.crazylabs.localsendplus.ui.components.isTelevisionContext
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class DashboardSnapshot(
    val storageStats: StorageStats?,
    val usbStorageStats: Map<String, StorageStats?>,
    val receivedSummary: ReceivedSummary,
    val recentFiles: List<RecentMediaItem>,
    val recycleBin: List<TrashedFile>,
)

internal suspend fun openFileWithTvAsync(context: Context, file: File): String? = try {
    val (uri, mime) = withContext(Dispatchers.IO) {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file) to
            (MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "*/*")
    }
    val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.open_with_title)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    null
} catch (_: ActivityNotFoundException) {
    context.getString(if (isTelevisionContext(context)) R.string.open_failed else R.string.open_failed_device)
} catch (e: Exception) {
    e.message ?: context.getString(R.string.error_unknown)
}

internal suspend fun shareFilesAsync(context: Context, files: List<File>): String? {
    if (files.isEmpty()) return null
    return try {
        val uris = withContext(Dispatchers.IO) {
            files.map { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) }
        }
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
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_file)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        null
    } catch (_: ActivityNotFoundException) {
        context.getString(if (isTelevisionContext(context)) R.string.open_failed else R.string.open_failed_device)
    } catch (e: Exception) {
        e.message ?: context.getString(R.string.error_unknown)
    }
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
    val trashDirectory = FileTrash.directory(context)
    fun removeTemporaryFiles(folder: File, depth: Int = 0) {
        if (depth > 12 || FileTrash.contains(trashDirectory, folder)) return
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
    usbLocations: List<StorageLocation>,
    hasBasic: Boolean,
): DashboardSnapshot {
    @Suppress("DEPRECATION")
    val primaryDir = Environment.getExternalStorageDirectory() ?: saveDir
    return DashboardSnapshot(
        readStorageStats(primaryDir),
        usbLocations.associate { it.root.absolutePath to it.root.takeIf(File::isDirectory)?.let(::readStorageStats) },
        readReceivedSummary(LocalSendCore.settings.receiveDirectories(saveDir), FileTrash.directory(context)),
        RecentFilesStore.loadRecentlyUsed(context, saveDir, hasBasic, 10),
        FileTrash.list(context),
    )
}

internal fun removeSelectedFiles(context: Context, files: List<File>, permanent: Boolean): List<File> {
    val trashDirectory = FileTrash.directory(context)
    val deleted = files.filter { file ->
        runCatching {
            val canonicalFile = file.canonicalFile
            if (FileTrash.contains(trashDirectory, canonicalFile) || FileTrash.contains(canonicalFile, trashDirectory)) {
                return@runCatching false
            }
            try {
                Os.lstat(file.absolutePath)
            } catch (error: ErrnoException) {
                return@runCatching error.errno == OsConstants.ENOENT
            }
            val removed = if (permanent) file.deleteRecursively() else FileTrash.moveToTrash(context, file)
            removed && !file.exists()
        }.getOrDefault(false)
    }
    if (deleted.isNotEmpty()) {
        RecentFilesStore.removePaths(context, deleted)
        if (permanent) runCatching {
            MediaScannerConnection.scanFile(context, deleted.map { it.absolutePath }.toTypedArray(), null, null)
        }
    }
    return deleted
}

internal fun pasteFileEntries(sources: List<File>, targetDir: File, move: Boolean): Boolean = sources.all { src ->
    try {
        val targetCanonical = targetDir.canonicalFile
        val srcCanonical = src.canonicalFile
        if (!srcCanonical.exists()) return@all false
        val targetPath = targetCanonical.path.trimEnd(File.separatorChar) + File.separator
        val srcPath = srcCanonical.path.trimEnd(File.separatorChar) + File.separator
        // Prevent copying or moving a directory into itself or a nested subdirectory.
        if (srcCanonical.isDirectory && (targetCanonical == srcCanonical || targetPath.startsWith(srcPath))) {
            return@all false
        }
        val initialDst = File(targetCanonical, srcCanonical.name)
        if (move && srcCanonical == initialDst.canonicalFile) return@all true

        val dst = uniqueCopyTarget(targetCanonical, srcCanonical.name)
        if (move) {
            if (!srcCanonical.renameTo(dst)) {
                val copied = srcCanonical.copyRecursively(dst, overwrite = false)
                if (!copied || !srcCanonical.deleteRecursively()) {
                    dst.deleteRecursively()
                    error("Move failed")
                }
            }
            true
        } else {
            srcCanonical.copyRecursively(dst, overwrite = false)
        }
    } catch (e: Exception) {
        FirebaseDiagnostics.recordException(e); false
    }
}

private fun uniqueCopyTarget(dir: File, name: String): File {
    var candidate = File(dir, name)
    if (!candidate.exists()) return candidate
    val dot = name.lastIndexOf('.')
    val stem = if (dot > 0) name.substring(0, dot) else name
    val ext = if (dot > 0) name.substring(dot) else ""
    var i = 1
    while (candidate.exists()) {
        candidate = File(dir, "$stem ($i)$ext")
        i++
    }
    return candidate
}
