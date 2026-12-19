package com.crazylabs.localsendplus.ui.files

import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.crazylabs.localsendplus.data.files.FileTrash
import java.io.File
import java.util.Locale

enum class FileFilter { ALL, IMAGES, VIDEOS, MUSIC, DOCUMENTS }

enum class FileSortMode { NAME, NEWEST, SIZE }

data class BrowserEntry(
    val file: File,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long,
)

@Stable
class FileBrowserState(val root: File) {
    private val stack = mutableStateListOf(root)
    private val explicitLocationRoots = mutableSetOf<String>()

    val currentDir: File get() = stack.last()
    val currentRoot: File get() = stack.first()
    var version by mutableStateOf(0)
        private set
    internal var removedEntries by mutableStateOf(emptyList<File>())
        private set
    internal var removalVersion by mutableStateOf(0)
        private set
    val canGoUp: Boolean get() = stack.size > 1
    val breadcrumbs: List<File> get() = stack

    fun open(dir: File, verifiedDirectory: Boolean = false) {
        if (!verifiedDirectory && !dir.isDirectory) return
        val anchor = stack.indices.lastOrNull { i ->
            stack[i].absolutePath == dir.absolutePath || isAncestorOf(stack[i], dir)
        }
        if (anchor == null) {
            stack.clear()
            stack.add(dir)
            return
        }
        while (stack.size > anchor + 1) stack.removeAt(stack.lastIndex)
        if (stack.last().absolutePath != dir.absolutePath) stack.add(dir)
    }

    fun openLocation(dir: File) {
        explicitLocationRoots += dir.absolutePath
        stack.clear()
        stack.add(dir)
    }

    fun isExplicitLocationOrChild(dir: File): Boolean = explicitLocationRoots.any { path ->
        dir.absolutePath == path || dir.absolutePath.startsWith(path.trimEnd(File.separatorChar) + File.separator)
    }

    fun up() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun reset() { stack.clear(); stack.add(root) }
    fun returnToCurrentRoot() { val r = currentRoot; stack.clear(); stack.add(r) }
    fun refresh() { version++ }

    internal fun hideRemovedEntries(files: List<File>) {
        removedEntries = files
        removalVersion = version + 1
    }

    private fun isAncestorOf(ancestor: File, file: File): Boolean {
        var parent = file.parentFile
        while (parent != null) {
            if (parent.absolutePath == ancestor.absolutePath) return true
            parent = parent.parentFile
        }
        return false
    }
}

@Composable
fun rememberFileBrowserState(root: File): FileBrowserState = remember(root) { FileBrowserState(root) }

internal data class EntrySearchResult(val entries: List<BrowserEntry>, val accessRestricted: Boolean)

private fun File.toBrowserEntry(): BrowserEntry {
    val dir = isDirectory
    return BrowserEntry(this, dir, if (dir) 0L else length(), lastModified())
}

internal fun sortBrowserEntries(entries: List<BrowserEntry>, sortMode: FileSortMode): List<BrowserEntry> = when (sortMode) {
    FileSortMode.NAME -> entries.sortedWith(compareBy({ !it.isDirectory }, { it.file.name.lowercase(Locale.US) }))
    FileSortMode.NEWEST -> entries.sortedWith(compareBy<BrowserEntry> { !it.isDirectory }.thenByDescending { it.lastModified }.thenBy { it.file.name.lowercase(Locale.US) })
    FileSortMode.SIZE -> entries.sortedWith(compareBy<BrowserEntry> { !it.isDirectory }.thenByDescending { it.size }.thenBy { it.file.name.lowercase(Locale.US) })
}

internal fun formatShortRelativeDate(timestampMs: Long): String? {
    if (timestampMs <= 0L) return null
    return DateUtils.getRelativeTimeSpanString(timestampMs, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString()
}

internal fun FileFilter.matches(file: File): Boolean {
    if (this == FileFilter.ALL || file.isDirectory) return true
    val ext = file.extension.lowercase(Locale.US)
    return when (this) {
        FileFilter.IMAGES -> ext in MediaImageExtensions
        FileFilter.VIDEOS -> ext in MediaVideoExtensions
        FileFilter.MUSIC -> ext in MediaAudioExtensions
        FileFilter.DOCUMENTS -> ext in MediaDocumentExtensions
        FileFilter.ALL -> true
    }
}

internal fun findEntries(
    directory: File,
    searchRoot: File,
    searchFromRoot: Boolean,
    isExplicitLocation: (File) -> Boolean,
    query: String,
    filter: FileFilter,
    sortMode: FileSortMode = FileSortMode.NAME,
    trashDirectory: File,
): EntrySearchResult {
    val term = query.lowercase()

    val needsTree = term.isNotBlank() || filter != FileFilter.ALL
    val found = ArrayList<File>()
    var accessRestricted = false
    val canonicalDirectory = runCatching { directory.canonicalFile }.getOrDefault(directory)
    if (FileTrash.contains(trashDirectory, canonicalDirectory)) return EntrySearchResult(emptyList(), false)
    if (!needsTree) {
        val listed = try { directory.listFiles() } catch (_: SecurityException) { null }
        if (listed == null && (directory.isDirectory || directory.exists() || isExplicitLocation(directory))) accessRestricted = true
        listed?.filterNot {
            it.name.startsWith(".") || FileTrash.contains(trashDirectory, File(canonicalDirectory, it.name))
        }?.let(found::addAll)
    } else {
        val traversalRoot = when {
            term.isNotBlank() && searchFromRoot -> searchRoot
            term.isNotBlank() -> directory
            filter != FileFilter.ALL -> searchRoot
            else -> directory
        }
        val visited = HashSet<String>()
        fun visit(folder: File, depth: Int) {
            if (found.size >= 500 || depth > 40) return
            val canonical = try { folder.canonicalFile } catch (_: SecurityException) { accessRestricted = true; return }
            if (FileTrash.contains(trashDirectory, canonical) || !visited.add(canonical.path)) return
            val children = try { folder.listFiles() } catch (_: SecurityException) { null }
            if (children == null && (folder.isDirectory || folder.exists() || isExplicitLocation(folder))) { accessRestricted = true; return }
            children?.forEach { child ->
                if (found.size >= 500 || child.name.startsWith(".")) return@forEach
                val matchesName = term.isBlank() || child.name.contains(term, ignoreCase = true)
                if (child.isDirectory) runCatching { visit(child, depth + 1) }
                else if (matchesName && filter.matches(child)) found += child
            }
        }
        runCatching { visit(traversalRoot, 0) }
    }
    val rawEntries = found.filter { filter.matches(it) && (term.isBlank() || it.name.contains(term, ignoreCase = true)) }
        .distinctBy { it.absolutePath }.map { it.toBrowserEntry() }
    return EntrySearchResult(sortBrowserEntries(rawEntries, sortMode), accessRestricted)
}
