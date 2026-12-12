package com.crazylabs.localsendplus.ui.files

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.os.Environment
import android.webkit.MimeTypeMap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.core.FirebaseDiagnostics
import com.crazylabs.localsendplus.core.FirebaseEvents
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.data.files.FileTrash
import com.crazylabs.localsendplus.data.files.TrashedFile
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.components.POPUP_EXIT_DURATION_MS
import com.crazylabs.localsendplus.ui.components.PopupMotion
import com.crazylabs.localsendplus.ui.components.ScreenScaffold
import com.crazylabs.localsendplus.ui.components.SectionHeader
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.consumeTaps
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class FileManagerView { HUB, BROWSER, RECYCLE_BIN }

/**
 * TV-first File Manager.
 *
 * Opens on a clean dashboard built for 10-foot remote navigation:
 * - Top row: Received Files (highest priority for recently shared content) and
 *   a live Storage Gauge/Meter showing remaining capacity.
 * - One-click Media by File Type: Video, Audio, Images, Documents, Favorites.
 * - Recently Used shelf: files opened or received recently, playable in one click.
 * - Locations & Tools: Internal storage, mounted USB drives, SFTP, Recycle bin,
 *   and storage cleanup.
 *
 * Clicking any location or category opens the full-width browser with a single-row
 * quick-switch bar, sort toggle, optional search, and multi-select actions.
 */
