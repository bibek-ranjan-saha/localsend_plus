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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

enum class FileFilter { ALL, IMAGES, VIDEOS, MUSIC, DOCUMENTS, FAVORITES }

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

    /** Last focused entry per folder, so going back up lands where you were. */
    internal val focusMemory = HashMap<String, String>()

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

/** How a listing is ordered. Folders always come first. */
enum class SortOrder { NAME, DATE, SIZE }

/**
 * A remote- and touch-friendly directory list with a breadcrumb trail.
 *
 * - Tap / OK on a folder opens it; on a file opens it ([onOpenFile]).
 * - In selection mode ([allowMultiSelect]) a tap toggles the item instead.
 * - Long-press (touch, or holding OK on a remote) calls [onLongPress], which
 *   the File Manager uses to start a selection with that item.
 *
 * The first row receives focus so the D-pad is usable the moment it appears.
 */
@Composable
fun FileBrowser(
    state: FileBrowserState,
    emptyText: String,
    modifier: Modifier = Modifier,
    labels: Map<String, String> = emptyMap(),
    allowMultiSelect: Boolean = false,
    /** In selection mode, folders toggle too (File Manager) instead of opening (Send). */
    selectFolders: Boolean = false,
    selectedPaths: Set<String> = emptySet(),
    onToggleSelect: (File) -> Unit = {},
    onOpenFile: (File) -> Unit = {},
    onLongPress: ((File) -> Unit)? = null,
    /**
     * Shows a "⋮" button on every row (and answers the remote's Menu key) so
     * actions open right where focus already is — no trip to a toolbar.
     */
    onItemMenu: ((File) -> Unit)? = null,
    /** Bump to put focus back on the row that had it (after a dialog/menu closes). */
    restoreFocusSignal: Int = 0,
    query: String = "",
    searchFromRoot: Boolean = false,
    filter: FileFilter = FileFilter.ALL,
    sortOrder: SortOrder = SortOrder.NAME,
    favoritePaths: Set<String> = emptySet(),
    @Suppress("UNUSED_PARAMETER") onToggleFavorite: (File) -> Unit = {},
    onResultsChanged: (Int) -> Unit = {},
    /** False while a permission prompt should own the initial focus. */
    autoFocus: Boolean = true,
    /** Files in the current listing, for "Select all" style actions. */
    onVisibleFilesChanged: (List<File>) -> Unit = {},
    /** Every entry (files and folders) in the current listing. */
    onVisibleEntriesChanged: (List<File>) -> Unit = {},
) {
    val dir = state.currentDir
    val version = state.version
    var entries by remember(dir) { mutableStateOf(emptyList<BrowserEntry>()) }
    var searching by remember { mutableStateOf(false) }
    var accessRestricted by remember(dir) { mutableStateOf(false) }
    var loaded by remember(dir) { mutableStateOf(false) }
    val reportVisibleFiles by rememberUpdatedState(onVisibleFilesChanged)
    val reportVisibleEntries by rememberUpdatedState(onVisibleEntriesChanged)
    val reportResults by rememberUpdatedState(onResultsChanged)
    val isSearch = query.isNotBlank() || filter != FileFilter.ALL
    LaunchedEffect(dir, version, query, filter, favoritePaths, sortOrder) {
        val term = query.trim()
        searching = term.isNotEmpty() || filter != FileFilter.ALL
        accessRestricted = false
        if (term.isNotEmpty()) delay(350)
        val result = withContext(Dispatchers.IO) {
            findEntries(
                directory = dir,
                searchRoot = state.currentRoot,
                searchFromRoot = searchFromRoot,
                isExplicitLocation = state::isExplicitLocationOrChild,
                query = term,
                filter = filter,
                favoritePaths = favoritePaths,
                sortOrder = sortOrder,
            )
        }
        entries = result.entries
        accessRestricted = result.accessRestricted
        reportResults(entries.size)
        reportVisibleFiles(entries.filterNot { it.isDirectory }.map { it.file })
        reportVisibleEntries(entries.map { it.file })
        searching = false
        loaded = true
    }

    val firstFocus = remember(dir) { FocusRequester() }
    val restoreFocus = remember(dir) { FocusRequester() }
    var lastFocusedPath by remember(dir) { mutableStateOf(state.focusMemory[dir.absolutePath]) }
    val listState = rememberLazyListState()
    val headerCount = (if (accessRestricted && entries.isNotEmpty()) 1 else 0) +
        (if (state.canGoUp && !isSearch) 1 else 0)

    /** Focus the remembered row (scrolling it into view first), else the first row. */
    suspend fun focusRememberedOrFirst() {
        val index = lastFocusedPath?.let { path -> entries.indexOfFirst { it.file.absolutePath == path } } ?: -1
        if (index >= 0) {
            runCatching { listState.scrollToItem(index + headerCount) }
            withFrameNanos { }
            if (runCatching { restoreFocus.requestFocus() }.isSuccess) return
        }
        runCatching { firstFocus.requestFocus() }
    }

    // Once a folder's listing is ready, land on the row you last used there
    // (e.g. the folder you just backed out of), or on the first row.
    var focusPending by remember(dir) { mutableStateOf(true) }
    LaunchedEffect(loaded, autoFocus) {
        if (!loaded || !autoFocus || !focusPending) return@LaunchedEffect
        focusPending = false
        withFrameNanos { }
        focusRememberedOrFirst()
    }
    LaunchedEffect(restoreFocusSignal) {
        if (restoreFocusSignal <= 0) return@LaunchedEffect
        // Wait for the closing popup to give focus back to the page.
        delay(60)
        focusRememberedOrFirst()
    }
    // A new folder or a new search starts at the top, not mid-scroll.
    LaunchedEffect(dir, query, filter, sortOrder) {
        runCatching { listState.scrollToItem(0) }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Breadcrumbs describe a folder; a search or a type filter spans many,
        // so the trail would only mislead there.
        if (!isSearch) {
            BreadcrumbBar(state = state, labels = labels)
            Spacer(Modifier.size(4.dp))
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            // Leave room for the outside focus frame and focused scale at both
            // edges of the scroll viewport so the highlight cannot be clipped.
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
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
            if (state.canGoUp && !isSearch) {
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
                    val canSelect = allowMultiSelect && (selectFolders || !entry.isDirectory)
                    val path = file.absolutePath
                    BrowserRow(
                        // Focus lands on the first real entry, so entering a
                        // folder immediately offers its contents.
                        modifier = Modifier
                            .then(if (entry == entries.first()) Modifier.focusRequester(firstFocus) else Modifier)
                            .then(if (path == lastFocusedPath) Modifier.focusRequester(restoreFocus) else Modifier)
                            .onFocusChanged {
                                if (it.hasFocus) {
                                    lastFocusedPath = path
                                    state.focusMemory[dir.absolutePath] = path
                                }
                            },
                        entry = entry,
                        subtitle = entrySubtitle(entry, showLocation = isSearch, labels = labels),
                        selected = isSelected,
                        showCheckbox = canSelect,
                        favorite = file.absolutePath in favoritePaths,
                        onClick = {
                            when {
                                canSelect -> onToggleSelect(file)
                                entry.isDirectory -> state.open(file)
                                else -> onOpenFile(file)
                            }
                        },
                        onLongClick = onLongPress?.let { handler -> { handler(file) } },
                        onMenu = onItemMenu?.let { handler -> { handler(file) } },
                    )
                }
            }
        }
    }
}

