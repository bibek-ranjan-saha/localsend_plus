package com.crazylabs.localsendplus.ui.files

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import java.io.File
import java.util.Locale

internal val MediaImageExtensions = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif")
internal val MediaVideoExtensions = setOf("mp4", "mkv", "webm", "avi", "mov", "m4v", "3gp", "ts", "mpeg", "mpg")
internal val MediaAudioExtensions = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "mid", "midi")
internal val MediaDocumentExtensions = setOf("pdf", "txt", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "zip", "csv", "rtf", "epub", "apk")
internal val PartialTransferExtensions = setOf("tmp", "part", "temp", "download")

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

/** Reads capacity and free space for the filesystem hosting [directory]. Call off the main thread. */
fun readStorageStats(directory: File): StorageStats? = runCatching {
    var probe: File? = directory
    while (probe != null && !probe.exists()) {
        probe = probe.parentFile
    }
    val target = probe ?: return null
    val stat = StatFs(target.absolutePath)
    val total = stat.blockSizeLong * stat.blockCountLong
    if (total <= 0L) return null
    val available = stat.availableBlocksLong * stat.blockSizeLong
    val used = (total - available).coerceAtLeast(0L)
    val fraction = (used.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)
    StorageStats(
        totalBytes = total,
        availableBytes = available,
        usedBytes = used,
        usedFraction = fraction,
        usedPercent = (fraction * 100f).toInt().coerceIn(0, 100),
    )
}.getOrNull()

data class ReceivedSummary(
    val itemCount: Int,
    val latestFileName: String?,
)

fun readReceivedSummary(saveDir: File): ReceivedSummary = runCatching {
    val children = saveDir.listFiles().orEmpty()
        .filter { !it.name.startsWith(".") && (it.isDirectory || it.extension.lowercase(Locale.US) !in PartialTransferExtensions) }
    val latestFile = children
        .filter { it.isFile }
        .maxByOrNull { it.lastModified() }
    ReceivedSummary(
        itemCount = children.size,
        latestFileName = latestFile?.name,
    )
}.getOrDefault(ReceivedSummary(0, null))

data class RecentMediaItem(
    val file: File,
    val size: Long,
    val lastModified: Long,
    val openedAt: Long?,
    val isFromReceived: Boolean,
)

/**
 * Tracks recently opened files in SharedPreferences and blends them with recently
 * received files so the "Recently used" shelf is always helpful on a TV.
 */
object RecentFilesStore {
    private const val PREFS_NAME = "localsend_prefs"
    private const val KEY_RECENT_USED = "recent_used_files_v1"
    private const val MAX_ENTRIES = 24

    fun recordUsed(context: Context, file: File) {
        if (!file.isFile) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = parseStored(prefs.getString(KEY_RECENT_USED, null))
            .filterNot { it.second == file.absolutePath }
        val updated = (listOf(System.currentTimeMillis() to file.absolutePath) + existing)
            .take(MAX_ENTRIES)
        saveStored(prefs, updated)
    }

    fun removePaths(context: Context, paths: Collection<String>) {
        if (paths.isEmpty()) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val pathSet = paths.toSet()
        val updated = parseStored(prefs.getString(KEY_RECENT_USED, null))
            .filterNot { it.second in pathSet }
        saveStored(prefs, updated)
    }

    fun loadRecentlyUsed(
        context: Context,
        saveDir: File,
        hasBasicAccess: Boolean,
        limit: Int = 12,
    ): List<RecentMediaItem> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val stored = parseStored(prefs.getString(KEY_RECENT_USED, null))
        val savePrefix = saveDir.absolutePath.trimEnd(File.separatorChar) + File.separator
        val result = ArrayList<RecentMediaItem>(limit)
        val seen = HashSet<String>()

        val validStored = stored.filter { (_, path) ->
            val file = File(path)
            file.exists() && file.isFile && !file.name.startsWith(".")
        }
        if (validStored.size != stored.size) {
            saveStored(prefs, validStored)
        }

        for ((openedAt, path) in validStored) {
            if (result.size >= limit) break
            val file = File(path)
            if (seen.add(file.absolutePath)) {
                result += RecentMediaItem(
                    file = file,
                    size = file.length(),
                    lastModified = file.lastModified(),
                    openedAt = openedAt,
                    isFromReceived = file.absolutePath.startsWith(savePrefix),
                )
            }
        }

        // Fill remaining slots with newest received files so fresh TV setups
        // immediately surface newly shared content.
        if (result.size < limit) {
            val received = runCatching {
                saveDir.listFiles().orEmpty()
                    .asSequence()
                    .filter {
                        it.isFile &&
                            !it.name.startsWith(".") &&
                            it.extension.lowercase(Locale.US) !in PartialTransferExtensions
                    }
                    .sortedByDescending { it.lastModified() }
                    .toList()
            }.getOrDefault(emptyList())

            for (file in received) {
                if (result.size >= limit) break
                if (seen.add(file.absolutePath)) {
                    result += RecentMediaItem(
                        file = file,
                        size = file.length(),
                        lastModified = file.lastModified(),
                        openedAt = null,
                        isFromReceived = true,
                    )
                }
            }
        }

