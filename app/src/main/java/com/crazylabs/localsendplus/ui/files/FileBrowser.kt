package com.crazylabs.localsendplus.ui.files

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Border
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.components.AppIcon
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.FavoriteStar
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvCard
import com.crazylabs.localsendplus.ui.components.TvFocusFrame
import com.crazylabs.localsendplus.ui.components.rememberClickSound
import com.crazylabs.localsendplus.ui.components.rememberFocusScale
import com.crazylabs.localsendplus.ui.components.touchClickable
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File
import java.util.Locale
import android.text.format.DateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

enum class FileFilter { ALL, IMAGES, VIDEOS, MUSIC, DOCUMENTS, FAVORITES }

enum class FileSortMode { NAME, NEWEST, SIZE }

/**
 * A directory entry with the filesystem metadata captured during the IO
 * listing. Compose can read [isDirectory], [size] and [lastModified] while
 * drawing without making per-row stat calls on the main thread.
 */
data class BrowserEntry(
    val file: File,
    val isDirectory: Boolean,
    val size: Long,
    val lastModified: Long,
)

/**
 * Navigation state for a single browsing session.
 *
 * The trail is kept as an explicit stack rather than derived from
 * `File.parentFile`. That matters because a folder can be opened that is not
 * below the current trail (for example jumping straight to the app's receive
 * folder), and deriving it would then walk all the way up to the filesystem
 * root and show a path the user never visited.
 */
@Stable
class FileBrowserState(val root: File) {

    private val stack = mutableStateListOf(root)
    private val explicitLocationRoots = mutableSetOf<String>()

    val currentDir: File get() = stack.last()
    val currentRoot: File get() = stack.first()

    /** Bump to force the listing to re-read the directory (e.g. after delete). */
    var version by mutableStateOf(0)
        private set

    val canGoUp: Boolean get() = stack.size > 1

    /** The trail from the top of the session down to [currentDir]. */
    val breadcrumbs: List<File> get() = stack

    fun open(dir: File) {
        if (!dir.isDirectory) return

        // Deepest entry that is either the target itself or one of its
        // ancestors — everything below it is replaced by the new path.
        val anchor = stack.indices.lastOrNull { index ->
            val entry = stack[index]
            entry.absolutePath == dir.absolutePath || isAncestorOf(entry, dir)
        }

        if (anchor == null) {
            // Unrelated location (e.g. a receive folder outside this root):
            // treat it as a fresh trail so Back still makes sense.
            stack.clear()
            stack.add(dir)
            return
        }

        while (stack.size > anchor + 1) stack.removeAt(stack.lastIndex)
        if (stack.last().absolutePath != dir.absolutePath) stack.add(dir)
    }

    /** Open a known mounted location even when Android denies its first listing. */
    fun openLocation(dir: File) {
        explicitLocationRoots += dir.absolutePath
        stack.clear()
        stack.add(dir)
    }

    fun isExplicitLocationOrChild(dir: File): Boolean = explicitLocationRoots.any { path ->
        dir.absolutePath == path || dir.absolutePath.startsWith(path.trimEnd(File.separatorChar) + File.separator)
    }

    fun up() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    fun reset() {
        stack.clear()
        stack.add(root)
    }

    fun returnToCurrentRoot() {
        val activeRoot = currentRoot
        stack.clear()
        stack.add(activeRoot)
    }