/** "4.2 MB · 3 Dec 2026", plus the containing folder for search results. */
@Composable
private fun entrySubtitle(entry: BrowserEntry, showLocation: Boolean, labels: Map<String, String>): String {
    val date = remember(entry.lastModified) {
        if (entry.lastModified <= 0L) "" else
            java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(entry.lastModified))
    }
    val base = if (entry.isDirectory) {
        if (date.isBlank()) stringResource(R.string.folder_label)
        else stringResource(R.string.fm_folder_subtitle, date)
    } else {
        if (date.isBlank()) formatBytes(entry.size)
        else stringResource(R.string.fm_file_subtitle, formatBytes(entry.size), date)
    }
    if (!showLocation) return base
    val parent = entry.file.parentFile ?: return base
    val where = labels[parent.absolutePath] ?: parent.name
    return "$base · $where"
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

private fun findEntries(
    directory: File,
    searchRoot: File,
    searchFromRoot: Boolean,
    isExplicitLocation: (File) -> Boolean,
    query: String,
    filter: FileFilter,
    favoritePaths: Set<String>,
    sortOrder: SortOrder = SortOrder.NAME,
): EntrySearchResult {
    val term = query.lowercase()
    if (filter == FileFilter.FAVORITES) {
        val files = favoritePaths.asSequence().map(::File)
            .filter { it.exists() && !it.name.startsWith(".") }
            .filter { term.isBlank() || it.name.contains(term, ignoreCase = true) }
            .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            .take(500)
            .toList()
        return EntrySearchResult(files.map { it.toBrowserEntry() }.sortedWith(sortOrder.comparator()), false)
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
    val entries = found
        .filter { filter.matches(it) && (term.isBlank() || it.name.contains(term, ignoreCase = true)) }
        .distinctBy { it.absolutePath }
        .map { it.toBrowserEntry() }
        .sortedWith(sortOrder.comparator())
    return EntrySearchResult(entries, accessRestricted)
}

private fun SortOrder.comparator(): Comparator<BrowserEntry> {
    val foldersFirst = compareBy<BrowserEntry> { !it.isDirectory }
    val byName = compareBy<BrowserEntry> { it.file.name.lowercase() }
    return when (this) {
        SortOrder.NAME -> foldersFirst.then(byName)
        SortOrder.DATE -> foldersFirst.thenByDescending { it.lastModified }.then(byName)
        SortOrder.SIZE -> foldersFirst.thenByDescending { it.size }.then(byName)
    }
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
    val scroll = rememberScrollState()
    // Deep paths keep the current folder in view instead of the root.
    LaunchedEffect(crumbs.size, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scroll)
            // Padding belongs inside the scroll viewport: the focused crumb
            // grows by a few percent, and the scroll container clips anything
            // painted outside its bounds. Without this the ring loses its
            // top/bottom edge and the first/last crumb touches the viewport.
            // Keep the horizontal inset identical to the file rows so the
            // trail, the back affordance and the list share one left gutter.
            .padding(horizontal = 12.dp, vertical = 6.dp),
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

/**
 * One file or folder. A single card with a large icon/thumbnail, the name, and a
 * quiet one-line subtitle. Selection shows as a filled check on the icon; a
 * favourite shows as a small star after the name.
 */
@Composable
private fun BrowserRow(
    entry: BrowserEntry,
    subtitle: String,
    selected: Boolean,
    showCheckbox: Boolean,
    favorite: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onMenu: (() -> Unit)? = null,
) {
    val colors = AppTheme.colors
    val moreLabel = stringResource(R.string.fm_more_actions)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .onPreviewKeyEvent { event ->
                // The remote's Menu key opens the same actions as "⋮".
                if (onMenu != null && event.key == Key.Menu) {
                    if (event.type == KeyEventType.KeyUp) onMenu()
                    true
                } else false
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BrowserRowCard(
            entry = entry,
            subtitle = subtitle,
            selected = selected,
            showCheckbox = showCheckbox,
            favorite = favorite,
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = Modifier.weight(1f),
        )
        if (onMenu != null) {
            TvButton(
                label = "\u22EE",
                modifier = Modifier.semantics { contentDescription = moreLabel },
                containerColor = colors.surface,
                contentColor = colors.textPrimary,
                onClick = onMenu,
            )
        }
    }
}

@Composable
private fun BrowserRowCard(
    entry: BrowserEntry,
    subtitle: String,
    selected: Boolean,
    showCheckbox: Boolean,
    favorite: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val file = entry.file
    TvCard(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.fillMaxWidth(),
        selected = selected,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (entry.isDirectory) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.accentSecondary.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppIcon(kind = AppIconKind.FOLDER, tint = colors.accentSecondary, size = 26.dp)
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.surface, RoundedCornerShape(12.dp)),
                    ) {
                        FileThumbnail(
                            file = file,
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 12.dp,
                            knownSize = entry.size,
                            knownLastModified = entry.lastModified,
                        )
                    }
                }
                if (selected) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.accent.copy(alpha = 0.82f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("\u2713", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.onAccent)
                    }
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = file.name,
                        modifier = Modifier.weight(1f, fill = false),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (favorite) {
                        Spacer(Modifier.width(6.dp))
                        FavoriteStar(filled = true, tint = colors.warning, size = 14.dp)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
                        .background(color = boxColor, shape = CircleShape)
                        .border(
                            width = 2.dp,
                            color = if (selected) colors.accent else colors.textMuted.copy(alpha = 0.6f),
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Text("\u2713", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = colors.onAccent)
                    }
                }
            } else if (entry.isDirectory) {
                Text("\u203a", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.textMuted)
            }
        }
    }
}
