package com.crazylabs.localsendplus.finderstorage

import android.content.Context
import android.os.Environment
import android.webkit.MimeTypeMap
import com.crazylabs.localsendplus.data.SettingsStore
import com.crazylabs.localsendplus.ui.files.StorageAccess
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Sandboxed shared-storage adapter for wireless Finder browsing.
 * Enforces Android storage permissions, blocks path traversal, and assigns deterministic SHA-256 IDs.
 */
class FinderFileSystem(
    private val context: Context,
    private val settings: SettingsStore,
) {
    companion object {
        const val ROOT_ID = "__root__"
    }

    private val idToFile = ConcurrentHashMap<String, File>()

    fun rootDirectory(): File {
        return if (StorageAccess.hasFullAccess(context)) {
            Environment.getExternalStorageDirectory()
        } else {
            settings.prepareSaveDirectory()
        }
    }

    fun hasFullStorageAccess(): Boolean = StorageAccess.hasFullAccess(context)

    fun resolveItem(id: String): File? {
        if (id == ROOT_ID) return rootDirectory()
        val cached = idToFile[id]
        if (cached != null && isInsideRoot(cached)) {
            return cached
        }
        return null
    }

    fun itemDto(id: String): FinderItemDto? {
        if (id == ROOT_ID) {
            val root = rootDirectory()
            return FinderItemDto(
                id = ROOT_ID,
                parentId = ROOT_ID,
                name = "Android Storage",
                mimeType = "inode/directory",
                size = 0,
                isDirectory = true,
                modifiedAtEpochMs = root.lastModified(),
                version = "${root.lastModified()}",
            )
        }
        val file = resolveItem(id) ?: return null
        if (!file.exists()) return null
        return toDto(file)
    }

    fun listChildren(parentId: String, pageToken: String?, limit: Int = 100): FinderListResponseDto? {
        val parent = resolveItem(parentId) ?: return null
        if (!parent.exists() || !parent.isDirectory) return null

        val children = (parent.listFiles()?.toList() ?: emptyList())
            .filter { !it.name.startsWith(".localsend_tmp_") && isVisibleSharedEntry(it) }
            .sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))

        val offset = pageToken?.toIntOrNull()?.coerceAtLeast(0) ?: 0
        if (offset >= children.size) {
            return FinderListResponseDto(items = emptyList(), nextPageToken = null)
        }
        val safeLimit = limit.coerceIn(1, 500)
        val end = minOf(offset + safeLimit, children.size)
        val pageDtos = children.subList(offset, end).map { toDto(it) }
        val next = if (end < children.size) end.toString() else null
        return FinderListResponseDto(items = pageDtos, nextPageToken = next)
    }

    fun createFolder(parentId: String, name: String): Result<FinderItemDto> {
        val parent = resolveItem(parentId) ?: return Result.failure(IllegalArgumentException("Parent not found"))
        val cleanName = sanitizeName(name) ?: return Result.failure(IllegalArgumentException("Invalid folder name"))
        val target = File(parent, cleanName)
        if (!isInsideRoot(target)) return Result.failure(SecurityException("Path outside storage root"))
        if (target.exists()) return Result.failure(IllegalStateException("Already exists"))
        if (!target.mkdir()) return Result.failure(IllegalStateException("Could not create folder"))
        return Result.success(toDto(target))
    }

    fun uploadFile(parentId: String, filename: String, input: InputStream): Result<FinderItemDto> {
        val parent = resolveItem(parentId) ?: return Result.failure(IllegalArgumentException("Parent not found"))
        val cleanName = sanitizeName(filename) ?: return Result.failure(IllegalArgumentException("Invalid filename"))
        val target = File(parent, cleanName)
        if (!isInsideRoot(target)) return Result.failure(SecurityException("Path outside storage root"))

        val temp = File(parent, ".localsend_tmp_${System.nanoTime()}")
        return try {
            temp.outputStream().use { out ->
                val buf = ByteArray(128 * 1024)
                while (true) {
                    val r = input.read(buf)
                    if (r == -1) break
                    out.write(buf, 0, r)
                }
                out.flush()
            }
            if (target.exists() && !target.delete()) {
                temp.delete()
                return Result.failure(IllegalStateException("Failed to replace existing file"))
            }
            if (!temp.renameTo(target)) {
                temp.delete()
                return Result.failure(IllegalStateException("Failed to finalize uploaded file"))
            }
            Result.success(toDto(target))
        } catch (t: Throwable) {
            temp.delete()
            Result.failure(t)
        }
    }

    fun modifyItem(id: String, newName: String?, newParentId: String?): Result<FinderItemDto> {
        if (id == ROOT_ID) return Result.failure(IllegalArgumentException("Cannot modify root"))
        val source = resolveItem(id) ?: return Result.failure(NoSuchElementException("Item not found"))
        if (!source.exists()) return Result.failure(NoSuchElementException("Item not found"))

        val targetParent = if (newParentId != null) {
            resolveItem(newParentId) ?: return Result.failure(IllegalArgumentException("Destination parent not found"))
        } else {
            source.parentFile ?: rootDirectory()
        }
        val cleanName = if (newName != null) {
            sanitizeName(newName) ?: return Result.failure(IllegalArgumentException("Invalid name"))
        } else {
            source.name
        }
        val dest = File(targetParent, cleanName)
        if (!isInsideRoot(dest)) return Result.failure(SecurityException("Path outside storage root"))
        if (dest.absolutePath != source.absolutePath && dest.exists()) {
            return Result.failure(IllegalStateException("Target already exists"))
        }
        if (dest.absolutePath != source.absolutePath && !source.renameTo(dest)) {
            return Result.failure(IllegalStateException("Rename/move failed"))
        }
        idToFile.remove(id)
        return Result.success(toDto(dest))
    }

    fun deleteItem(id: String, recursive: Boolean): Result<Unit> {
        if (id == ROOT_ID) return Result.failure(IllegalArgumentException("Cannot delete root"))
        val target = resolveItem(id) ?: return Result.success(Unit)
        if (!target.exists()) return Result.success(Unit)
        if (target.isDirectory && (target.listFiles()?.isNotEmpty() == true) && !recursive) {
            return Result.failure(IllegalStateException("Directory not empty"))
        }
        val deleted = if (recursive) target.deleteRecursively() else target.delete()
        if (!deleted) return Result.failure(IllegalStateException("Delete failed"))
        idToFile.remove(id)
        return Result.success(Unit)
    }

    private fun toDto(file: File): FinderItemDto {
        val root = rootDirectory()
        val id = stableId(file, root)
        idToFile[id] = file

        val parentFile = file.parentFile
        val parentId = if (parentFile == null || parentFile.canonicalPath == root.canonicalPath) {
            ROOT_ID
        } else {
            val pid = stableId(parentFile, root)
            idToFile[pid] = parentFile
            pid
        }

        val writable = file.canWrite()
        return FinderItemDto(
            id = id,
            parentId = parentId,
            name = file.name,
            mimeType = if (file.isDirectory) "inode/directory" else guessMimeType(file.name),
            size = if (file.isDirectory) 0L else file.length(),
            isDirectory = file.isDirectory,
            modifiedAtEpochMs = file.lastModified(),
            version = "${file.lastModified()}-${file.length()}",
            canRead = file.canRead(),
            canWrite = writable,
            canRename = writable,
            canDelete = writable,
            canMove = writable,
        )
    }

    private fun stableId(file: File, root: File): String {
        val rootPath = root.canonicalPath
        val filePath = file.canonicalPath
        val rel = if (filePath == rootPath) "" else filePath.removePrefix(rootPath).trimStart(File.separatorChar)
        if (rel.isEmpty()) return ROOT_ID
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(rel.toByteArray(Charsets.UTF_8))
            .take(16)
            .joinToString("") { "%02x".format(it) }
        return "fs-$hash"
    }

    private fun isInsideRoot(file: File): Boolean {
        val rootCanon = runCatching { rootDirectory().canonicalPath }.getOrNull() ?: return false
        val targetCanon = runCatching { file.canonicalPath }.getOrNull() ?: return false
        return targetCanon == rootCanon || targetCanon.startsWith("$rootCanon${File.separator}")
    }

    private fun isVisibleSharedEntry(file: File): Boolean {
        // Never expose Android private app data directories (Android/data, Android/obb).
        val rootCanon = runCatching { rootDirectory().canonicalPath }.getOrNull() ?: return false
        val rel = file.canonicalPath.removePrefix(rootCanon).trimStart(File.separatorChar)
        if (rel == "Android/data" || rel.startsWith("Android/data/") ||
            rel == "Android/obb" || rel.startsWith("Android/obb/")) {
            return false
        }
        return true
    }

    private fun sanitizeName(name: String): String? {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || trimmed == "." || trimmed == ".." || trimmed.contains('/') || trimmed.contains('\\')) {
            return null
        }
        return trimmed
    }

    private fun guessMimeType(filename: String): String {
        val ext = filename.substringAfterLast('.', "").lowercase()
        if (ext.isEmpty()) return "application/octet-stream"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }
}