    fun refresh() {
        version++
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

/**
 * A remote-friendly directory list with a breadcrumb trail.
 *
 * Behaviour mirrors a TV file manager: folders open in place, Back goes up one
 * level (the owning screen wires that up), and files either open or get toggled
 * into a multi-selection. The first row always receives focus so the D-pad is
 * usable the moment the list appears.
 *
 * [rootLabel] names the topmost crumb, so the trail reads "Storage / Movies /
 * Action" instead of exposing a raw path.
 */
@Composable
fun FileBrowser(
    state: FileBrowserState,
    emptyText: String,
    modifier: Modifier = Modifier,
    labels: Map<String, String> = emptyMap(),
    allowMultiSelect: Boolean = false,
    selectedPaths: Set<String> = emptySet(),
    onToggleSelect: (File) -> Unit = {},
    onOpenFile: (File) -> Unit = {},
    query: String = "",
    searchFromRoot: Boolean = false,
    filter: FileFilter = FileFilter.ALL,
    favoritePaths: Set<String> = emptySet(),
    onToggleFavorite: (File) -> Unit = {},
    onResultsChanged: (Int) -> Unit = {},
    /** False while a permission prompt should own the initial focus. */
    autoFocus: Boolean = true,
    /** Files in the current listing, for "Select all" style actions. */
    onVisibleFilesChanged: (List<File>) -> Unit = {},
    sortMode: FileSortMode = FileSortMode.NAME,
    showBreadcrumbs: Boolean = true,
    showFolderInSubtitle: Boolean = false,
    externalEntries: List<BrowserEntry>? = null,
    externalLoading: Boolean = false,
) {
    val dir = state.currentDir
    val version = state.version
    var entries by remember(dir) { mutableStateOf(emptyList<BrowserEntry>()) }
    var searching by remember { mutableStateOf(false) }
    var accessRestricted by remember(dir) { mutableStateOf(false) }
    val reportVisibleFiles by rememberUpdatedState(onVisibleFilesChanged)
    LaunchedEffect(dir, version, query, filter, favoritePaths, sortMode, externalEntries, externalLoading) {
        val term = query.trim()
        if (externalEntries != null) {
            searching = externalLoading
            accessRestricted = false
            val filtered = withContext(Dispatchers.IO) {
                externalEntries
                    .asSequence()
                    .filter { term.isBlank() || it.file.name.contains(term, ignoreCase = true) }
                    .toList()
                    .let { sortBrowserEntries(it, sortMode) }
            }
            entries = filtered
            onResultsChanged(filtered.size)
            reportVisibleFiles(filtered.filterNot { it.isDirectory }.map { it.file })
            searching = externalLoading
            return@LaunchedEffect
        }
        searching = term.isNotEmpty() || filter != FileFilter.ALL
        accessRestricted = false
        entries = emptyList()
        if (term.isNotEmpty()) delay(250)
        val result = withContext(Dispatchers.IO) {
            findEntries(
                directory = dir,
                searchRoot = state.currentRoot,
                searchFromRoot = searchFromRoot,
                isExplicitLocation = state::isExplicitLocationOrChild,
                query = term,
                filter = filter,
                favoritePaths = favoritePaths,
                sortMode = sortMode,
            )
        }
        entries = result.entries
        accessRestricted = result.accessRestricted
        onResultsChanged(entries.size)
        reportVisibleFiles(entries.filterNot { it.isDirectory }.map { it.file })
        searching = false
    }

    val firstFocus = remember(dir, filter) { FocusRequester() }
    val listState = rememberLazyListState()
    var initialFocusGranted by remember(dir, filter) { mutableStateOf(false) }
    LaunchedEffect(dir, filter, autoFocus, entries.isNotEmpty(), searching) {
        if (autoFocus && !initialFocusGranted && !searching && (entries.isNotEmpty() || state.canGoUp)) {
            if (runCatching { firstFocus.requestFocus() }.isSuccess) {
                initialFocusGranted = true
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (showBreadcrumbs) {
            BreadcrumbBar(state = state, labels = labels)
            Spacer(Modifier.size(10.dp))
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            // Leave room for the outside focus frame and focused scale at both
            // edges of the scroll viewport so the highlight cannot be clipped.
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (accessRestricted && entries.isNotEmpty()) {
                item(key = "__access_warning__") {
                    Text(
                        text = stringResource(R.string.file_access_restricted),
                        fontSize = 13.sp,
                        color = AppTheme.colors.warning,
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                    )
                }
            }
            if (showBreadcrumbs && state.canGoUp) {
                val parent = state.breadcrumbs.dropLast(1).lastOrNull()
                item(key = "__up__") {
                    BackRow(
                        // Only a fallback for the empty-folder case: the way
                        // back should never be what the remote lands on when
                        // there is content to browse.
                        modifier = if (entries.isEmpty()) {
                            Modifier.focusRequester(firstFocus)
                        } else {
                            Modifier
                        },
                        parentName = parent?.let { labels[it.absolutePath] ?: it.name }.orEmpty(),
                        onClick = { state.up() },
                    )
                }
            }

            if (entries.isEmpty()) {
                item(key = "__empty__") {
                    EmptyBrowserState(
                        accessRestricted = accessRestricted,
                        searching = searching,
                        query = query,
                        filter = filter,
                        emptyText = emptyText,
                    )
                }
            } else {
                items(entries, key = { it.file.absolutePath }) { entry ->
                    val file = entry.file
                    val isSelected = file.absolutePath in selectedPaths
                    val folderLabel = file.parentFile?.let { parent ->
                        labels[parent.absolutePath] ?: parent.name
                    }?.takeIf { it.isNotBlank() }
                    val subtitle = if (entry.isDirectory) {
                        stringResource(R.string.folder_label)
                    } else {
                        val sizeText = formatBytes(entry.size)
                        val dateText = formatShortRelativeDate(entry.lastModified)
                        val includeFolder = showFolderInSubtitle || query.isNotBlank() || filter != FileFilter.ALL
                        listOfNotNull(
                            sizeText,
                            if (includeFolder) folderLabel else null,
                            dateText,
                        ).joinToString(" · ")
                    }
                    BrowserRow(
                        // Focus lands on the first real entry, so entering a
                        // folder immediately offers its contents.
                        modifier = if (entry == entries.first()) {
                            Modifier.focusRequester(firstFocus)
                        } else {
                            Modifier
                        },
                        entry = entry,
                        badge = if (entry.isDirectory) "" else extensionBadge(file),
                        badgeColor = if (entry.isDirectory) {
                            AppTheme.colors.accentSecondary
                        } else {
                            AppTheme.colors.textMuted
                        },
                        title = file.name,
                        subtitle = subtitle,
                        selected = isSelected,
                        showCheckbox = allowMultiSelect,
                        onClick = {
                            when {
                                entry.isDirectory -> state.open(file)
                                allowMultiSelect -> onToggleSelect(file)
                                else -> onOpenFile(file)
                            }
                        },
                        favorite = file.absolutePath in favoritePaths,
                        onToggleFavorite = { onToggleFavorite(file) },
                    )
                }
            }
        }
        if (listState.canScrollForward || listState.canScrollBackward) {
            Text(
                text = "↕  " + stringResource(R.string.scroll_hint),
                fontSize = 11.sp,
                color = AppTheme.colors.textMuted,
                modifier = Modifier.align(Alignment.End).padding(top = 4.dp, end = 8.dp),
            )
        }
    }
}

@Composable
private fun EmptyBrowserState(
    accessRestricted: Boolean,
    searching: Boolean,
    query: String,
    filter: FileFilter,
    emptyText: String,
) {
    val colors = AppTheme.colors
    val plainEmpty = !accessRestricted && !searching &&
        query.isBlank() && filter == FileFilter.ALL
    val icon = if (accessRestricted || plainEmpty) AppIconKind.FOLDER else AppIconKind.FILE
    val tint = if (accessRestricted) colors.warning else colors.accent
    val message = when {
        accessRestricted -> stringResource(R.string.file_access_restricted)
        searching -> stringResource(R.string.file_searching)
        query.isNotBlank() -> stringResource(R.string.file_search_no_results, query)
        filter == FileFilter.FAVORITES -> stringResource(R.string.file_filter_favorites_empty)
        filter != FileFilter.ALL -> stringResource(R.string.file_filter_no_results)
        else -> stringResource(R.string.folder_empty_hint)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 34.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .background(tint.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                .border(1.dp, tint.copy(alpha = 0.22f), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(kind = icon, tint = tint, size = 28.dp)
        }
        Spacer(Modifier.size(14.dp))

        if (plainEmpty) {
            Text(
                text = emptyText,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.size(6.dp))
            Text(
                text = message,
                modifier = Modifier.widthIn(max = 420.dp),
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = colors.textMuted,
                textAlign = TextAlign.Center,
            )
        } else {
            Text(
                text = message,
                modifier = Modifier.widthIn(max = 480.dp),
                fontSize = 15.sp,
                lineHeight = 21.sp,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Directory traversal runs off the UI thread, is bounded, and skips hidden folders. */
private data class EntrySearchResult(
    val entries: List<BrowserEntry>,
    val accessRestricted: Boolean,
)

private fun File.toBrowserEntry(): BrowserEntry {
    val directory = isDirectory
    return BrowserEntry(
        file = this,
        isDirectory = directory,
        size = if (directory) 0L else length(),
        lastModified = lastModified(),
    )
}

private fun sortBrowserEntries(entries: List<BrowserEntry>, sortMode: FileSortMode): List<BrowserEntry> =
    when (sortMode) {
        FileSortMode.NAME -> entries.sortedWith(compareBy({ !it.isDirectory }, { it.file.name.lowercase(Locale.US) }))
        FileSortMode.NEWEST -> entries.sortedWith(compareBy<BrowserEntry> { !it.isDirectory }.thenByDescending { it.lastModified }.thenBy { it.file.name.lowercase(Locale.US) })
        FileSortMode.SIZE -> entries.sortedWith(compareBy<BrowserEntry> { !it.isDirectory }.thenByDescending { it.size }.thenBy { it.file.name.lowercase(Locale.US) })
    }

private fun formatShortRelativeDate(timestampMs: Long): String? {
    if (timestampMs <= 0L) return null
    return DateUtils.getRelativeTimeSpanString(
        timestampMs,
        System.currentTimeMillis(),
        DateUtils.DAY_IN_MILLIS,
        DateUtils.FORMAT_ABBREV_RELATIVE,
    ).toString()
}

private fun findEntries(
    directory: File,
    searchRoot: File,
    searchFromRoot: Boolean,
    isExplicitLocation: (File) -> Boolean,
    query: String,
    filter: FileFilter,
    favoritePaths: Set<String>,
    sortMode: FileSortMode = FileSortMode.NAME,
): EntrySearchResult {
    val term = query.lowercase()
    if (filter == FileFilter.FAVORITES) {
        val files = favoritePaths.asSequence().map(::File)
            .filter { it.exists() && !it.name.startsWith(".") }
            .filter { term.isBlank() || it.name.contains(term, ignoreCase = true) }
            .map { it.toBrowserEntry() }
            .take(500)
            .toList()
        return EntrySearchResult(sortBrowserEntries(files, sortMode), false)
    }

    val needsTree = term.isNotBlank() || filter != FileFilter.ALL
    val found = ArrayList<File>()
    var accessRestricted = false
    if (!needsTree) {
        val listed = try { directory.listFiles() } catch (_: SecurityException) { null }
        if (listed == null && (directory.isDirectory || directory.exists() || isExplicitLocation(directory))) {
            accessRestricted = true
        }
        listed?.filterNot { it.name.startsWith(".") }?.let(found::addAll)
    } else {
        // Category filters are library-wide from the current storage root.
        // Text search stays within the folder the user is currently browsing.
        val traversalRoot = when {
            term.isNotBlank() && searchFromRoot -> searchRoot
            term.isNotBlank() -> directory
            filter != FileFilter.ALL -> searchRoot
            else -> directory
        }
        val visited = HashSet<String>()
        fun visit(folder: File, depth: Int) {
            if (found.size >= 500 || depth > 40) return
            val canonicalPath = try {
                folder.canonicalPath
            } catch (_: SecurityException) {
                accessRestricted = true
                return
            }
            if (!visited.add(canonicalPath)) return
            val children = try { folder.listFiles() } catch (_: SecurityException) { null }
            if (children == null && (folder.isDirectory || folder.exists() || isExplicitLocation(folder))) {
                accessRestricted = true
                return
            }
            children?.forEach { child ->
                if (found.size >= 500 || child.name.startsWith(".")) return@forEach
                val matchesName = term.isBlank() || child.name.contains(term, ignoreCase = true)
                if (child.isDirectory) {
                    runCatching { visit(child, depth + 1) }
                } else if (matchesName && filter.matches(child)) {
                    found += child
                }
            }
        }
        runCatching { visit(traversalRoot, 0) }
    }
    val rawEntries = found
        .filter { filter.matches(it) && (term.isBlank() || it.name.contains(term, ignoreCase = true)) }
        .distinctBy { it.absolutePath }
        .map { it.toBrowserEntry() }
    return EntrySearchResult(sortBrowserEntries(rawEntries, sortMode), accessRestricted)
}

/**
 * The path trail. Each crumb is a real button, so the user can jump several
 * levels up with a single press instead of backing out one folder at a time.
 * The bar scrolls horizontally when the path is deep, and the last crumb is
 * marked as the current location.
 *
 * [labels] renames well-known folders (the storage root, the receive folder) so
 * the trail reads "Storage › Received files › Holiday" rather than exposing raw
 * directory names.
 */
@Composable
private fun BreadcrumbBar(
    state: FileBrowserState,
    labels: Map<String, String>,
) {
    val colors = AppTheme.colors
    val crumbs = state.breadcrumbs

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            // Padding belongs inside the scroll viewport: the focused crumb
            // grows by a few percent, and the scroll container clips anything
            // painted outside its bounds. Without this the ring loses its
            // top/bottom edge and the first/last crumb touches the viewport.
            // Keep the horizontal inset identical to the file rows so the
            // trail, the back affordance and the list share one left gutter.
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        // Keep a real gap around the separator so the focused button can grow
        // without covering the chevron.
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        crumbs.forEachIndexed { index, file ->
            val isLast = index == crumbs.lastIndex
            val label = labels[file.absolutePath] ?: file.name

            TvButton(
                label = label,
                compact = true,
                // The last crumb is where the user already is; keeping it out
                // of the focus order removes a dead end from D-pad traversal.
                focusable = !isLast,
                containerColor = if (isLast) colors.accent.copy(alpha = 0.22f) else colors.surface,
                contentColor = if (isLast) colors.textPrimary else colors.textSecondary,
                onClick = { state.open(file) },
            )

            if (!isLast) {
                Text(
                    text = "\u203a",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textSecondary,
                )
            }
        }
    }
}

/**
 * The way back up: a compact pill that sits in the same left gutter as the
 * breadcrumb trail, rather than a full-width bar. Keeping it button-sized makes
 * it read as one more navigation control instead of a banner, and left-aligning
 * it means its edge lines up with the crumbs and the file cards above and below.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun BackRow(
    parentName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val gate = LocalControlsFocusable.current
    var focused by remember { mutableStateOf(false) }
    val clickSound = rememberClickSound()
    val shape = RoundedCornerShape(10.dp)
    val label = if (parentName.isBlank()) {
        stringResource(R.string.go_back)
    } else {
        stringResource(R.string.back_to_folder, parentName)
    }
    val container by animateColorAsState(
        targetValue = if (focused) colors.accent else colors.surface,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(160),
        label = "backContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = if (focused) colors.onAccent else colors.textPrimary,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(160),
        label = "backContent",
    )
    val borderColor by animateColorAsState(
        targetValue = if (focused) colors.accent else colors.cardBorder.copy(alpha = 0.55f),
        animationSpec = if (AppTheme.simpleUi) snap() else tween(160),
        label = "backBorder",
    )
    // Grows like every other control, but the row keeps it anchored to the
    // left gutter so the pop never pushes it out of alignment.
    val scale = rememberFocusScale(focused)

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
    ) {
        TvFocusFrame(
            focused = focused,
            cornerRadius = 10.dp,
            ringColor = colors.focusRing,
            modifier = Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        ) {
            val activate = {
                clickSound()
                onClick()
            }
            Surface(
                onClick = activate,
                modifier = Modifier
                    .height(40.dp)
                    .touchClickable(enabled = gate, onClick = activate)
                    .focusProperties { canFocus = gate }
                    .onFocusChanged { focused = it.isFocused },
                shape = ClickableSurfaceDefaults.shape(shape),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = container,
                    focusedContainerColor = container,
                ),
                border = ClickableSurfaceDefaults.border(
                    border = Border(
                        border = BorderStroke(1.dp, borderColor),
                        shape = shape,
                    ),
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.97f),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "\u2039",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = contentColor,
                    )
                    Text(
                        text = label,
                        modifier = Modifier.widthIn(max = 300.dp),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private fun extensionBadge(file: File): String {
    val ext = file.extension.uppercase()
    return if (ext.isBlank()) "FILE" else ext.take(4)
}

private fun FileFilter.matches(file: File): Boolean {
    if (this == FileFilter.ALL || this == FileFilter.FAVORITES || file.isDirectory) return true
    val ext = file.extension.lowercase(Locale.US)
    return when (this) {
        FileFilter.IMAGES -> ext in MediaImageExtensions
        FileFilter.VIDEOS -> ext in MediaVideoExtensions
        FileFilter.MUSIC -> ext in MediaAudioExtensions
        FileFilter.DOCUMENTS -> ext in MediaDocumentExtensions
        else -> true
    }
}

@Composable
private fun BrowserRow(
    entry: BrowserEntry,
    badge: String,
    badgeColor: Color,
    title: String,
    subtitle: String,
    selected: Boolean,
    showCheckbox: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    favorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
) {
    val colors = AppTheme.colors
    val file = entry.file
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TvCard(
            onClick = onClick,
            modifier = Modifier.weight(1f),
            selected = selected,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 66.dp, height = 46.dp)
                        .background(color = colors.surface, shape = RoundedCornerShape(8.dp))
                        .border(
                            width = 1.dp,
                            color = colors.cardBorder.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(8.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (entry.isDirectory) {
                        AppIcon(kind = AppIconKind.FOLDER, tint = badgeColor, size = 24.dp)
                    } else {
                        FileThumbnail(
                            file = file,
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 8.dp,
                            knownSize = entry.size,
                            knownLastModified = entry.lastModified,
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        fontSize = 13.sp,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (!showCheckbox && badge.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .background(colors.surface, RoundedCornerShape(6.dp))
                            .border(1.dp, colors.cardBorder.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = badge,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textSecondary,
                        )
                    }
                }

                if (showCheckbox) {
                    val boxColor by animateColorAsState(
                        targetValue = if (selected) colors.accent else Color.Transparent,
                        animationSpec = if (AppTheme.simpleUi) snap() else tween(150),
                        label = "checkbox",
                    )
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .background(color = boxColor, shape = RoundedCornerShape(6.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Text("\u2713", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                } else if (selected) {
                    Text("\u2713", fontSize = 16.sp, color = colors.success)
                }
            }
        }

        // A separate control outside the row card looks like a real action and
        // removes the nested-focus ambiguity the old in-card text star had.
        // It is available for folders as well as files.
        if (!showCheckbox) {
            FavoriteAction(
                favorite = favorite,
                onToggle = onToggleFavorite,
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun FavoriteAction(
    favorite: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val clickSound = rememberClickSound()
    var focused by remember { mutableStateOf(false) }
    val scale = rememberFocusScale(focused)
    val canFocus = LocalControlsFocusable.current
    val description = stringResource(
        if (favorite) R.string.favorite_remove else R.string.favorite_add,
    )
    val shape = RoundedCornerShape(13.dp)

    // A taller, softer tile reads as a deliberate trailing action instead of a
    // tiny square floating beside the row. The active state gets a warm glow;
    // when it is empty it stays quiet and lets the file card lead.
    val container by animateColorAsState(
        targetValue = when {
            favorite -> colors.warning.copy(alpha = 0.14f)
            focused -> colors.accent.copy(alpha = 0.11f)
            else -> colors.surface.copy(alpha = 0.55f)
        },
        animationSpec = if (AppTheme.simpleUi) snap() else tween(180),
        label = "favorite-container",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            favorite -> colors.warning.copy(alpha = 0.34f)
            focused -> colors.accent.copy(alpha = 0.50f)
            else -> colors.cardBorder.copy(alpha = 0.42f)
        },
        animationSpec = if (AppTheme.simpleUi) snap() else tween(180),
        label = "favorite-border",
    )
    val starTint by animateColorAsState(
        targetValue = when {
            favorite -> colors.warning
            focused -> colors.accent
            else -> colors.textSecondary
        },
        animationSpec = if (AppTheme.simpleUi) snap() else tween(160),
        label = "favorite-star",
    )
    val starScale by animateFloatAsState(
        targetValue = if (favorite) 1.08f else 1f,
        animationSpec = if (AppTheme.simpleUi) snap() else spring(
            dampingRatio = 0.48f,
            stiffness = 560f,
        ),
        label = "favorite-star-scale",
    )

    TvFocusFrame(
        focused = focused,
        cornerRadius = 14.dp,
        ringColor = colors.focusRing,
        modifier = modifier
            .height(60.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
    ) {
        val activate = {
            clickSound()
            onToggle()
        }
        Surface(
            onClick = activate,
            modifier = Modifier
                .width(48.dp)
                .fillMaxHeight()
                .touchClickable(enabled = canFocus, onClick = activate)
                .focusProperties { this.canFocus = canFocus }
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = description },
            shape = ClickableSurfaceDefaults.shape(shape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = container,
                focusedContainerColor = container,
            ),
            border = ClickableSurfaceDefaults.border(
                border = Border(
                    border = BorderStroke(1.dp, borderColor),
                    shape = shape,
                ),
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.95f),
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                if (favorite) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(
                                brush = Brush.radialGradient(
                                    listOf(
                                        colors.warning.copy(alpha = 0.24f),
                                        Color.Transparent,
                                    ),
                                ),
                                shape = CircleShape,
                            ),
                    )
                }
                FavoriteStar(
                    filled = favorite,
                    tint = starTint,
                    modifier = Modifier.graphicsLayer {
                        scaleX = starScale
                        scaleY = starScale
                    },
                    size = 24.dp,
                )
            }
        }
    }
}
