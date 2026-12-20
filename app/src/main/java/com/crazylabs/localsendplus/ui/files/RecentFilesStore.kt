package com.crazylabs.localsendplus.ui.files

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.provider.MediaStore
import com.crazylabs.localsendplus.data.files.FileTrash
import com.crazylabs.localsendplus.core.LocalSendCore
import java.io.File
import java.util.Locale

data class RecentMediaItem(
    val file: File,
    val size: Long,
    val lastModified: Long,
    val openedAt: Long?,
    val isFromReceived: Boolean,
)

object RecentFilesStore {
    private const val PREFS_NAME = "localsend_prefs"
    private const val KEY_RECENT_USED = "recent_used_files_v1"
    private const val MAX_ENTRIES = 24

    @Synchronized
    fun recordUsed(context: Context, file: File) {
        if (!file.isFile) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = parseStored(prefs.getString(KEY_RECENT_USED, null)).filterNot { it.second == file.absolutePath }
        saveStored(prefs, (listOf(System.currentTimeMillis() to file.absolutePath) + existing).take(MAX_ENTRIES))
    }

    @Synchronized
    fun removePaths(context: Context, paths: Collection<File>) {
        if (paths.isEmpty()) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        saveStored(prefs, parseStored(prefs.getString(KEY_RECENT_USED, null)).filterNot { (_, path) ->
            paths.any { FileTrash.contains(it, File(path)) }
        })
    }

    fun loadRecentlyUsed(
        context: Context,
        saveDir: File,
        hasBasicAccess: Boolean,
        limit: Int = 12,
    ): List<RecentMediaItem> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val receiveDirectories = LocalSendCore.settings.receiveDirectories(saveDir)
        fun isReceived(file: File) = receiveDirectories.any { FileTrash.contains(it, file) }
        val result = ArrayList<RecentMediaItem>(limit)
        val seen = HashSet<String>()

        val trashDirectory = FileTrash.directory(context)
        val validStored = synchronized(this) {
            val stored = parseStored(prefs.getString(KEY_RECENT_USED, null))
            stored.filter { (_, path) ->
                File(path).let { it.isFile && !it.name.startsWith(".") && !FileTrash.contains(trashDirectory, it) }
            }.also { if (it.size != stored.size) saveStored(prefs, it) }
        }

        for ((openedAt, path) in validStored) {
            if (result.size >= limit) break
            val file = File(path)
            if (seen.add(file.absolutePath)) {
                result += RecentMediaItem(file, file.length(), file.lastModified(), openedAt, isReceived(file))
            }
        }

        if (result.size < limit) {
            val received = runCatching {
                receiveDirectories.asSequence().flatMap { it.listFiles().orEmpty().asSequence() }
                    .filter { it.isFile && !it.name.startsWith(".") && !FileTrash.contains(trashDirectory, it) && it.extension.lowercase(Locale.US) !in PartialTransferExtensions }
                    .sortedByDescending { it.lastModified() }.toList()
            }.getOrDefault(emptyList())
            for (file in received) {
                if (result.size >= limit) break
                if (seen.add(file.absolutePath)) result += RecentMediaItem(file, file.length(), file.lastModified(), null, true)
            }
        }

        if (result.size < limit && hasBasicAccess) {
            for (entry in queryRecentMediaStore(context, limit - result.size)) {
                if (result.size >= limit) break
                if (seen.add(entry.file.absolutePath)) {
                    result += RecentMediaItem(entry.file, entry.size, entry.lastModified, null, isReceived(entry.file))
                }
            }
        }
        return result
    }

    private fun parseStored(raw: String?): List<Pair<Long, String>> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val sep = line.indexOf('|')
            if (sep <= 0 || sep >= line.lastIndex) return@mapNotNull null
            val ts = line.substring(0, sep).toLongOrNull() ?: return@mapNotNull null
            val path = line.substring(sep + 1)
            if (path.isBlank()) null else ts to path
        }.toList()
    }

    private fun saveStored(prefs: SharedPreferences, items: List<Pair<Long, String>>) {
        prefs.edit().putString(KEY_RECENT_USED, items.joinToString("\n") { (ts, path) -> "$ts|$path" }).apply()
    }
}

private fun queryRecentMediaStore(context: Context, limit: Int): List<BrowserEntry> {
    if (limit <= 0) return emptyList()
    val perKind = (limit / 2).coerceAtLeast(4)
    return (queryMediaStoreEntries(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, perKind) +
        queryMediaStoreEntries(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, perKind) +
        queryMediaStoreEntries(context, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, perKind))
        .sortedByDescending { it.lastModified }.take(limit)
}

@Suppress("DEPRECATION")
internal fun queryMediaStoreEntries(context: Context, uri: Uri, limit: Int): List<BrowserEntry> = runCatching {
    val projection = arrayOf(MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED)
    val results = ArrayList<BrowserEntry>(limit.coerceAtMost(64))
    val trashDirectory = FileTrash.directory(context)
    context.contentResolver.query(uri, projection, null, null, "${MediaStore.MediaColumns.DATE_MODIFIED} DESC")?.use { cursor ->
        val dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
        val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
        val modCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
        if (dataCol < 0) return@use
        while (cursor.moveToNext() && results.size < limit) {
            val path = cursor.getString(dataCol) ?: continue
            if (path.isBlank()) continue
            val file = File(path)
            if (!file.exists() || !file.isFile || file.name.startsWith(".")) continue
            if (FileTrash.contains(trashDirectory, runCatching { file.canonicalFile }.getOrDefault(file))) continue
            val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else file.length()
            val modSeconds = if (modCol >= 0) cursor.getLong(modCol) else 0L
            results += BrowserEntry(file, false, size.takeIf { it > 0L } ?: file.length(), if (modSeconds > 0L) modSeconds * 1000L else file.lastModified())
        }
    }
    results
}.getOrDefault(emptyList())