        // If still under limit and media permission is granted, include newest
        // videos/images/audio from MediaStore.
        if (result.size < limit && hasBasicAccess) {
            val recentMedia = queryRecentMediaStore(context, limit - result.size)
            for (entry in recentMedia) {
                if (result.size >= limit) break
                if (seen.add(entry.file.absolutePath)) {
                    result += RecentMediaItem(
                        file = entry.file,
                        size = entry.size,
                        lastModified = entry.lastModified,
                        openedAt = null,
                        isFromReceived = entry.file.absolutePath.startsWith(savePrefix),
                    )
                }
            }
        }

        return result
    }

    private fun parseStored(raw: String?): List<Pair<Long, String>> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence()
            .mapNotNull { line ->
                val sep = line.indexOf('|')
                if (sep <= 0 || sep >= line.lastIndex) return@mapNotNull null
                val ts = line.substring(0, sep).toLongOrNull() ?: return@mapNotNull null
                val path = line.substring(sep + 1)
                if (path.isBlank()) null else ts to path
            }
            .toList()
    }

    private fun saveStored(
        prefs: android.content.SharedPreferences,
        items: List<Pair<Long, String>>,
    ) {
        val encoded = items.joinToString("\n") { (ts, path) -> "$ts|$path" }
        prefs.edit().putString(KEY_RECENT_USED, encoded).apply()
    }
}

data class CategoryCounts(
    val videos: Int = 0,
    val audio: Int = 0,
    val images: Int = 0,
    val documents: Int = 0,
    val favorites: Int = 0,
)

/**
 * Queries MediaStore and local storage for categorized media so Video, Audio,
 * Images and Documents work smoothly even under scoped storage on modern TVs.
 */
object MediaLibrary {

    fun loadCategoryCounts(
        context: Context,
        saveDir: File,
        root: File,
        usbLocations: List<StorageLocation>,
        hasBasic: Boolean,
        hasFull: Boolean,
        favoritesCount: Int,
    ): CategoryCounts {
        val videoPaths = HashSet<String>()
        val audioPaths = HashSet<String>()
        val imagePaths = HashSet<String>()
        val docPaths = HashSet<String>()

        if (hasBasic) {
            collectMediaStorePaths(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, videoPaths, 600)
            collectMediaStorePaths(context, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, audioPaths, 600)
            collectMediaStorePaths(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, imagePaths, 600)
        }

        val scanRoots = buildScanRoots(saveDir, root, usbLocations, hasFull)
        scanRoots.forEach { folder ->
            walkFolder(folder, saveDir, maxResults = 600) { file ->
                val ext = file.extension.lowercase(Locale.US)
                when (ext) {
                    in MediaVideoExtensions -> videoPaths += file.absolutePath
                    in MediaAudioExtensions -> audioPaths += file.absolutePath
                    in MediaImageExtensions -> imagePaths += file.absolutePath
                    in MediaDocumentExtensions -> docPaths += file.absolutePath
                }
            }
        }

        return CategoryCounts(
            videos = videoPaths.size,
            audio = audioPaths.size,
            images = imagePaths.size,
            documents = docPaths.size,
            favorites = favoritesCount,
        )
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

        fun addFile(file: File, knownSize: Long? = null, knownModified: Long? = null) {
            if (entries.size >= limit) return
            if (file.name.startsWith(".") || !file.isFile) return
            if (term.isNotBlank() && !file.name.contains(term, ignoreCase = true)) return
            if (!filterMatchesExtension(filter, file)) return
            if (!seen.add(file.absolutePath)) return
            entries += BrowserEntry(
                file = file,
                isDirectory = false,
                size = knownSize?.takeIf { it > 0L } ?: file.length(),
                lastModified = knownModified?.takeIf { it > 0L } ?: file.lastModified(),
            )
        }

        if (hasBasic) {
            val uri = when (filter) {
                FileFilter.VIDEOS -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                FileFilter.MUSIC -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                FileFilter.IMAGES -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                else -> null
            }
            if (uri != null) {
                queryMediaStoreEntries(context, uri, limit).forEach { entry ->
                    addFile(entry.file, entry.size, entry.lastModified)
                }
            }
        }

        val scanRoots = buildScanRoots(saveDir, root, usbLocations, hasFull)
        scanRoots.forEach { folder ->
            if (entries.size >= limit) return@forEach
            walkFolder(folder, saveDir, maxResults = limit) { file ->
                addFile(file)
            }
        }

        return entries
    }

