package com.crazylabs.localsendplus.ui.files

import java.io.File

/** Directory traversal runs off the UI thread, is bounded, and skips hidden folders. */
internal fun findEntries(
    directory: File,
    searchRoot: File,
    query: String,
    filter: FileFilter,
    favoritePaths: Set<String>,
): List<File> {
    val term = query.lowercase()
    if (filter == FileFilter.FAVORITES) {
        return favoritePaths.asSequence().map(::File).filter { it.exists() && !it.name.startsWith(".") }
            .filter { term.isBlank() || it.name.contains(term, ignoreCase = true) }
            .sortedBy { it.name.lowercase() }.take(500).toList()
    }

    val needsTree = term.isNotBlank() || filter != FileFilter.ALL
    val found = ArrayList<File>()
    if (!needsTree) {
        directory.listFiles()?.filterNot { it.name.startsWith(".") }?.let(found::addAll)
    } else {
        val visited = HashSet<String>()
        fun visit(folder: File, depth: Int) {
            if (found.size >= 500 || depth > 40 || !visited.add(folder.canonicalPath)) return
            folder.listFiles()?.forEach { child ->
                if (found.size >= 500 || child.name.startsWith(".")) return@forEach
                val matchesName = term.isBlank() || child.name.contains(term, ignoreCase = true)
                if (matchesName && filter.matches(child)) found += child
                if (child.isDirectory) runCatching { visit(child, depth + 1) }
            }
        }
        runCatching { visit(searchRoot, 0) }
    }
    return found.filter { filter.matches(it) && (term.isBlank() || it.name.contains(term, ignoreCase = true)) }
        .distinctBy { it.absolutePath }
        .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
}

internal fun extensionBadge(file: File): String {
    val ext = file.extension.uppercase()
    return if (ext.isBlank()) "FILE" else ext.take(4)
}

private fun FileFilter.matches(file: File): Boolean {
    if (this == FileFilter.ALL || this == FileFilter.FAVORITES || file.isDirectory) return true
    val ext = file.extension.lowercase()
    return when (this) {
        FileFilter.IMAGES -> ext in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp")
        FileFilter.VIDEOS -> ext in setOf("mp4", "mkv", "webm", "avi", "mov", "3gp")
        FileFilter.MUSIC -> ext in setOf("mp3", "m4a", "aac", "flac", "wav", "ogg")
        FileFilter.DOCUMENTS -> ext in setOf("pdf", "txt", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "zip")
        else -> true
    }
}
