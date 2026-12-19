package com.crazylabs.localsendplus.data.files

import android.content.Context
import android.media.MediaScannerConnection
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class TrashedFile(
    val id: String,
    val name: String,
    val originalPath: String,
    val trashPath: String,
    val deletedAt: Long,
    val sizeBytes: Long = 0L,
)

/** Recoverable storage for deletes explicitly initiated from the file manager. */
object FileTrash {
    private const val PREFS = "file_trash"
    private const val INDEX = "entries"
    private val lock = Any()

    internal fun directory(context: Context): File {
        val directory = File(context.getExternalFilesDir(null) ?: context.filesDir, "LocalSendTrash")
        return runCatching { directory.canonicalFile }.getOrDefault(directory)
    }

    internal fun contains(directory: File, file: File): Boolean {
        val path = file.absolutePath
        return path == directory.absolutePath || path.startsWith(directory.absolutePath + File.separator)
    }

    fun list(context: Context): List<TrashedFile> = synchronized(lock) {
        val stored = readEntries(context)
        val live = stored.mapNotNull { entry ->
            val file = File(entry.trashPath)
            if (!file.exists()) null
            else if (entry.sizeBytes > 0L) entry
            else entry.copy(sizeBytes = fileSize(file))
        }
        if (live != stored) writeEntries(context, live)
        live.sortedByDescending { it.deletedAt }
    }

    fun totalBytes(entries: List<TrashedFile>): Long = entries.sumOf { it.sizeBytes.coerceAtLeast(0L) }

    fun moveToTrash(context: Context, source: File): Boolean = synchronized(lock) {
        try {
            if (!source.exists() || !source.canRead()) return false
            val bytes = fileSize(source)
            val id = UUID.randomUUID().toString()
            val directory = directory(context)
            if (!directory.exists() && !directory.mkdirs()) return false
            // Keep the recoverable copies out of Android's shared media index.
            File(directory, ".nomedia").createNewFile()
            val destination = File(directory, "$id-${source.name}")
            val moved = moveWithoutDataLoss(source, destination)
            if (!moved && !destination.exists()) return false
            val entries = readEntries(context) + TrashedFile(
                id = id,
                name = source.name,
                originalPath = source.absolutePath,
                trashPath = destination.absolutePath,
                deletedAt = System.currentTimeMillis(),
                sizeBytes = bytes,
            )
            try {
                writeEntries(context, entries)
            } catch (error: Exception) {
                if (moved) moveWithoutDataLoss(destination, source)
                throw error
            }
            if (!moved) return false
            runCatching { MediaScannerConnection.scanFile(context, arrayOf(source.absolutePath), null, null) }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun restore(context: Context, entry: TrashedFile): Boolean = synchronized(lock) {
        try {
            val source = File(entry.trashPath)
            if (!source.exists() || !source.canRead()) return false
            val original = File(entry.originalPath)
            val parent = original.parentFile ?: return false
            if (!parent.exists() && !parent.mkdirs()) return false
            val destination = uniqueRestorePath(original)
            if (!moveWithoutDataLoss(source, destination)) return false
            try {
                writeEntries(context, readEntries(context).filterNot { it.id == entry.id })
            } catch (error: Exception) {
                moveWithoutDataLoss(destination, source)
                throw error
            }
            runCatching { MediaScannerConnection.scanFile(context, arrayOf(destination.absolutePath), null, null) }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun deletePermanently(context: Context, entry: TrashedFile): Boolean = synchronized(lock) {
        try {
            val file = File(entry.trashPath)
            if (file.exists() && !file.deleteRecursively()) return false
            writeEntries(context, readEntries(context).filterNot { it.id == entry.id })
            true
        } catch (_: Exception) {
            false
        }
    }

    fun empty(context: Context): Boolean = synchronized(lock) {
        val entries = readEntries(context)
        var allRemoved = true
        val remaining = entries.filter { entry ->
            val file = File(entry.trashPath)
            val removed = !file.exists() || file.deleteRecursively()
            if (!removed) allRemoved = false
            !removed
        }
        writeEntries(context, remaining)
        allRemoved
    }

    private fun fileSize(file: File): Long = if (file.isDirectory) {
        file.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
    } else file.length()

    private fun moveWithoutDataLoss(source: File, destination: File): Boolean {
        if (source.renameTo(destination)) return true
        val isDirectory = source.isDirectory
        try {
            if (isDirectory) source.copyRecursively(destination, overwrite = false)
            else source.copyTo(destination, overwrite = false)
        } catch (error: Exception) {
            destination.deleteRecursively()
            throw error
        }
        if (isDirectory) {
            // A recursive deletion can remove only some children. Keep the complete copy.
            return runCatching { source.deleteRecursively() }.getOrDefault(false)
        }
        if (source.delete()) return true
        destination.delete()
        return false
    }

    private fun uniqueRestorePath(original: File): File {
        if (!original.exists()) return original
        val extension = original.extension.takeIf { it.isNotEmpty() }?.let { ".$it" }.orEmpty()
        val base = original.name.removeSuffix(extension)
        var index = 1
        while (true) {
            val candidate = File(original.parentFile, "$base (restored $index)$extension")
            if (!candidate.exists()) return candidate
            index++
        }
    }

    private fun readEntries(context: Context): List<TrashedFile> = runCatching {
        val json = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(INDEX, "[]") ?: "[]"
        val array = JSONArray(json)
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            TrashedFile(
                id = item.optString("id"),
                name = item.optString("name"),
                originalPath = item.optString("original"),
                trashPath = item.optString("trash"),
                deletedAt = item.optLong("deletedAt"),
                sizeBytes = item.optLong("sizeBytes", 0L),
            ).takeIf { it.id.isNotBlank() && it.trashPath.isNotBlank() && it.originalPath.isNotBlank() }
        }
    }.getOrDefault(emptyList())

    private fun writeEntries(context: Context, entries: List<TrashedFile>) {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(JSONObject().apply {
                put("id", entry.id)
                put("name", entry.name)
                put("original", entry.originalPath)
                put("trash", entry.trashPath)
                put("deletedAt", entry.deletedAt)
                put("sizeBytes", entry.sizeBytes)
            })
        }
        check(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(INDEX, array.toString()).commit()) { "Could not save recycle-bin index" }
    }
}