@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun FileManagerScreen(
    onBack: () -> Unit,
    startInReceived: Boolean = false,
    openReceivedSignal: Int = 0,
    onReceivedSignalHandled: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = AppTheme.colors

    LaunchedEffect(Unit) {
        FirebaseEvents.track("file_manager_opened", "received_folder" to startInReceived)
    }

    val saveDir = remember { LocalSendCore.settings.saveDirectory }

    var hasBasic by remember { mutableStateOf(StorageAccess.hasBasicAccess(context)) }
    var hasFull by remember { mutableStateOf(StorageAccess.hasFullAccess(context)) }
    var permanentlyDenied by remember { mutableStateOf(false) }
    var usbLocations by remember { mutableStateOf<List<StorageLocation>>(emptyList()) }

    val activity = context as? androidx.activity.ComponentActivity
    val root = remember(hasBasic, hasFull) {
        @Suppress("DEPRECATION")
        val external = Environment.getExternalStorageDirectory()
        if (hasFull && external != null) external else saveDir
    }
    val rootLabel = if (root.absolutePath == saveDir.absolutePath) {
        stringResource(R.string.breadcrumb_received)
    } else {
        stringResource(R.string.breadcrumb_root)
    }
    val receivedLabel = stringResource(R.string.breadcrumb_received)
    val crumbLabels = buildMap {
        put(root.absolutePath, rootLabel)
        put(saveDir.absolutePath, receivedLabel)
        usbLocations.forEach { put(it.root.absolutePath, it.label) }
    }

    val state = rememberFileBrowserState(root)

    var viewMode by remember {
        mutableStateOf(if (startInReceived) FileManagerView.BROWSER else FileManagerView.HUB)
    }
    var enteredDirectlyInReceived by remember { mutableStateOf(startInReceived) }
    var selectMode by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var pendingDelete by remember { mutableStateOf<List<File>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }
    var showSearchBar by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var searchFromRoot by remember { mutableStateOf(false) }
    var searchResultCount by remember { mutableStateOf(0) }
    var filter by remember { mutableStateOf(FileFilter.ALL) }
    var sortMode by remember {
        mutableStateOf(if (startInReceived) FileSortMode.NEWEST else FileSortMode.NAME)
    }
    var favorites by remember { mutableStateOf<Set<String>>(emptySet()) }
    var previewFile by remember { mutableStateOf<File?>(null) }
    var pendingOpenFile by remember { mutableStateOf<File?>(null) }
    var infoFile by remember { mutableStateOf<File?>(null) }
    var clipboard by remember { mutableStateOf<List<File>>(emptyList()) }
    var clipboardMove by remember { mutableStateOf(false) }
    var pasteInProgress by remember { mutableStateOf(false) }
    var showCleanupConfirm by remember { mutableStateOf(false) }
    var showSftp by remember { mutableStateOf(false) }
    var sftpUploads by remember { mutableStateOf<List<File>>(emptyList()) }
    var recycleBinEntries by remember { mutableStateOf<List<TrashedFile>>(emptyList()) }
    var pendingTrashDelete by remember { mutableStateOf<TrashedFile?>(null) }

    // Dashboard summary state (loaded off-main)
    var storageStats by remember { mutableStateOf<StorageStats?>(null) }
    var usbStorageStats by remember { mutableStateOf<Map<String, StorageStats?>>(emptyMap()) }
    var receivedSummary by remember { mutableStateOf(ReceivedSummary(0, null)) }
    var recentFiles by remember { mutableStateOf<List<RecentMediaItem>>(emptyList()) }
    var categoryCounts by remember { mutableStateOf(CategoryCounts()) }
    var countsScanning by remember { mutableStateOf(true) }
    var dashboardRefreshVersion by remember { mutableStateOf(0) }

    // Category listing state for MediaStore-backed filters
    var categoryEntries by remember { mutableStateOf<List<BrowserEntry>>(emptyList()) }
    var categoryLoading by remember { mutableStateOf(false) }

    fun refreshAccessAndDashboard() {
        scope.launch {
            val access = withContext(Dispatchers.IO) {
                saveDir.mkdirs()
                Triple(
                    StorageAccess.hasBasicAccess(context),
                    StorageAccess.hasFullAccess(context),
                    discoverUsbLocations(context),
                )
            }
            hasBasic = access.first
            hasFull = access.second
            usbLocations = access.third
            dashboardRefreshVersion++
        }
    }

    LaunchedEffect(Unit) {
        favorites = withContext(Dispatchers.IO) { loadFavorites(context) }
        refreshAccessAndDashboard()
    }

    LaunchedEffect(hasBasic, hasFull) {
        FirebaseEvents.track("storage_access_state", "basic" to hasBasic, "full" to hasFull)
    }

    // Load storage meter, received folder summary, recently used files, and media counts
    LaunchedEffect(dashboardRefreshVersion, favorites.size, hasBasic, hasFull, usbLocations) {
        countsScanning = true
        val snapshot = withContext(Dispatchers.IO) {
            @Suppress("DEPRECATION")
            val primaryDir = Environment.getExternalStorageDirectory() ?: saveDir
            val mainStats = readStorageStats(primaryDir)
            val usbStats = usbLocations.associate { loc ->
                loc.root.absolutePath to readStorageStats(loc.root)
            }
            val recSummary = readReceivedSummary(saveDir)
            val recent = RecentFilesStore.loadRecentlyUsed(
                context = context,
                saveDir = saveDir,
                hasBasicAccess = hasBasic,
                limit = 10,
            )
            val trash = FileTrash.list(context)
            val counts = MediaLibrary.loadCategoryCounts(
                context = context,
                saveDir = saveDir,
                root = root,
                usbLocations = usbLocations,
                hasBasic = hasBasic,
                hasFull = hasFull,
                favoritesCount = favorites.size,
            )
            DashboardSnapshot(mainStats, usbStats, recSummary, recent, trash, counts)
        }
        storageStats = snapshot.storageStats
        usbStorageStats = snapshot.usbStorageStats
        receivedSummary = snapshot.receivedSummary
        recentFiles = snapshot.recentFiles
        recycleBinEntries = snapshot.recycleBin
        categoryCounts = snapshot.categoryCounts
        countsScanning = false
    }

    // Load category entries via MediaStore + local scan whenever a media category is active
    val isMediaCategory = viewMode == FileManagerView.BROWSER &&
        filter in setOf(FileFilter.VIDEOS, FileFilter.MUSIC, FileFilter.IMAGES, FileFilter.DOCUMENTS)
    LaunchedEffect(isMediaCategory, filter, state.version, dashboardRefreshVersion, hasBasic, hasFull, usbLocations) {
        if (!isMediaCategory) return@LaunchedEffect
        categoryLoading = true
        categoryEntries = withContext(Dispatchers.IO) {
            MediaLibrary.loadCategoryEntries(
                context = context,
                filter = filter,
                saveDir = saveDir,
                root = root,
                usbLocations = usbLocations,
                hasBasic = hasBasic,
                hasFull = hasFull,
            )
        }
        categoryLoading = false
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        refreshAccessAndDashboard()
        FirebaseEvents.track("permission_result", "permission" to "storage_basic", "granted" to results.values.all { it })
        val denied = results.filterValues { !it }.keys
        permanentlyDenied = denied.isNotEmpty() && denied.none { perm ->
            activity?.shouldShowRequestPermissionRationale(perm) == true
        }
    }

    DisposableEffect(activity, state) {
        if (activity == null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshAccessAndDashboard()
                state.refresh()
            }
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }

    var previewVideos by remember { mutableStateOf<List<File>>(emptyList()) }
    LaunchedEffect(previewFile) {
        val file = previewFile
        previewVideos = if (file != null && isVideoFile(file)) {
            withContext(Dispatchers.IO) { videoSiblings(file) }
        } else {
            emptyList()
        }
    }
    val previewIndex = previewVideos.indexOfFirst { it.absolutePath == previewFile?.absolutePath }
    val previousPreview = previewVideos.getOrNull(previewIndex - 1)
    val nextPreview = previewVideos.getOrNull(previewIndex + 1)

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(previewFile, pendingOpenFile) {
        if (previewFile != null || pendingOpenFile != null) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    val anyDialog = message != null || pendingDelete.isNotEmpty() || showCleanupConfirm ||
        pendingTrashDelete != null || pendingOpenFile != null || infoFile != null

    val receivedFocus = remember { FocusRequester() }
    val permissionFocus = remember { FocusRequester() }
    val searchFieldFocus = remember { FocusRequester() }

    LaunchedEffect(viewMode, hasBasic) {
        if (viewMode == FileManagerView.HUB && !anyDialog && !showSftp && previewFile == null) {
            delay(90)
            runCatching {
                if (!hasBasic) permissionFocus.requestFocus() else receivedFocus.requestFocus()
            }
        }
    }

    var dialogWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(anyDialog, viewMode) {
        if (anyDialog) {
            dialogWasOpen = true
        } else if (dialogWasOpen) {
            dialogWasOpen = false
            if (viewMode == FileManagerView.HUB) {
                delay(60)
                runCatching {
                    if (!hasBasic) permissionFocus.requestFocus() else receivedFocus.requestFocus()
                }
            }
        }
    }

    var sftpWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(showSftp) {
        if (showSftp) {
            sftpWasOpen = true
        } else if (sftpWasOpen) {
            sftpWasOpen = false
            if (viewMode == FileManagerView.HUB) {
                delay(80)
                runCatching { receivedFocus.requestFocus() }
            }
        }
    }

    LaunchedEffect(startInReceived) {
        if (startInReceived) {
            withContext(Dispatchers.IO) { saveDir.mkdirs() }
            state.open(saveDir)
            state.refresh()
            viewMode = FileManagerView.BROWSER
            filter = FileFilter.ALL
            sortMode = FileSortMode.NEWEST
        }
    }

    fun exitSelection() {
        selectMode = false
        selected = emptySet()
    }

    fun openOverview() {
        exitSelection()
        query = ""
        showSearchBar = false
        filter = FileFilter.ALL
        enteredDirectlyInReceived = false
        viewMode = FileManagerView.HUB
        dashboardRefreshVersion++
    }

    fun openReceivedFolder() {
        scope.launch {
            withContext(Dispatchers.IO) { saveDir.mkdirs() }
            exitSelection()
            filter = FileFilter.ALL
            query = ""
            showSearchBar = false
            sortMode = FileSortMode.NEWEST
            state.open(saveDir)
            state.refresh()
            viewMode = FileManagerView.BROWSER
        }
    }

    fun openStorageRoot() {
        exitSelection()
        filter = FileFilter.ALL
        query = ""
        showSearchBar = false
        sortMode = FileSortMode.NAME
        state.reset()
        viewMode = FileManagerView.BROWSER
    }

    fun openUsbLocation(location: StorageLocation) {
        exitSelection()
        filter = FileFilter.ALL
        query = ""
        showSearchBar = false
        sortMode = FileSortMode.NAME
        state.openLocation(location.root)
        viewMode = FileManagerView.BROWSER
    }

    fun openCategory(targetFilter: FileFilter) {
        exitSelection()
        query = ""
        showSearchBar = false
        filter = targetFilter
        sortMode = if (targetFilter == FileFilter.FAVORITES) FileSortMode.NAME else FileSortMode.NEWEST
        state.returnToCurrentRoot()
        viewMode = FileManagerView.BROWSER
    }

    fun openSearchMode() {
        exitSelection()
        filter = FileFilter.ALL
        searchFromRoot = true
        showSearchBar = true
        viewMode = FileManagerView.BROWSER
        scope.launch {
            delay(100)
            runCatching { searchFieldFocus.requestFocus() }
        }
    }

    fun openRecycleBin() {
        exitSelection()
        viewMode = FileManagerView.RECYCLE_BIN
        scope.launch {
            recycleBinEntries = withContext(Dispatchers.IO) { FileTrash.list(context) }
        }
    }

    LaunchedEffect(openReceivedSignal) {
        if (openReceivedSignal > 0) {
            previewFile = null
            pendingOpenFile = null
            infoFile = null
            showSftp = false
            showCleanupConfirm = false
            message = null
            pendingDelete = emptyList()
            pendingTrashDelete = null
            query = ""
            showSearchBar = false
            filter = FileFilter.ALL
            searchFromRoot = false
            sortMode = FileSortMode.NEWEST
            exitSelection()
            withContext(Dispatchers.IO) { saveDir.mkdirs() }
            state.open(saveDir)
            state.refresh()
            viewMode = FileManagerView.BROWSER
            onReceivedSignalHandled()
        }
    }

    fun updateQuery(value: String) {
        query = value
        if (value.isBlank() && filter != FileFilter.ALL) state.returnToCurrentRoot()
    }

    fun toggleFavorite(file: File) {
        val path = file.absolutePath
        val updated = if (path in favorites) favorites - path else favorites + path
        favorites = updated
        LocalSendCore.backgroundScope.launch(Dispatchers.IO) {
            saveFavorites(context, updated)
        }
    }

    fun markFileUsed(file: File) {
        LocalSendCore.backgroundScope.launch(Dispatchers.IO) {
            RecentFilesStore.recordUsed(context, file)
            val refreshed = RecentFilesStore.loadRecentlyUsed(
                context = context,
                saveDir = saveDir,
                hasBasicAccess = hasBasic,
                limit = 10,
            )
            withContext(Dispatchers.Main) {
                recentFiles = refreshed
            }
        }
    }

    fun openFileExternally(file: File) {
        markFileUsed(file)
        openFileWithTv(context, file)?.let { message = it }
    }

    fun requestOpenFile(file: File) {
        FirebaseEvents.track("feature_used", "feature_name" to "file_open")
        if (isSupportedMediaFile(file)) {
            pendingOpenFile = file
        } else {
            openFileExternally(file)
        }
    }

    fun restoreFromRecycleBin(entry: TrashedFile) {
        scope.launch {
            val restored = withContext(Dispatchers.IO) { FileTrash.restore(context, entry) }
            recycleBinEntries = withContext(Dispatchers.IO) { FileTrash.list(context) }
            if (restored) {
                MediaScannerConnection.scanFile(context, arrayOf(entry.originalPath), null, null)
                state.refresh()
                dashboardRefreshVersion++
                message = context.getString(R.string.file_restored)
            } else {
                message = context.getString(R.string.error_storage)
            }
        }
    }

    fun pasteClipboard() {
        if (pasteInProgress) return
        val sources = clipboard
        if (sources.isEmpty()) return
        val moving = clipboardMove
        val targetDirectory = state.currentDir
        pasteInProgress = true
        scope.launch {
            val succeeded = withContext(Dispatchers.IO) {
                sources.map { source ->
                    try {
                        val target = File(targetDirectory, source.name)
                        if (moving) {
                            source.renameTo(target).also { if (!it) error("Move failed") }
                        } else {
                            source.copyRecursively(target, overwrite = true)
                            true
                        }
                    } catch (error: Exception) {
                        FirebaseDiagnostics.recordException(error)
                        false
                    }
                }.all { it }
            }
            FirebaseEvents.track(
                "file_operation_completed",
                "operation" to if (moving) "move" else "copy",
                "success" to succeeded,
                "file_count" to sources.size,
            )
            clipboard = emptyList()
            state.refresh()
            dashboardRefreshVersion++
            message = context.getString(if (succeeded) R.string.files_pasted else R.string.error_storage)
            pasteInProgress = false
        }
    }

    fun deletePendingFiles() {
        val filesToDelete = pendingDelete
        val count = filesToDelete.size
        pendingDelete = emptyList()
        scope.launch {
            val succeeded = withContext(Dispatchers.IO) {
                var allMoved = true
                filesToDelete.forEach { file ->
                    if (!FileTrash.moveToTrash(context, file)) allMoved = false
                }
                RecentFilesStore.removePaths(context, filesToDelete.map { it.absolutePath })
                allMoved
            }
            FirebaseEvents.track("file_operation_completed", "operation" to "delete", "success" to succeeded, "file_count" to count)
            exitSelection()
            state.refresh()
            dashboardRefreshVersion++
            message = context.getString(if (succeeded) R.string.files_moved_to_trash else R.string.error_storage)
        }
    }

    val handleScreenBack: () -> Unit = {
        when {
            viewMode == FileManagerView.RECYCLE_BIN -> openOverview()
            selectMode -> exitSelection()
            viewMode == FileManagerView.BROWSER && filter == FileFilter.ALL && state.canGoUp -> state.up()
            viewMode == FileManagerView.BROWSER && enteredDirectlyInReceived -> onBack()
            viewMode == FileManagerView.BROWSER -> openOverview()
            else -> onBack()
        }
    }

    BackHandler(
        enabled = previewFile == null && !showSftp &&
            (viewMode != FileManagerView.HUB || selectMode),
    ) {
        handleScreenBack()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalControlsFocusable provides (!anyDialog && previewFile == null && !showSftp)) {
            ScreenScaffold(
                title = stringResource(R.string.file_manager_title),
                onBack = handleScreenBack,
                actions = {
                    when (viewMode) {
                        FileManagerView.HUB -> {
                            TvButton(
                                label = stringResource(R.string.file_manager_search_action),
                                compact = true,
                                onClick = ::openSearchMode,
                            )
                            TvButton(
                                label = stringResource(R.string.sftp_action),
                                compact = true,
                                onClick = { sftpUploads = emptyList(); showSftp = true },
                            )
                        }
                        FileManagerView.BROWSER -> {
                            if (selectMode) {
                                TvButton(
                                    label = stringResource(R.string.action_cancel_selection),
                                    compact = true,
                                    onClick = ::exitSelection,
                                )
                            } else {
                                TvButton(
                                    label = stringResource(R.string.file_manager_search_action),
                                    compact = true,
                                    containerColor = if (showSearchBar) colors.accent.copy(alpha = 0.22f) else Color.Unspecified,
                                    onClick = {
                                        showSearchBar = !showSearchBar
                                        if (showSearchBar) {
                                            scope.launch {
                                                delay(80)
                                                runCatching { searchFieldFocus.requestFocus() }
                                            }
                                        } else {
                                            query = ""
                                        }
                                    },
                                )
                                TvButton(
                                    label = stringResource(R.string.action_select),
                                    compact = true,
                                    onClick = { selectMode = true },
                                )
                            }
                        }
                        FileManagerView.RECYCLE_BIN -> {
                            TvButton(
                                label = stringResource(R.string.file_manager_overview),
                                compact = true,
                                onClick = ::openOverview,
                            )
                        }
                    }
                },
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (!hasBasic) {
                        PermissionBanner(
                            description = stringResource(R.string.perm_desc),
                            actionLabel = if (permanentlyDenied) {
                                stringResource(R.string.perm_full_action)
                            } else {
                                stringResource(R.string.perm_grant)
                            },
                            actionModifier = Modifier.focusRequester(permissionFocus),
                            onAction = {
                                if (permanentlyDenied) {
                                    FirebaseEvents.track("permission_settings_opened", "permission" to "storage_basic")
                                    StorageAccess.openAppSettings(context)
                                } else {
                                    FirebaseEvents.track("permission_requested", "permission" to "storage_basic")
                                    permissionLauncher.launch(StorageAccess.basicPermissions())
                                }
                            },
                        )
                        Spacer(Modifier.height(10.dp))
                    } else if (!hasFull && viewMode == FileManagerView.BROWSER && state.currentDir.absolutePath != saveDir.absolutePath && filter == FileFilter.ALL) {
                        CompactPermissionStrip(
                            description = stringResource(R.string.perm_full_desc),
                            actionLabel = stringResource(R.string.perm_full_action),
                            onAction = {
                                FirebaseEvents.track("permission_settings_opened", "permission" to "all_files_access")
                                StorageAccess.openFullAccessSettings(context)
                            },
                        )
                        Spacer(Modifier.height(8.dp))
                    }

                    BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        val compact = maxWidth < 720.dp

                        when (viewMode) {
                            FileManagerView.HUB -> {
                                FileManagerDashboard(
                                    compact = compact,
                                    receivedSummary = receivedSummary,
                                    storageStats = storageStats,
                                    usbLocations = usbLocations,
                                    usbStorageStats = usbStorageStats,
                                    categoryCounts = categoryCounts,
                                    countsScanning = countsScanning,
                                    recentFiles = recentFiles,
                                    recycleBinCount = recycleBinEntries.size,
                                    hasFullAccess = hasFull,
                                    receivedFocus = receivedFocus,
                                    onOpenReceived = ::openReceivedFolder,
                                    onOpenStorage = {
                                        if (!hasFull && !hasBasic) {
                                            permissionLauncher.launch(StorageAccess.basicPermissions())
                                        } else {
                                            openStorageRoot()
                                        }
                                    },
                                    onOpenCategory = ::openCategory,
                                    onOpenRecentFile = ::requestOpenFile,
                                    onOpenUsb = ::openUsbLocation,
                                    onOpenSftp = { sftpUploads = emptyList(); showSftp = true },
                                    onOpenRecycleBin = ::openRecycleBin,
                                    onCleanStorage = { showCleanupConfirm = true },
                                    onRequestFullAccess = {
                                        FirebaseEvents.track("permission_settings_opened", "permission" to "all_files_access")
                                        StorageAccess.openFullAccessSettings(context)
                                    },
                                )
                            }

                            FileManagerView.RECYCLE_BIN -> {
                                Surface(
                                    modifier = Modifier.fillMaxSize(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = SurfaceDefaults.colors(containerColor = colors.card.copy(alpha = 0.8f)),
                                ) {
                                    RecycleBinView(
                                        entries = recycleBinEntries,
                                        onRestore = ::restoreFromRecycleBin,
                                        onDeletePermanently = { pendingTrashDelete = it },
                                    )
                                }
                            }

                            FileManagerView.BROWSER -> {
                                val browsingReceived = filter == FileFilter.ALL &&
                                    state.currentDir.absolutePath == saveDir.absolutePath
                                val browsingStorage = filter == FileFilter.ALL &&
                                    state.currentDir.absolutePath != saveDir.absolutePath &&
                                    usbLocations.none { state.currentDir.absolutePath.startsWith(it.root.absolutePath) }

                                Column(modifier = Modifier.fillMaxSize()) {
                                    // 1-click quick-switch bar at the top: Overview, Received first, then Video/Audio/Images/Documents/Favorites/Storage
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(horizontal = 4.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        TvButton(
                                            label = "\u2039 " + stringResource(R.string.file_manager_overview),
                                            compact = true,
                                            containerColor = colors.surface,
                                            contentColor = colors.textPrimary,
                                            onClick = ::openOverview,
                                        )
                                        QuickTabButton(
                                            label = stringResource(R.string.file_manager_received),
                                            selected = browsingReceived,
                                            onClick = ::openReceivedFolder,
                                        )
                                        QuickTabButton(
                                            label = stringResource(R.string.category_video),
                                            selected = filter == FileFilter.VIDEOS,
                                            onClick = { openCategory(FileFilter.VIDEOS) },
                                        )
                                        QuickTabButton(
                                            label = stringResource(R.string.category_audio),
                                            selected = filter == FileFilter.MUSIC,
                                            onClick = { openCategory(FileFilter.MUSIC) },
                                        )
                                        QuickTabButton(
                                            label = stringResource(R.string.category_image),
                                            selected = filter == FileFilter.IMAGES,
                                            onClick = { openCategory(FileFilter.IMAGES) },
                                        )
                                        QuickTabButton(
                                            label = stringResource(R.string.category_document),
                                            selected = filter == FileFilter.DOCUMENTS,
                                            onClick = { openCategory(FileFilter.DOCUMENTS) },
                                        )
                                        QuickTabButton(
                                            label = stringResource(R.string.file_filter_favorites),
                                            selected = filter == FileFilter.FAVORITES,
                                            onClick = { openCategory(FileFilter.FAVORITES) },
                                        )
                                        if (root.absolutePath != saveDir.absolutePath) {
                                            QuickTabButton(
                                                label = stringResource(R.string.file_manager_storage),
                                                selected = browsingStorage,
                                                onClick = ::openStorageRoot,
                                            )
                                        }
                                        usbLocations.forEach { location ->
                                            val activeUsb = filter == FileFilter.ALL &&
                                                state.currentDir.absolutePath.startsWith(location.root.absolutePath)
                                            QuickTabButton(
                                                label = location.label,
                                                selected = activeUsb,
                                                onClick = { openUsbLocation(location) },
                                            )
                                        }
                                    }

                                    if (showSearchBar) {
                                        Spacer(Modifier.height(6.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            BasicSearchField(
                                                value = query,
                                                onValueChange = ::updateQuery,
                                                modifier = Modifier.weight(1f).focusRequester(searchFieldFocus),
                                            )
                                            if (!isMediaCategory && filter != FileFilter.FAVORITES) {
                                                TvButton(
                                                    label = stringResource(if (searchFromRoot) R.string.search_scope_root else R.string.search_scope_folder),
                                                    compact = true,
                                                    onClick = { searchFromRoot = !searchFromRoot },
                                                )
                                            }
                                            if (query.isNotBlank()) {
                                                TvButton(
                                                    label = stringResource(R.string.file_search_clear),
                                                    compact = true,
                                                    onClick = { query = "" },
                                                )
                                            }
                                        }
                                    }

                                    Spacer(Modifier.height(6.dp))

                                    // Status & Sort bar
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        val activeHeading = when {
                                            query.isNotBlank() -> stringResource(R.string.file_search_results_count, query, searchResultCount)
                                            filter != FileFilter.ALL -> stringResource(filter.labelResource()) + " · " +
                                                stringResource(R.string.file_manager_items_count, searchResultCount)
                                            browsingReceived -> stringResource(R.string.file_manager_received) + " · " +
                                                stringResource(R.string.file_manager_items_count, searchResultCount)
                                            else -> stringResource(R.string.file_manager_storage) + " · " +
                                                stringResource(R.string.file_manager_items_count, searchResultCount)
                                        }
                                        Text(
                                            text = activeHeading,
                                            modifier = Modifier.weight(1f),
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        TvButton(
                                            label = stringResource(
                                                when (sortMode) {
                                                    FileSortMode.NEWEST -> R.string.file_manager_sort_newest
                                                    FileSortMode.NAME -> R.string.file_manager_sort_name
                                                    FileSortMode.SIZE -> R.string.file_manager_sort_size
                                                }
                                            ),
                                            compact = true,
                                            containerColor = colors.surface,
                                            contentColor = colors.textSecondary,
                                            onClick = {
                                                sortMode = when (sortMode) {
                                                    FileSortMode.NEWEST -> FileSortMode.NAME
                                                    FileSortMode.NAME -> FileSortMode.SIZE
                                                    FileSortMode.SIZE -> FileSortMode.NEWEST
                                                }
                                            },
                                        )
                                    }

                                    if (clipboard.isNotEmpty()) {
                                        Spacer(Modifier.height(6.dp))
                                        TvButton(
                                            label = stringResource(
                                                if (pasteInProgress) R.string.file_operation_running else R.string.action_paste,
                                            ),
                                            fillWidth = true,
                                            focusable = !pasteInProgress,
                                            onClick = ::pasteClipboard,
                                        )
                                    }

                                    Spacer(Modifier.height(6.dp))

                                    Surface(
                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                        shape = RoundedCornerShape(14.dp),
                                        colors = SurfaceDefaults.colors(containerColor = colors.card.copy(alpha = 0.75f)),
                                    ) {
                                        FileBrowser(
                                            state = state,
                                            emptyText = stringResource(R.string.folder_empty),
                                            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
                                            labels = crumbLabels,
                                            allowMultiSelect = selectMode,
                                            selectedPaths = selected,
                                            autoFocus = !anyDialog && !showSearchBar,
                                            onToggleSelect = { file ->
                                                FirebaseEvents.track("feature_used", "feature_name" to "file_selection")
                                                val path = file.absolutePath
                                                selected = if (path in selected) selected - path else selected + path
                                            },
                                            onOpenFile = { file -> requestOpenFile(file) },
                                            query = query,
                                            searchFromRoot = searchFromRoot,
                                            filter = filter,
                                            favoritePaths = favorites,
                                            onResultsChanged = { searchResultCount = it },
                                            onToggleFavorite = ::toggleFavorite,
                                            sortMode = sortMode,
                                            showBreadcrumbs = filter == FileFilter.ALL,
                                            showFolderInSubtitle = filter != FileFilter.ALL || browsingReceived,
                                            externalEntries = if (isMediaCategory) categoryEntries else null,
                                            externalLoading = categoryLoading,
                                        )
                                    }

                                    if (selectMode && selected.isNotEmpty()) {
                                        Spacer(Modifier.height(8.dp))
                                        Surface(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(12.dp),
                                            colors = SurfaceDefaults.colors(containerColor = colors.card),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Text(
                                                    text = pluralStringResource(R.plurals.file_count_plural, selected.size, selected.size),
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.textPrimary,
                                                    maxLines = 1,
                                                )
                                                Row(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .horizontalScroll(rememberScrollState()),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    if (selected.size == 1) {
                                                        TvButton(
                                                            label = stringResource(R.string.action_details),
                                                            compact = true,
                                                            onClick = { infoFile = File(selected.first()) },
                                                        )
                                                    }
                                                    TvButton(
                                                        label = stringResource(R.string.action_copy),
                                                        compact = true,
                                                        onClick = {
                                                            clipboard = selected.map(::File)
                                                            clipboardMove = false
                                                            exitSelection()
                                                            message = context.getString(R.string.files_copied)
                                                        },
                                                    )
                                                    TvButton(
                                                        label = stringResource(R.string.action_move),
                                                        compact = true,
                                                        onClick = {
                                                            clipboard = selected.map(::File)
                                                            clipboardMove = true
                                                            exitSelection()
                                                            message = context.getString(R.string.files_ready_to_move)
                                                        },
                                                    )
                                                    TvButton(
                                                        label = stringResource(R.string.action_share),
                                                        compact = true,
                                                        onClick = {
                                                            shareFiles(context, selected.map(::File))
                                                            exitSelection()
                                                        },
                                                    )
                                                    TvButton(
                                                        label = stringResource(R.string.sftp_upload_action),
                                                        compact = true,
                                                        onClick = { sftpUploads = selected.map(::File); showSftp = true },
                                                    )
                                                    TvButton(
                                                        label = stringResource(R.string.delete_file),
                                                        compact = true,
                                                        containerColor = colors.error,
                                                        onClick = { pendingDelete = selected.map(::File) },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        message?.let { text ->
            DialogOverlay(
                title = stringResource(R.string.file_manager_title),
                message = text,
                confirmLabel = stringResource(R.string.ok),
                onConfirm = { message = null },
            )
        }

        if (pendingDelete.isNotEmpty()) {
            DialogOverlay(
                title = stringResource(R.string.delete_confirm_title),
                message = stringResource(R.string.delete_confirm_many, pendingDelete.size),
                confirmLabel = stringResource(R.string.delete_file),
                confirmColor = colors.error,
                onConfirm = ::deletePendingFiles,
                dismissLabel = stringResource(R.string.cancel),
                onDismiss = { pendingDelete = emptyList() },
            )
        }

        if (showCleanupConfirm) {
            DialogOverlay(
                title = stringResource(R.string.action_clean_storage),
                message = stringResource(R.string.clean_storage_confirm),
                confirmLabel = stringResource(R.string.action_clean_storage),
                dismissLabel = stringResource(R.string.cancel),
                onDismiss = { showCleanupConfirm = false },
                onConfirm = {
                    showCleanupConfirm = false
                    scope.launch {
                        val removed = withContext(Dispatchers.IO) {
                            cleanupTemporaryFiles(context, saveDir)
                        }
                        state.refresh()
                        dashboardRefreshVersion++
                        message = context.getString(R.string.clean_storage_result, removed)
                    }
                },
            )
        }

        pendingTrashDelete?.let { entry ->
            DialogOverlay(
                title = stringResource(R.string.recycle_bin_title),
                message = stringResource(R.string.recycle_bin_delete_confirm, entry.name),
                confirmLabel = stringResource(R.string.delete_permanently),
                confirmColor = colors.error,
                dismissLabel = stringResource(R.string.cancel),
                onDismiss = { pendingTrashDelete = null },
                onConfirm = {
                    pendingTrashDelete = null
                    scope.launch {
                        val deleted = withContext(Dispatchers.IO) { FileTrash.deletePermanently(context, entry) }
                        recycleBinEntries = withContext(Dispatchers.IO) { FileTrash.list(context) }
                        dashboardRefreshVersion++
                        if (!deleted) message = context.getString(R.string.error_storage)
                    }
                },
            )
        }

        if (showSftp) {
            CompositionLocalProvider(LocalControlsFocusable provides (previewFile == null)) {
                SftpScreen(
                    uploadFiles = sftpUploads,
                    onClose = {
                        showSftp = false
                        sftpUploads = emptyList()
                        state.refresh()
                        dashboardRefreshVersion++
                    },
                    onDownloaded = { file ->
                        markFileUsed(file)
                        state.refresh()
                        dashboardRefreshVersion++
                        if (isSupportedMediaFile(file)) previewFile = file
                    },
                )
            }
        }

        infoFile?.let { file ->
            FileInfoOverlay(
                file = file,
                onDismiss = { infoFile = null },
            )
        }

        pendingOpenFile?.let { file ->
            DialogOverlay(
                title = stringResource(R.string.open_file_title),
                message = stringResource(R.string.open_file_message, file.name),
                confirmLabel = stringResource(R.string.open_in_app),
                onConfirm = {
                    pendingOpenFile = null
                    markFileUsed(file)
                    previewFile = file
                },
                extraLabel = stringResource(R.string.open_with_another_app),
                onExtra = {
                    pendingOpenFile = null
                    openFileExternally(file)
                },
                dismissLabel = stringResource(R.string.cancel),
                onDismiss = { pendingOpenFile = null },
            )
        }

        previewFile?.let { file ->
            key(file.absolutePath) {
                val closePlayer: () -> Unit = {
                    previewFile = null
                    if (viewMode == FileManagerView.HUB) {
                        scope.launch {
                            delay(80)
                            runCatching { receivedFocus.requestFocus() }
                        }
                    }
                }
                val openExternally: () -> Unit = {
                    previewFile = null
                    openFileExternally(file)
                    if (viewMode == FileManagerView.HUB) {
                        scope.launch {
                            delay(80)
                            runCatching { receivedFocus.requestFocus() }
                        }
                    }
                }
                val previous = previousPreview?.let { prev ->
                    {
                        markFileUsed(prev)
                        previewFile = prev
                    }
                }
                val next = nextPreview?.let { nxt ->
                    {
                        markFileUsed(nxt)
                        previewFile = nxt
                    }
                }
                if (isVideoFile(file)) {
                    ExoVideoPlayer(
                        file = file,
                        onDismiss = closePlayer,
                        onShare = { shareFiles(context, listOf(file)) },
                        onOpenExternal = openExternally,
                        onPrevious = previous,
                        onNext = next,
                    )
                } else {
                    MediaPlayerScreen(
                        file = file,
                        onClose = closePlayer,
                        onShare = { shareFiles(context, listOf(file)) },
                        onOpenExternal = openExternally,
                        onPrevious = previous,
                        onNext = next,
                    )
                }
            }
        }
    }
}

private data class DashboardSnapshot(
    val storageStats: StorageStats?,
    val usbStorageStats: Map<String, StorageStats?>,
    val receivedSummary: ReceivedSummary,
    val recentFiles: List<RecentMediaItem>,
    val recycleBin: List<TrashedFile>,
    val categoryCounts: CategoryCounts,
)

@Composable
private fun FileManagerDashboard(
    compact: Boolean,
    receivedSummary: ReceivedSummary,
    storageStats: StorageStats?,
    usbLocations: List<StorageLocation>,
    usbStorageStats: Map<String, StorageStats?>,
    categoryCounts: CategoryCounts,
    countsScanning: Boolean,
    recentFiles: List<RecentMediaItem>,
    recycleBinCount: Int,
    hasFullAccess: Boolean,
    receivedFocus: FocusRequester,
    onOpenReceived: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenCategory: (FileFilter) -> Unit,
    onOpenRecentFile: (File) -> Unit,
    onOpenUsb: (StorageLocation) -> Unit,
    onOpenSftp: () -> Unit,
    onOpenRecycleBin: () -> Unit,
    onCleanStorage: () -> Unit,
    onRequestFullAccess: () -> Unit,
) {
    val colors = AppTheme.colors

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. Top row: Received Files at the top + Storage Gauge/Meter
        item(key = "hero_top") {
            if (compact) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ReceivedHeroCard(
                        summary = receivedSummary,
                        onClick = onOpenReceived,
                        modifier = Modifier.fillMaxWidth().focusRequester(receivedFocus),
                    )
                    StorageGaugeCard(
                        stats = storageStats,
                        usbCount = usbLocations.size,
                        onClick = onOpenStorage,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    ReceivedHeroCard(
                        summary = receivedSummary,
                        onClick = onOpenReceived,
                        modifier = Modifier.weight(1.15f).focusRequester(receivedFocus),
                    )
                    StorageGaugeCard(
                        stats = storageStats,
                        usbCount = usbLocations.size,
                        onClick = onOpenStorage,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // 2. One-click Media Categories: Video, Audio, Images, Documents, Favorites
        item(key = "categories") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(stringResource(R.string.file_manager_media_heading))
                if (compact) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MediaCategoryTile(
                                label = stringResource(R.string.category_video),
                                count = categoryCounts.videos,
                                scanning = countsScanning,
                                tint = colors.accent,
                                iconKind = AppIconKind.VIDEO,
                                onClick = { onOpenCategory(FileFilter.VIDEOS) },
                                modifier = Modifier.weight(1f),
                            )
                            MediaCategoryTile(
                                label = stringResource(R.string.category_audio),
                                count = categoryCounts.audio,
                                scanning = countsScanning,
                                tint = colors.success,
                                iconKind = AppIconKind.MUSIC,
                                onClick = { onOpenCategory(FileFilter.MUSIC) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MediaCategoryTile(
                                label = stringResource(R.string.category_image),
                                count = categoryCounts.images,
                                scanning = countsScanning,
                                tint = colors.info,
                                iconKind = AppIconKind.IMAGE,
                                onClick = { onOpenCategory(FileFilter.IMAGES) },
                                modifier = Modifier.weight(1f),
                            )
                            MediaCategoryTile(
                                label = stringResource(R.string.category_document),
                                count = categoryCounts.documents,
                                scanning = countsScanning,
                                tint = colors.warning,
                                iconKind = AppIconKind.DOCUMENT,
                                onClick = { onOpenCategory(FileFilter.DOCUMENTS) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        MediaCategoryTile(
                            label = stringResource(R.string.file_filter_favorites),
                            count = categoryCounts.favorites,
                            scanning = false,
                            tint = colors.warning,
                            iconKind = null,
                            isFavoriteStar = true,
                            onClick = { onOpenCategory(FileFilter.FAVORITES) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        MediaCategoryTile(
                            label = stringResource(R.string.category_video),
                            count = categoryCounts.videos,
                            scanning = countsScanning,
                            tint = colors.accent,
                            iconKind = AppIconKind.VIDEO,
                            onClick = { onOpenCategory(FileFilter.VIDEOS) },
                            modifier = Modifier.weight(1f),
                        )
                        MediaCategoryTile(
                            label = stringResource(R.string.category_audio),
                            count = categoryCounts.audio,
                            scanning = countsScanning,
                            tint = colors.success,
                            iconKind = AppIconKind.MUSIC,
                            onClick = { onOpenCategory(FileFilter.MUSIC) },
                            modifier = Modifier.weight(1f),
                        )
                        MediaCategoryTile(
                            label = stringResource(R.string.category_image),
                            count = categoryCounts.images,
                            scanning = countsScanning,
                            tint = colors.info,
                            iconKind = AppIconKind.IMAGE,
                            onClick = { onOpenCategory(FileFilter.IMAGES) },
                            modifier = Modifier.weight(1f),
                        )
                        MediaCategoryTile(
                            label = stringResource(R.string.category_document),
                            count = categoryCounts.documents,
                            scanning = countsScanning,
                            tint = colors.warning,
                            iconKind = AppIconKind.DOCUMENT,
                            onClick = { onOpenCategory(FileFilter.DOCUMENTS) },
                            modifier = Modifier.weight(1f),
                        )
                        MediaCategoryTile(
                            label = stringResource(R.string.file_filter_favorites),
                            count = categoryCounts.favorites,
                            scanning = false,
                            tint = colors.warning,
                            iconKind = null,
                            isFavoriteStar = true,
                            onClick = { onOpenCategory(FileFilter.FAVORITES) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // 3. Recently Used Files
        item(key = "recent_used") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(stringResource(R.string.file_manager_recent_title))
                if (recentFiles.isEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = SurfaceDefaults.colors(containerColor = colors.card.copy(alpha = 0.7f)),
                    ) {
                        Text(
                            text = stringResource(R.string.file_manager_recent_empty),
                            fontSize = 14.sp,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        )
                    }
                } else if (compact) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        recentFiles.take(6).forEach { recent ->
                            RecentFileCard(
                                item = recent,
                                compact = true,
                                onClick = { onOpenRecentFile(recent.file) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
                    ) {
                        items(recentFiles, key = { it.file.absolutePath }) { recent ->
                            RecentFileCard(
                                item = recent,
                                compact = false,
                                onClick = { onOpenRecentFile(recent.file) },
                                modifier = Modifier.width(222.dp),
                            )
                        }
                    }
                }
            }
        }

        // 4. Locations & Tools (Storage, USBs, SFTP, Recycle Bin, Clean Storage)
        item(key = "locations_tools") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(stringResource(R.string.file_manager_locations_heading))
                val internalFree = storageStats?.let {
                    stringResource(R.string.file_manager_storage_free, formatBytes(it.availableBytes))
                } ?: stringResource(R.string.file_manager_browse_folders)
                val recycleLabel = if (recycleBinCount == 0) {
                    stringResource(R.string.file_manager_recycle_empty_short)
                } else {
                    stringResource(R.string.file_manager_recycle_count, recycleBinCount)
                }

                if (compact) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LocationToolTile(
                            title = stringResource(R.string.file_manager_internal_storage),
                            subtitle = if (hasFullAccess) internalFree else stringResource(R.string.perm_full_action),
                            iconKind = AppIconKind.STORAGE,
                            tint = colors.accentSecondary,
                            onClick = if (hasFullAccess) onOpenStorage else onRequestFullAccess,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        usbLocations.forEach { loc ->
                            val usbFree = usbStorageStats[loc.root.absolutePath]?.let {
                                stringResource(R.string.file_manager_storage_free, formatBytes(it.availableBytes))
                            } ?: stringResource(R.string.file_manager_browse_folders)
                            LocationToolTile(
                                title = loc.label,
                                subtitle = usbFree,
                                iconKind = AppIconKind.STORAGE,
                                tint = colors.info,
                                onClick = { onOpenUsb(loc) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        LocationToolTile(
                            title = stringResource(R.string.sftp_action),
                            subtitle = stringResource(R.string.file_manager_sftp_desc),
                            iconKind = AppIconKind.LINK,
                            tint = colors.accent,
                            onClick = onOpenSftp,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        LocationToolTile(
                            title = stringResource(R.string.action_recycle_bin),
                            subtitle = recycleLabel,
                            iconKind = AppIconKind.TRASH,
                            tint = colors.warning,
                            onClick = onOpenRecycleBin,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        LocationToolTile(
                            title = stringResource(R.string.action_clean_storage),
                            subtitle = stringResource(R.string.file_manager_clean_desc),
                            iconKind = AppIconKind.CLEAN,
                            tint = colors.success,
                            onClick = onCleanStorage,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
                    ) {
                        item(key = "loc_internal") {
                            LocationToolTile(
                                title = stringResource(R.string.file_manager_internal_storage),
                                subtitle = if (hasFullAccess) internalFree else stringResource(R.string.perm_full_action),
                                iconKind = AppIconKind.STORAGE,
                                tint = colors.accentSecondary,
                                onClick = if (hasFullAccess) onOpenStorage else onRequestFullAccess,
                                modifier = Modifier.width(230.dp),
                            )
                        }
                        items(usbLocations, key = { it.root.absolutePath }) { loc ->
                            val usbFree = usbStorageStats[loc.root.absolutePath]?.let {
                                stringResource(R.string.file_manager_storage_free, formatBytes(it.availableBytes))
                            } ?: stringResource(R.string.file_manager_browse_folders)
                            LocationToolTile(
                                title = loc.label,
                                subtitle = usbFree,
                                iconKind = AppIconKind.STORAGE,
                                tint = colors.info,
                                onClick = { onOpenUsb(loc) },
                                modifier = Modifier.width(230.dp),
                            )
                        }
                        item(key = "loc_sftp") {
                            LocationToolTile(
                                title = stringResource(R.string.sftp_action),
                                subtitle = stringResource(R.string.file_manager_sftp_desc),
                                iconKind = AppIconKind.LINK,
                                tint = colors.accent,
                                onClick = onOpenSftp,
                                modifier = Modifier.width(220.dp),
                            )
                        }
                        item(key = "loc_trash") {
                            LocationToolTile(
                                title = stringResource(R.string.action_recycle_bin),
                                subtitle = recycleLabel,
                                iconKind = AppIconKind.TRASH,
                                tint = colors.warning,
                                onClick = onOpenRecycleBin,
                                modifier = Modifier.width(210.dp),
                            )
                        }
                        item(key = "loc_clean") {
                            LocationToolTile(
                                title = stringResource(R.string.action_clean_storage),
                                subtitle = stringResource(R.string.file_manager_clean_desc),
                                iconKind = AppIconKind.CLEAN,
                                tint = colors.success,
                                onClick = onCleanStorage,
                                modifier = Modifier.width(220.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = AppTheme.colors
    TvButton(
        label = label,
        compact = true,
        containerColor = if (selected) colors.accent else colors.surface,
        contentColor = if (selected) colors.onAccent else colors.textSecondary,
        onClick = onClick,
    )
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun CompactPermissionStrip(
    description: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    val colors = AppTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.accent.copy(alpha = 0.12f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = description,
                fontSize = 13.sp,
                color = colors.textSecondary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TvButton(
                label = actionLabel,
                compact = true,
                primary = true,
                onClick = onAction,
            )
        }
    }
}

/**
 * Explains which access level is missing and offers it in one press.
 * Non-blocking on purpose: the browser below still works with whatever the
 * app is allowed to see, so this never traps the user.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PermissionBanner(
    description: String,
    actionLabel: String,
    onAction: () -> Unit,
    actionModifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.accent.copy(alpha = 0.14f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.perm_title),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                )
                Text(
                    text = description,
                    fontSize = 13.sp,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            TvButton(
                label = actionLabel,
                modifier = actionModifier,
                primary = true,
                onClick = onAction,
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun RecycleBinView(
    entries: List<TrashedFile>,
    onRestore: (TrashedFile) -> Unit,
    onDeletePermanently: (TrashedFile) -> Unit,
) {
    val colors = AppTheme.colors
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text(
            stringResource(R.string.recycle_bin_title),
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary,
        )
        Text(
            stringResource(R.string.recycle_bin_description),
            fontSize = 13.sp,
            color = colors.textMuted,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
        )
        if (entries.isEmpty()) {
            Text(stringResource(R.string.recycle_bin_empty), color = colors.textSecondary)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                items(entries, key = { it.id }) { entry ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        colors = SurfaceDefaults.colors(containerColor = colors.surface),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    entry.name,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    entry.originalPath,
                                    fontSize = 11.sp,
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TvButton(
                                label = stringResource(R.string.restore_file),
                                compact = true,
                                onClick = { onRestore(entry) },
                            )
                            TvButton(
                                label = stringResource(R.string.delete_permanently),
                                compact = true,
                                containerColor = colors.error,
                                onClick = { onDeletePermanently(entry) },
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun openFileWithTv(context: Context, file: File): String? {
    return try {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val mime = MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(file.extension.lowercase())
            ?: "*/*"
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        val chooser = Intent.createChooser(intent, context.getString(R.string.open_with_title))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
        null
    } catch (_: ActivityNotFoundException) {
        context.getString(R.string.open_failed)
    } catch (e: Exception) {
        e.message ?: context.getString(R.string.error_unknown)
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun DialogOverlay(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    dismissLabel: String? = null,
    onDismiss: (() -> Unit)? = null,
    confirmColor: Color = Color.Unspecified,
    extraLabel: String? = null,
    onExtra: (() -> Unit)? = null,
) {
    val colors = AppTheme.colors
    val simpleUi = AppTheme.simpleUi
    val confirmBg = if (confirmColor == Color.Unspecified) colors.accent else confirmColor
    val confirmFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    var popupVisible by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    val scrimAlpha by animateFloatAsState(if (popupVisible) 0.8f else 0f, label = "popupScrim")

    LaunchedEffect(Unit) { popupVisible = true }
    fun closeWithAnimation(action: () -> Unit) {
        if (closing) return
        closing = true
        popupVisible = false
        scope.launch {
            delay(if (simpleUi) 0L else POPUP_EXIT_DURATION_MS.toLong())
            action()
        }
    }

    LaunchedEffect(Unit) { runCatching { confirmFocus.requestFocus() } }
    if (onDismiss != null) BackHandler(enabled = !closing) { closeWithAnimation(onDismiss) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .consumeTaps { onDismiss?.let { closeWithAnimation(it) } }
            .background(Color.Black.copy(alpha = scrimAlpha)),
        contentAlignment = Alignment.Center,
    ) {
        PopupMotion(visible = popupVisible) {
            Surface(
                modifier = Modifier.consumeTaps().widthIn(max = 520.dp).fillMaxWidth(0.95f),
                shape = RoundedCornerShape(16.dp),
                colors = SurfaceDefaults.colors(containerColor = colors.card),
            ) {
                Column(modifier = Modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(text = title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    Text(text = message, fontSize = 15.sp, color = colors.textMuted)
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (dismissLabel != null && onDismiss != null) {
                            TvButton(label = dismissLabel, onClick = { closeWithAnimation(onDismiss) })
                        }
                        if (extraLabel != null && onExtra != null) {
                            TvButton(label = extraLabel, onClick = { closeWithAnimation(onExtra) })
                        }
                        TvButton(
                            label = confirmLabel,
                            modifier = Modifier.focusRequester(confirmFocus),
                            containerColor = confirmBg,
                            onClick = { closeWithAnimation(onConfirm) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BasicSearchField(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val controlsFocusable = LocalControlsFocusable.current
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(color = colors.textPrimary, fontSize = 16.sp),
        cursorBrush = SolidColor(colors.accent),
        modifier = modifier
            .background(colors.surface, RoundedCornerShape(10.dp))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) colors.accent else colors.textMuted.copy(alpha = 0.35f),
                shape = RoundedCornerShape(10.dp),
            )
            .focusProperties { canFocus = controlsFocusable }
            .onFocusChanged { focused = it.isFocused }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        decorationBox = { inner ->
            if (value.isBlank()) Text(stringResource(R.string.file_search_hint), color = colors.textMuted, fontSize = 15.sp)
            inner()
        },
    )
}

private fun isSupportedMediaFile(file: File): Boolean {
    val ext = file.extension.lowercase(Locale.US)
    return ext in MediaImageExtensions || ext in MediaVideoExtensions || ext in MediaAudioExtensions
}

private fun isVideoFile(file: File): Boolean =
    file.extension.lowercase(Locale.US) in MediaVideoExtensions

private fun videoSiblings(file: File): List<File> {
    val parent = file.parentFile ?: return listOf(file)
    return runCatching {
        parent.listFiles()
            ?.filter { it.isFile && !it.name.startsWith(".") && isVideoFile(it) }
            ?.sortedBy { it.name.lowercase() }
    }.getOrNull().orEmpty().ifEmpty { listOf(file) }
}

private fun FileFilter.labelResource(): Int = when (this) {
    FileFilter.ALL -> R.string.category_all
    FileFilter.IMAGES -> R.string.category_image
    FileFilter.VIDEOS -> R.string.category_video
    FileFilter.MUSIC -> R.string.category_audio
    FileFilter.DOCUMENTS -> R.string.category_document
    FileFilter.FAVORITES -> R.string.file_filter_favorites
}

private fun loadFavorites(context: Context): Set<String> = context
    .getSharedPreferences("localsend_prefs", Context.MODE_PRIVATE)
    .getStringSet("favorite_paths", emptySet())?.toSet().orEmpty()

private fun saveFavorites(context: Context, paths: Set<String>) {
    context.getSharedPreferences("localsend_prefs", Context.MODE_PRIVATE)
        .edit().putStringSet("favorite_paths", paths).apply()
}

private fun cleanupTemporaryFiles(context: Context, receiveDirectory: File): Int {
    var deleted = 0
    fun removeTemporaryFiles(folder: File, depth: Int = 0) {
        if (depth > 12) return
        folder.listFiles()?.forEach { file ->
            if (file.isDirectory) removeTemporaryFiles(file, depth + 1)
            else if (file.extension.lowercase(Locale.US) in PartialTransferExtensions &&
                runCatching { file.delete() }.getOrDefault(false)
            ) deleted++
        }
    }
    removeTemporaryFiles(receiveDirectory)
    context.cacheDir.listFiles()?.forEach { file ->
        if (runCatching { if (file.isDirectory) file.deleteRecursively() else file.delete() }.getOrDefault(false)) deleted++
    }
    return deleted
}

private fun shareFiles(context: Context, files: List<File>) {
    if (files.isEmpty()) return
    val uris = files.map { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) }
    val intent = if (uris.size == 1) Intent(Intent.ACTION_SEND).apply {
        type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(files.first().extension.lowercase()) ?: "*/*"
        putExtra(Intent.EXTRA_STREAM, uris.first())
    } else Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "*/*"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_file)))
}
