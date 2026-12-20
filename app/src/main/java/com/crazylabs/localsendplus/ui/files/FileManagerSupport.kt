package com.crazylabs.localsendplus.ui.files

import com.crazylabs.localsendplus.core.LocalSendCore
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import com.crazylabs.localsendplus.data.files.FileTrash
import java.io.File
import java.util.Locale

data class StorageStats(
    val totalBytes: Long,
    val availableBytes: Long,
    val usedBytes: Long,
    val usedFraction: Float,
    val usedPercent: Int,
) {
    val isWarning: Boolean get() = usedFraction >= 0.78f
    val isCritical: Boolean get() = usedFraction >= 0.90f
}

fun readStorageStats(directory: File): StorageStats? = runCatching {
    var probe: File? = directory
    while (probe != null && !probe.exists()) probe = probe.parentFile
    val target = probe ?: return null
    val stat = StatFs(target.absolutePath)
    val total = stat.blockSizeLong * stat.blockCountLong
    if (total <= 0L) return null
    val available = stat.availableBlocksLong * stat.blockSizeLong
    val used = (total - available).coerceAtLeast(0L)
    val fraction = (used.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)
    StorageStats(total, available, used, fraction, (fraction * 100f).toInt().coerceIn(0, 100))
}.getOrNull()

data class ReceivedSummary(val itemCount: Int, val latestFileName: String?)

fun readReceivedSummary(receiveDirectories: List<File>, trashDirectory: File): ReceivedSummary = runCatching {
    val children = receiveDirectories.flatMap { it.listFiles().orEmpty().asList() }
        .filter { !FileTrash.contains(trashDirectory, it) && !it.name.startsWith(".") && (it.isDirectory || it.extension.lowercase(Locale.US) !in PartialTransferExtensions) }
    val latestFile = children.filter { it.isFile }.maxByOrNull { it.lastModified() }
    ReceivedSummary(children.size, latestFile?.name)
}.getOrDefault(ReceivedSummary(0, null))

data class CategoryCounts(
    val videos: Int = 0,
    val audio: Int = 0,
    val images: Int = 0,
    val documents: Int = 0,
)

object MediaLibrary {
    fun loadCategoryCounts(
        context: Context,
        saveDir: File,
        root: File,
        usbLocations: List<StorageLocation>,
        hasBasic: Boolean,
        hasFull: Boolean,
    ): CategoryCounts {
        val videoPaths = HashSet<String>()
        val audioPaths = HashSet<String>()
        val imagePaths = HashSet<String>()
        val docPaths = HashSet<String>()
        val trashDirectory = FileTrash.directory(context)

        if (hasBasic) {
            collectMediaStorePaths(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, videoPaths, 600)
            collectMediaStorePaths(context, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, audioPaths, 600)
            collectMediaStorePaths(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, imagePaths, 600)
        }

        buildScanRoots(saveDir, root, usbLocations, hasFull).forEach { folder ->
            walkFolder(folder, saveDir, trashDirectory, maxResults = 600) { file ->
                when (file.extension.lowercase(Locale.US)) {
                    in MediaVideoExtensions -> videoPaths += file.absolutePath
                    in MediaAudioExtensions -> audioPaths += file.absolutePath
                    in MediaImageExtensions -> imagePaths += file.absolutePath
                    in MediaDocumentExtensions -> docPaths += file.absolutePath
                }
            }
        }
        return CategoryCounts(videoPaths.size, audioPaths.size, imagePaths.size, docPaths.size)
    }

