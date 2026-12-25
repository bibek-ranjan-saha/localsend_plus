package com.crazylabs.localsendplus.ui.files

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.files.FileTrash
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.components.RequestInitialFocus
import com.crazylabs.localsendplus.ui.components.StaggeredAppear
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@OptIn(ExperimentalTvMaterial3Api::class)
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
    onResultsChanged: (Int) -> Unit = {},
    autoFocus: Boolean = true,
    onVisibleFilesChanged: (List<File>) -> Unit = {},
    sortMode: FileSortMode = FileSortMode.NAME,
    showBreadcrumbs: Boolean = true,
    showFolderInSubtitle: Boolean = false,
    additionalRoots: List<File> = emptyList(),
    externalEntries: List<BrowserEntry>? = null,
    externalLoading: Boolean = false,
    onLongPressFile: ((File) -> Unit)? = null,
    gridView: Boolean = false,
    compact: Boolean = false,
    actionsFocus: FocusRequester? = null,
) {
    val dir = state.currentDir
    val version = state.version
    val context = LocalContext.current
    val trashDirectory = remember(context) { FileTrash.directory(context) }
    var entries by remember(dir, filter) { mutableStateOf(emptyList<BrowserEntry>()) }
    var loadedVersion by remember(dir, filter) { mutableStateOf(version) }
    val visibleEntries = if (loadedVersion < state.removalVersion) {
        entries.filterNot { entry -> state.removedEntries.any { FileTrash.contains(it, entry.file) } }
    } else entries
    var searching by remember { mutableStateOf(false) }
    var accessRestricted by remember(dir) { mutableStateOf(false) }
    val reportVisibleFiles by rememberUpdatedState(onVisibleFilesChanged)
    val scrollPositions = remember { mutableMapOf<String, Int>() }
    val firstFocus = remember(dir, filter) { FocusRequester() }
    val listState = rememberLazyGridState()
    var initialFocusGranted by remember(dir, filter) { mutableStateOf(false) }

    val searchRoot = state.currentRoot
    LaunchedEffect(dir, searchRoot, searchFromRoot, version, query, filter, sortMode, additionalRoots, externalEntries, externalLoading) {
        val term = query.trim()
        if (externalEntries != null) {
            searching = externalLoading
            accessRestricted = false
            val filtered = withContext(Dispatchers.IO) {
                externalEntries.asSequence()
                    .filter { term.isBlank() || it.file.name.contains(term, ignoreCase = true) }
                    .toList().let { sortBrowserEntries(it, sortMode) }
            }
            entries = filtered
            loadedVersion = version
            onResultsChanged(filtered.size)
            reportVisibleFiles(filtered.filterNot { it.isDirectory }.map { it.file })
            searching = externalLoading
            return@LaunchedEffect
        }
        searching = term.isNotEmpty() || filter != FileFilter.ALL
        accessRestricted = false
        if (term.isNotEmpty()) delay(250)
        val result = withContext(Dispatchers.IO) {
            val primary = findEntries(dir, searchRoot, searchFromRoot, state::isExplicitLocationOrChild, term, filter, sortMode, trashDirectory)
            val olderFiles = additionalRoots.flatMap { folder ->
                findEntries(folder, folder, false, { false }, term, filter, sortMode, trashDirectory).entries
            }
            primary.copy(entries = sortBrowserEntries((primary.entries + olderFiles).distinctBy { it.file }, sortMode))
        }
        entries = result.entries
        loadedVersion = version
        accessRestricted = result.accessRestricted
        onResultsChanged(entries.size)
        reportVisibleFiles(entries.filterNot { it.isDirectory }.map { it.file })
        searching = false
    }

    LaunchedEffect(dir) {
        val savedIndex = scrollPositions[dir.absolutePath] ?: 0
        if (savedIndex > 0) listState.scrollToItem(savedIndex)
    }
    DisposableEffect(dir) {
        onDispose { scrollPositions[dir.absolutePath] = listState.firstVisibleItemIndex }
    }
    if (autoFocus && !initialFocusGranted && !searching &&
        (visibleEntries.isNotEmpty() || (showBreadcrumbs && state.canGoUp))
    ) {
        RequestInitialFocus(firstFocus, onFocused = { initialFocusGranted = true })
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (showBreadcrumbs) {
            BreadcrumbBar(state = state, labels = labels)
            Spacer(Modifier.size(10.dp))
        }

        LazyVerticalGrid(
            columns = if (gridView) GridCells.Adaptive(132.dp) else GridCells.Fixed(1),
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = if (gridView) PaddingValues(12.dp) else PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (gridView) 12.dp else 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (accessRestricted && visibleEntries.isNotEmpty()) {
                item(key = "__access_warning__", span = { GridItemSpan(maxLineSpan) }) {
                    Text(stringResource(R.string.file_access_restricted), fontSize = 13.sp, color = AppTheme.colors.warning, modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp))
                }
            }
            if (showBreadcrumbs && state.canGoUp) {
                val parent = state.breadcrumbs.dropLast(1).lastOrNull()
                item(key = "__up__", span = { GridItemSpan(maxLineSpan) }) {
                    BackRow(
                        modifier = if (visibleEntries.isEmpty()) Modifier.focusRequester(firstFocus) else Modifier,
                        parentName = parent?.let { labels[it.absolutePath] ?: it.name }.orEmpty(),
                        onClick = { state.up() },
                    )
                }
            }
            if (visibleEntries.isEmpty()) {
                item(key = "__empty__", span = { GridItemSpan(maxLineSpan) }) { EmptyBrowserState(accessRestricted, searching, query, filter, emptyText) }
            } else {
                itemsIndexed(visibleEntries, key = { _, e -> e.file.absolutePath }) { index, entry ->
                    val file = entry.file
                    val isSelected = file.absolutePath in selectedPaths
                    val subtitle = remember(entry, showFolderInSubtitle, query, filter, labels) {
                        if (entry.isDirectory) {
                            ""
                        } else {
                            val folderLabel = file.parentFile?.let { p -> labels[p.absolutePath] ?: p.name }?.takeIf { it.isNotBlank() }
                            val includeFolder = showFolderInSubtitle || query.isNotBlank() || filter != FileFilter.ALL
                            listOfNotNull(formatBytes(entry.size), if (includeFolder) folderLabel else null, formatShortRelativeDate(entry.lastModified)).joinToString(" · ")
                        }
                    }.ifEmpty { if (entry.isDirectory) stringResource(R.string.folder_label) else "" }
                    StaggeredAppear(index = index.coerceIn(0, 12)) {
                        val rowModifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier
                        BrowserRow(
                            modifier = rowModifier.then(
                                if (actionsFocus == null) Modifier else Modifier.focusProperties {
                                    val columns = listState.layoutInfo.maxSpan.coerceAtLeast(1)
                                    // Warning and back rows occupy the full span, so file indices
                                    // start at the first column regardless of which headers are shown.
                                    if (index == visibleEntries.lastIndex || (index + 1) % columns == 0) {
                                        end = actionsFocus
                                    }
                                },
                            ),
                            entry = entry,
                            badge = if (entry.isDirectory) "" else file.extension.uppercase().ifBlank { "FILE" }.take(4),
                            title = file.name,
                            subtitle = subtitle,
                            selected = isSelected,
                            showCheckbox = allowMultiSelect && !entry.isDirectory,
                            compact = compact,
                            gridView = gridView,
                            onClick = {
                                when {
                                    entry.isDirectory -> state.open(file, verifiedDirectory = true)
                                    allowMultiSelect -> onToggleSelect(file)
                                    else -> onOpenFile(file)
                                }
                            },
                            onLongPress = if (!entry.isDirectory && onLongPressFile != null) {
                                { onLongPressFile(file) }
                            } else null,
                        )
                    }
                }
            }
        }
        if (listState.canScrollForward || listState.canScrollBackward) {
            Text(text = "\u2195  " + stringResource(R.string.scroll_hint), fontSize = 11.sp, color = AppTheme.colors.textMuted, modifier = Modifier.align(Alignment.End).padding(top = 4.dp, end = 8.dp))
        }
    }
}