    private fun buildScanRoots(
        saveDir: File,
        root: File,
        usbLocations: List<StorageLocation>,
        hasFull: Boolean,
    ): List<File> {
        val roots = LinkedHashSet<File>()
        roots += saveDir
        if (hasFull) {
            roots += root
        } else {
            @Suppress("DEPRECATION")
            val publicDirs = listOf(
                Environment.DIRECTORY_DOWNLOADS,
                Environment.DIRECTORY_DOCUMENTS,
                Environment.DIRECTORY_MOVIES,
                Environment.DIRECTORY_MUSIC,
                Environment.DIRECTORY_PICTURES,
                Environment.DIRECTORY_DCIM,
            )
            publicDirs.forEach { dirType ->
                @Suppress("DEPRECATION")
                val dir = Environment.getExternalStoragePublicDirectory(dirType)
                if (dir != null && dir.exists()) roots += dir
            }
        }
        usbLocations.forEach { roots += it.root }
        return roots.toList()
    }

    private fun walkFolder(
        startDir: File,
        saveDir: File,
        maxResults: Int,
        onFile: (File) -> Unit,
    ) {
        val visited = HashSet<String>()
        var count = 0
        val saveCanonical = runCatching { saveDir.canonicalPath }.getOrNull()

        fun visit(folder: File, depth: Int) {
            if (count >= maxResults || depth > 16) return
            val canonical = runCatching { folder.canonicalPath }.getOrNull() ?: return
            if (!visited.add(canonical)) return
            // Skip Android/data and Android/obb unless this folder IS (or contains) saveDir
            if (folder.name.equals("Android", ignoreCase = true) &&
                (saveCanonical == null || !saveCanonical.startsWith(canonical))
            ) {
                return
            }
            val children = try { folder.listFiles() } catch (_: SecurityException) { null } ?: return
            for (child in children) {
                if (count >= maxResults) break
                if (child.name.startsWith(".")) continue
                if (child.isDirectory) {
                    visit(child, depth + 1)
                } else if (child.isFile && child.extension.lowercase(Locale.US) !in PartialTransferExtensions) {
                    onFile(child)
                    count++
                }
            }
        }
        visit(startDir, 0)
    }

    private fun collectMediaStorePaths(
        context: Context,
        uri: Uri,
        out: MutableSet<String>,
        limit: Int,
    ) {
        queryMediaStoreEntries(context, uri, limit).forEach { entry ->
            out += entry.file.absolutePath
        }
    }
}

private fun filterMatchesExtension(filter: FileFilter, file: File): Boolean {
    val ext = file.extension.lowercase(Locale.US)
    if (ext in PartialTransferExtensions) return false
    return when (filter) {
        FileFilter.ALL, FileFilter.FAVORITES -> true
        FileFilter.IMAGES -> ext in MediaImageExtensions
        FileFilter.VIDEOS -> ext in MediaVideoExtensions
        FileFilter.MUSIC -> ext in MediaAudioExtensions
        FileFilter.DOCUMENTS -> ext in MediaDocumentExtensions
    }
}

private fun queryRecentMediaStore(context: Context, limit: Int): List<BrowserEntry> {
    if (limit <= 0) return emptyList()
    val perKind = (limit / 2).coerceAtLeast(4)
    return (queryMediaStoreEntries(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, perKind) +
        queryMediaStoreEntries(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, perKind) +
        queryMediaStoreEntries(context, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, perKind))
        .sortedByDescending { it.lastModified }
        .take(limit)
}

@Suppress("DEPRECATION")
private fun queryMediaStoreEntries(
    context: Context,
    uri: Uri,
    limit: Int,
): List<BrowserEntry> = runCatching {
    val projection = arrayOf(
        MediaStore.MediaColumns.DATA,
        MediaStore.MediaColumns.SIZE,
        MediaStore.MediaColumns.DATE_MODIFIED,
    )
    val results = ArrayList<BrowserEntry>(limit.coerceAtMost(64))
    context.contentResolver.query(
        uri,
        projection,
        null,
        null,
        "${MediaStore.MediaColumns.DATE_MODIFIED} DESC",
    )?.use { cursor ->
        val dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
        val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
        val modCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
        if (dataCol < 0) return@use
        while (cursor.moveToNext() && results.size < limit) {
            val path = cursor.getString(dataCol) ?: continue
            if (path.isBlank()) continue
            val file = File(path)
            if (!file.exists() || !file.isFile || file.name.startsWith(".")) continue
            val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else file.length()
            val modSeconds = if (modCol >= 0) cursor.getLong(modCol) else 0L
            val modMs = if (modSeconds > 0L) modSeconds * 1000L else file.lastModified()
            results += BrowserEntry(
                file = file,
                isDirectory = false,
                size = size.takeIf { it > 0L } ?: file.length(),
                lastModified = modMs,
            )
        }
    }
    results
}.getOrDefault(emptyList())