    fun loadCategoryEntries(
        context: Context,
        filter: FileFilter,
        saveDir: File,
        root: File,
        usbLocations: List<StorageLocation>,
        hasBasic: Boolean,
        hasFull: Boolean,
        query: String = "",
        limit: Int = 500,
    ): List<BrowserEntry> {
        val term = query.trim()
        val seen = HashSet<String>()
        val entries = ArrayList<BrowserEntry>()
        val trashDirectory = FileTrash.directory(context)

        fun addFile(file: File, knownSize: Long? = null, knownModified: Long? = null) {
            if (entries.size >= limit || file.name.startsWith(".") || !file.isFile) return
            if (term.isNotBlank() && !file.name.contains(term, ignoreCase = true)) return
            if (!filterMatchesExtension(filter, file) || !seen.add(file.absolutePath)) return
            entries += BrowserEntry(file, false, knownSize?.takeIf { it > 0L } ?: file.length(), knownModified?.takeIf { it > 0L } ?: file.lastModified())
        }

        if (hasBasic) {
            val uri = when (filter) {
                FileFilter.VIDEOS -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                FileFilter.MUSIC -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                FileFilter.IMAGES -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                else -> null
            }
            if (uri != null) queryMediaStoreEntries(context, uri, limit).forEach { addFile(it.file, it.size, it.lastModified) }
        }

        buildScanRoots(saveDir, root, usbLocations, hasFull).forEach { folder ->
            if (entries.size >= limit) return@forEach
            walkFolder(folder, saveDir, trashDirectory, maxResults = limit) { addFile(it) }
        }
        return entries
    }

    private fun buildScanRoots(saveDir: File, root: File, usbLocations: List<StorageLocation>, hasFull: Boolean): List<File> {
        val roots = LinkedHashSet<File>()
        roots += LocalSendCore.settings.receiveDirectories(saveDir)
        if (hasFull) roots += root
        else {
            @Suppress("DEPRECATION")
            listOf(
                Environment.DIRECTORY_DOWNLOADS, Environment.DIRECTORY_DOCUMENTS, Environment.DIRECTORY_MOVIES,
                Environment.DIRECTORY_MUSIC, Environment.DIRECTORY_PICTURES, Environment.DIRECTORY_DCIM,
            ).forEach { type ->
                @Suppress("DEPRECATION")
                Environment.getExternalStoragePublicDirectory(type)?.takeIf { it.exists() }?.let { roots += it }
            }
        }
        usbLocations.forEach { roots += it.root }
        return roots.toList()
    }

    private fun walkFolder(startDir: File, saveDir: File, trashDirectory: File, maxResults: Int, onFile: (File) -> Unit) {
        val visited = HashSet<String>()
        var count = 0
        val saveCanonical = runCatching { saveDir.canonicalPath }.getOrNull()

        fun visit(folder: File, depth: Int) {
            if (count >= maxResults || depth > 16) return
            val canonical = runCatching { folder.canonicalFile }.getOrNull() ?: return
            if (FileTrash.contains(trashDirectory, canonical) || !visited.add(canonical.path)) return
            if (folder.name.equals("Android", ignoreCase = true) && (saveCanonical == null || !saveCanonical.startsWith(canonical.path))) return
            val children = try { folder.listFiles() } catch (_: SecurityException) { null } ?: return
            for (child in children) {
                if (count >= maxResults) break
                if (child.name.startsWith(".")) continue
                if (child.isDirectory) visit(child, depth + 1)
                else if (child.isFile && child.extension.lowercase(Locale.US) !in PartialTransferExtensions) { onFile(child); count++ }
            }
        }
        visit(startDir, 0)
    }

    private fun collectMediaStorePaths(context: Context, uri: Uri, out: MutableSet<String>, limit: Int) {
        queryMediaStoreEntries(context, uri, limit).forEach { out += it.file.absolutePath }
    }
}

private fun filterMatchesExtension(filter: FileFilter, file: File): Boolean {
    val ext = file.extension.lowercase(Locale.US)
    if (ext in PartialTransferExtensions) return false
    return when (filter) {
        FileFilter.ALL -> true
        FileFilter.IMAGES -> ext in MediaImageExtensions
        FileFilter.VIDEOS -> ext in MediaVideoExtensions
        FileFilter.MUSIC -> ext in MediaAudioExtensions
        FileFilter.DOCUMENTS -> ext in MediaDocumentExtensions
    }
}
