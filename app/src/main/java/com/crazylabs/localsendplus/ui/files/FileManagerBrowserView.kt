@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.files

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
    screenHasFocus: Boolean,
    isMediaCategory: Boolean,
    categoryEntries: List<BrowserEntry>,
    categoryLoading: Boolean,
    searchFieldFocus: FocusRequester,
    fileListFocus: FocusRequester,
    overviewFocus: FocusRequester,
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
    val toolbarSpacing = 8.dp
    val browsingReceived = filter == FileFilter.ALL && state.currentDir.absolutePath == saveDir.absolutePath
    val browsingStorage = filter == FileFilter.ALL && state.currentDir.absolutePath != saveDir.absolutePath &&
        usbLocations.none { state.currentDir.absolutePath.startsWith(it.root.absolutePath) }

    var filtersExpanded by remember { mutableStateOf(false) }
    val filterButtonFocus = remember { FocusRequester() }
    val actionsFocus = remember { FocusRequester() }
    val hasSelection = selectMode && selected.isNotEmpty()
    val hasClipboard = clipboard.isNotEmpty()
    val hasFocusableActions = hasSelection || (hasClipboard && !pasteInProgress)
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
            horizontalArrangement = Arrangement.spacedBy(toolbarSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TvButton(
                label = stringResource(R.string.file_manager_overview),
                modifier = Modifier.focusRequester(overviewFocus),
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
        AnimatedVisibility(
            visible = showFilters,
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Top, clip = false),
            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top),
        ) {
            CompositionLocalProvider(LocalControlsFocusable provides (LocalControlsFocusable.current && showFilters)) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val chipWidth = maxWidth
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(toolbarSpacing),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        QuickTabButton(stringResource(R.string.file_manager_received), browsingReceived, chipWidth) { chooseLocation(onOpenReceived) }
                        QuickTabButton(stringResource(R.string.category_video), filter == FileFilter.VIDEOS, chipWidth) { chooseLocation { onOpenCategory(FileFilter.VIDEOS) } }
                        QuickTabButton(stringResource(R.string.category_audio), filter == FileFilter.MUSIC, chipWidth) { chooseLocation { onOpenCategory(FileFilter.MUSIC) } }
                        QuickTabButton(stringResource(R.string.category_image), filter == FileFilter.IMAGES, chipWidth) { chooseLocation { onOpenCategory(FileFilter.IMAGES) } }
                        QuickTabButton(stringResource(R.string.category_document), filter == FileFilter.DOCUMENTS, chipWidth) { chooseLocation { onOpenCategory(FileFilter.DOCUMENTS) } }
                        if (root.absolutePath != saveDir.absolutePath) {
                            QuickTabButton(stringResource(R.string.file_manager_storage), browsingStorage, chipWidth) { chooseLocation(onOpenStorage) }
                        }
                        usbLocations.forEach { loc ->
                            QuickTabButton(
                                loc.label,
                                filter == FileFilter.ALL && state.currentDir.absolutePath.startsWith(loc.root.absolutePath),
                                chipWidth,
                            ) { chooseLocation { onOpenUsb(loc) } }
                        }
                    }
                }
            }
        }

        if (showSearchBar) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(toolbarSpacing), verticalAlignment = Alignment.CenterVertically) {
                BasicSearchField(value = query, onValueChange = onUpdateQuery, modifier = Modifier.weight(1f).focusRequester(searchFieldFocus))
                if (!isMediaCategory) {
                    TvButton(label = stringResource(if (searchFromRoot) R.string.search_scope_root else R.string.search_scope_folder), compact = true, onClick = onToggleSearchScope)
                }
                if (query.isNotBlank()) TvButton(label = stringResource(R.string.file_search_clear), compact = true) { onUpdateQuery("") }
            }
        }

        Surface(modifier = Modifier.weight(1f).fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = SurfaceDefaults.colors(containerColor = colors.card.copy(alpha = 0.75f))) {
            FileBrowser(
                state = state,
                emptyText = stringResource(R.string.folder_empty),
                modifier = Modifier.fillMaxSize()
                    .focusRequester(fileListFocus)
                    .onFocusChanged { if (it.hasFocus) filtersExpanded = false }
                    .focusRestorer()
                    .focusGroup(),
                labels = crumbLabels,
                allowMultiSelect = selectMode,
                selectedPaths = selected,
                autoFocus = !anyDialog && !showSearchBar && !screenHasFocus,
                onToggleSelect = onToggleSelect,
                onOpenFile = { file -> filtersExpanded = false; onOpenFile(file) },
                query = query,
                searchFromRoot = searchFromRoot,
                filter = filter,
                onResultsChanged = onResultsChanged,
                sortMode = sortMode,
                showBreadcrumbs = false,
                gridView = gridView,
                compact = gridView,
                showFolderInSubtitle = filter != FileFilter.ALL || browsingReceived,
                additionalRoots = if (browsingReceived) LocalSendCore.settings.receiveDirectories(saveDir).filter { it != saveDir } else emptyList(),
                externalEntries = if (isMediaCategory) categoryEntries else null,
                externalLoading = categoryLoading,
                onLongPressFile = onLongPressFile,
                actionsFocus = if (hasFocusableActions) actionsFocus else null,
            )
        }

        if (selectMode || hasClipboard) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = SurfaceDefaults.colors(containerColor = colors.backgroundAlt),
            ) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val summaryWidth = maxWidth * 0.28f
                    Row(
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 60.dp)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(toolbarSpacing),
                    ) {
                        val count = if (selectMode) selected.size else clipboard.size
                        Text(
                            text = if (count == 0) stringResource(R.string.send_no_files_selected)
                            else pluralStringResource(R.plurals.file_count_plural, count, count),
                            modifier = if (hasSelection) Modifier.widthIn(max = summaryWidth) else Modifier.weight(1f),
                            fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (hasSelection) {
                            Row(
                                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(toolbarSpacing, Alignment.End),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (selected.size == 1) {
                                    TvButton(
                                        label = stringResource(R.string.action_details),
                                        modifier = Modifier.focusRequester(actionsFocus),
                                        compact = true,
                                        onClick = onShowDetails,
                                    )
                                }
                                TvButton(
                                    label = stringResource(R.string.action_copy),
                                    modifier = if (selected.size == 1) Modifier else Modifier.focusRequester(actionsFocus),
                                    compact = true,
                                    onClick = onCopySelected,
                                )
                                TvButton(label = stringResource(R.string.action_move), compact = true, onClick = onMoveSelected)
                                TvButton(label = stringResource(R.string.action_share), compact = true, onClick = onShareSelected)
                                TvButton(label = stringResource(R.string.sftp_upload_action), compact = true, onClick = onUploadSelected)
                                TvButton(label = stringResource(R.string.delete_file), compact = true, containerColor = colors.error, onClick = onDeleteSelected)
                            }
                        }
                        if (hasClipboard) {
                            TvButton(
                                label = stringResource(if (pasteInProgress) R.string.pasting_files else R.string.action_paste),
                                modifier = if (hasSelection) Modifier else Modifier.focusRequester(actionsFocus),
                                compact = true,
                                primary = !hasSelection,
                                focusable = !pasteInProgress,
                                onClick = onPaste,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickTabButton(label: String, selected: Boolean, maxWidth: Dp, onClick: () -> Unit) {
    val colors = AppTheme.colors
    TvButton(
        label = label,
        modifier = Modifier.widthIn(max = maxWidth),
        compact = true,
        selected = selected,
        containerColor = if (selected) colors.accent else colors.surface,
        contentColor = if (selected) colors.onAccent else colors.textSecondary,
        onClick = onClick,
    )
}
