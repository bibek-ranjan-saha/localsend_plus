package com.crazylabs.localsendplus.finderstorage

import java.io.File

internal class FinderShare(private val root: File) {
    fun resolve(parts: List<String>): File? {
        if (parts.any { part ->
                part.isEmpty() || part == "." || part == ".." ||
                    part.any { it == '/' || it == '\\' || it.isISOControl() }
            }) return null
        val file = parts.fold(root, ::File)
        return file.takeIf(::isVisible)
    }

    fun children(directory: File): List<File>? =
        directory.listFiles()?.filter(::isVisible)?.sortedBy { it.name }

    private fun isVisible(file: File): Boolean {
        val canonical = file.canonicalFile
        if (canonical == root) return file == root && file.isDirectory && file.canRead()
        val rootPrefix = root.path + File.separator
        if (canonical != file || !canonical.path.startsWith(rootPrefix)) return false
        val parts = canonical.path.removePrefix(rootPrefix).split(File.separatorChar)
        if (parts.size >= 2 && parts.first().equals("Android", ignoreCase = true) &&
            (parts[1].equals("data", ignoreCase = true) || parts[1].equals("obb", ignoreCase = true))
        ) return false
        if (parts.any { part ->
                part.startsWith(".receive-") || part.startsWith(".sftp-") ||
                    part.startsWith(".localsend_tmp_") || part.startsWith(".pending-") ||
                    part.startsWith(".trashed-") || part.endsWith(".localsend_tmp")
            }) return false
        return (canonical.isDirectory || canonical.isFile) && canonical.canRead()
    }
}
