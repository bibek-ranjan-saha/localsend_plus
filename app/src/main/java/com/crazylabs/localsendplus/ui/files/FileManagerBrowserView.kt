@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.files

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File

@Composable
internal fun FileManagerBrowserView(
    state: FileBrowserState,
    saveDir: File,
    root: File,
    usbLocations: List<StorageLocation>,
    crumbLabels: Map<String, String>,
    filter: FileFilter,
    sortMode: FileSortMode,
    showSearchBar: Boolean,
    query: String,
    searchFromRoot: Boolean,
    searchResultCount: Int,
    selectMode: Boolean,
    selected: Set<String>,
    clipboard: List<File>,
    pasteInProgress: Boolean,
    anyDialog: Boolean,
    isMediaCategory: Boolean,
    categoryEntries: List<BrowserEntry>,
    categoryLoading: Boolean,
    searchFieldFocus: FocusRequester,
    gridView: Boolean,
    onToggleGridView: () -> Unit,
    onOpenOverview: () -> Unit,
    onOpenReceived: () -> Unit,
    onOpenCategory: (FileFilter) -> Unit,
    onOpenStorage: () -> Unit,
    onOpenUsb: (StorageLocation) -> Unit,
    onUpdateQuery: (String) -> Unit,
    onToggleSearchScope: () -> Unit,
    onCycleSort: () -> Unit,
    onPaste: () -> Unit,
    onResultsChanged: (Int) -> Unit,
    onToggleSelect: (File) -> Unit,
    onOpenFile: (File) -> Unit,
    onLongPressFile: (File) -> Unit,
    onShowDetails: () -> Unit,
    onCopySelected: () -> Unit,
    onMoveSelected: () -> Unit,
    onShareSelected: () -> Unit,
    onUploadSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
) {
    val colors = AppTheme.colors
    val browsingReceived = filter == FileFilter.ALL && state.currentDir.absolutePath == saveDir.absolutePath
    val browsingStorage = filter == FileFilter.ALL && state.currentDir.absolutePath != saveDir.absolutePath &&
        usbLocations.none { state.currentDir.absolutePath.startsWith(it.root.absolutePath) }

    var filtersExpanded by remember { mutableStateOf(false) }
    val filterButtonFocus = remember { FocusRequester() }
    val showFilters = filtersExpanded && !showSearchBar && !selectMode
    LaunchedEffect(showSearchBar, selectMode) {
        if (showSearchBar || selectMode) filtersExpanded = false
    }
    val activeHeading = if (query.isNotBlank()) {
        stringResource(R.string.file_search_results_count, query, searchResultCount)
    } else {
        stringResource(filter.labelResource()) + " · " +
            stringResource(R.string.file_manager_items_count, searchResultCount)
    }

    fun chooseLocation(action: () -> Unit) {
        filterButtonFocus.requestFocus()
        filtersExpanded = false
        action()
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TvButton(
                label = stringResource(R.string.file_manager_overview),
                compact = true, icon = AppIconKind.STORAGE, iconOnly = true,
                onClick = onOpenOverview,
            )
            if (filter == FileFilter.ALL && state.canGoUp) {
                val parent = state.breadcrumbs[state.breadcrumbs.lastIndex - 1]
                TvButton(
                    label = stringResource(R.string.back_to_folder, crumbLabels[parent.absolutePath] ?: parent.name),
                    compact = true, icon = AppIconKind.BACK, iconOnly = true,
                    onClick = state::up,
                )
            }
            if (filter == FileFilter.ALL && query.isBlank()) {
                BreadcrumbBar(state, crumbLabels, Modifier.weight(1f), compact = true)
            } else {
                Text(
                    text = activeHeading, modifier = Modifier.weight(1f), fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold, color = colors.textPrimary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (!showSearchBar && !selectMode) {
                TvButton(
                    label = stringResource(R.string.file_manager_filters),
                    modifier = Modifier.focusRequester(filterButtonFocus),
                    compact = true, icon = AppIconKind.FILTER, iconOnly = true,
                    selected = showFilters,
                    containerColor = if (showFilters) colors.accent else colors.surface,
                    onClick = { filtersExpanded = !filtersExpanded },
                )
            }
            TvButton(
                label = stringResource(
                    when (sortMode) {
                        FileSortMode.NEWEST -> R.string.file_manager_sort_newest
                        FileSortMode.NAME -> R.string.file_manager_sort_name
                        FileSortMode.SIZE -> R.string.file_manager_sort_size
                    },
                ),
                compact = true, icon = AppIconKind.SORT, iconOnly = true,
                onClick = onCycleSort,
            )
            TvButton(
                label = stringResource(if (gridView) R.string.file_manager_show_list else R.string.file_manager_show_grid),
                compact = true, icon = if (gridView) AppIconKind.LIST else AppIconKind.GRID, iconOnly = true,
                onClick = onToggleGridView,
            )
        }
        AnimatedVisibility(visible = showFilters) {
            CompositionLocalProvider(LocalControlsFocusable provides (LocalControlsFocusable.current && showFilters)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QuickTabButton(stringResource(R.string.file_manager_received), browsingReceived) { chooseLocation(onOpenReceived) }
                    QuickTabButton(stringResource(R.string.category_video), filter == FileFilter.VIDEOS) { chooseLocation { onOpenCategory(FileFilter.VIDEOS) } }
                    QuickTabButton(stringResource(R.string.category_audio), filter == FileFilter.MUSIC) { chooseLocation { onOpenCategory(FileFilter.MUSIC) } }
                    QuickTabButton(stringResource(R.string.category_image), filter == FileFilter.IMAGES) { chooseLocation { onOpenCategory(FileFilter.IMAGES) } }
                    QuickTabButton(stringResource(R.string.category_document), filter == FileFilter.DOCUMENTS) { chooseLocation { onOpenCategory(FileFilter.DOCUMENTS) } }
                    if (root.absolutePath != saveDir.absolutePath) {
                        QuickTabButton(stringResource(R.string.file_manager_storage), browsingStorage) { chooseLocation(onOpenStorage) }
                    }
                    usbLocations.forEach { loc ->
                        QuickTabButton(loc.label, filter == FileFilter.ALL && state.currentDir.absolutePath.startsWith(loc.root.absolutePath)) {
                            chooseLocation { onOpenUsb(loc) }
                        }
                    }
                }
            }
        }

        if (showSearchBar) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicSearchField(value = query, onValueChange = onUpdateQuery, modifier = Modifier.weight(1f).focusRequester(searchFieldFocus))
                if (!isMediaCategory) {
                    TvButton(label = stringResource(if (searchFromRoot) R.string.search_scope_root else R.string.search_scope_folder), compact = true, onClick = onToggleSearchScope)
                }
                if (query.isNotBlank()) TvButton(label = stringResource(R.string.file_search_clear), compact = true) { onUpdateQuery("") }
            }
        }

        if (clipboard.isNotEmpty()) {
            TvButton(label = stringResource(if (pasteInProgress) R.string.file_operation_running else R.string.action_paste), fillWidth = true, focusable = !pasteInProgress, onClick = onPaste)
        }

        Surface(modifier = Modifier.weight(1f).fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = SurfaceDefaults.colors(containerColor = colors.card.copy(alpha = 0.75f))) {
            FileBrowser(
                state = state,
                emptyText = stringResource(R.string.folder_empty),
                modifier = Modifier.fillMaxSize()
                    .onFocusChanged { if (it.hasFocus) filtersExpanded = false }
                    .focusGroup(),
                labels = crumbLabels,
                allowMultiSelect = selectMode,
                selectedPaths = selected,
                autoFocus = !anyDialog && !showSearchBar,
                onToggleSelect = onToggleSelect,
                onOpenFile = { file -> filtersExpanded = false; onOpenFile(file) },
                query = query,
                searchFromRoot = searchFromRoot,
                filter = filter,
                onResultsChanged = onResultsChanged,
                sortMode = sortMode,
                showBreadcrumbs = false,
                gridView = gridView,
                compact = true,
                showFolderInSubtitle = filter != FileFilter.ALL || browsingReceived,
                additionalRoots = if (browsingReceived) LocalSendCore.settings.receiveDirectories(saveDir).filter { it != saveDir } else emptyList(),
                externalEntries = if (isMediaCategory) categoryEntries else null,
                externalLoading = categoryLoading,
                onLongPressFile = onLongPressFile,
            )
        }

        if (selectMode && selected.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), colors = SurfaceDefaults.colors(containerColor = colors.card)) {
                Row(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(text = pluralStringResource(R.plurals.file_count_plural, selected.size, selected.size), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 1)
                    Row(modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                        if (selected.size == 1) TvButton(label = stringResource(R.string.action_details), compact = true, onClick = onShowDetails)
                        TvButton(label = stringResource(R.string.action_copy), compact = true, onClick = onCopySelected)
                        TvButton(label = stringResource(R.string.action_move), compact = true, onClick = onMoveSelected)
                        TvButton(label = stringResource(R.string.action_share), compact = true, onClick = onShareSelected)
                        TvButton(label = stringResource(R.string.sftp_upload_action), compact = true, onClick = onUploadSelected)
                        TvButton(label = stringResource(R.string.delete_file), compact = true, containerColor = colors.error, onClick = onDeleteSelected)
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickTabButton(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = AppTheme.colors
    TvButton(label = label, compact = true, containerColor = if (selected) colors.accent else colors.surface, contentColor = if (selected) colors.onAccent else colors.textSecondary, onClick = onClick)
}
