@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class, androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.crazylabs.localsendplus.ui.files

import android.os.Environment
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.core.FirebaseEvents
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.data.files.FileTrash
import com.crazylabs.localsendplus.data.files.TrashedFile
import com.crazylabs.localsendplus.ui.components.AnimatedPopupDialog
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.components.LiveDot
import com.crazylabs.localsendplus.ui.components.RequestInitialFocus
import com.crazylabs.localsendplus.ui.components.ScreenScaffold
import com.crazylabs.localsendplus.ui.components.blockFocusWhen
import com.crazylabs.localsendplus.ui.components.popupDuration
import com.crazylabs.localsendplus.ui.components.showFocusIndication
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun FileManagerScreen(
    onBack: () -> Unit,
    startInReceived: Boolean = false,
    initialFile: File? = null,
    onInitialFileHandled: () -> Unit = {},
    openReceivedSignal: Int = 0,
    onReceivedSignalHandled: () -> Unit = {},
    onFilesChanged: () -> Unit = {},
) {
    val context = LocalContext.current
    val simpleUi = AppTheme.simpleUi
    val scope = rememberCoroutineScope()
    val colors = AppTheme.colors
    LaunchedEffect(Unit) { FirebaseEvents.track("file_manager_opened", "received_folder" to startInReceived) }

    var saveDir by remember { mutableStateOf(LocalSendCore.settings.saveDirectory) }
    var hasBasic by remember { mutableStateOf(StorageAccess.hasBasicAccess(context)) }
    var hasFull by remember { mutableStateOf(StorageAccess.hasFullAccess(context)) }
    var permanentlyDenied by remember { mutableStateOf(false) }
    var usbLocations by remember { mutableStateOf<List<StorageLocation>>(emptyList()) }
    val activity = context as? ComponentActivity
    val root = remember(hasBasic, hasFull) {
        @Suppress("DEPRECATION")
        val external = Environment.getExternalStorageDirectory()
        if (hasFull && external != null) external else saveDir
    }
    val crumbLabels = buildMap {
        put(root.absolutePath, stringResource(if (root.absolutePath == saveDir.absolutePath) R.string.breadcrumb_received else R.string.breadcrumb_root))
        put(saveDir.absolutePath, stringResource(R.string.breadcrumb_received))
        usbLocations.forEach { put(it.root.absolutePath, it.label) }
    }
    val state = rememberFileBrowserState(root)
    var gridView by remember { mutableStateOf(LocalSendCore.settings.fileManagerGridView) }
    var viewMode by remember { mutableStateOf(if (startInReceived) FileManagerView.BROWSER else FileManagerView.HUB) }
    var enteredDirectlyInReceived by remember { mutableStateOf(startInReceived) }
    var selectMode by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var message by remember { mutableStateOf<String?>(null) }
    var showSearchBar by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var searchFromRoot by remember { mutableStateOf(false) }
    var searchResultCount by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf(FileFilter.ALL) }
    var sortMode by remember { mutableStateOf(if (startInReceived) FileSortMode.NEWEST else FileSortMode.NAME) }
    var previewFile by remember { mutableStateOf<File?>(null) }
    var infoFile by remember { mutableStateOf<File?>(null) }
    var clipboard by remember { mutableStateOf<List<File>>(emptyList()) }
    var clipboardMove by remember { mutableStateOf(false) }
    var storageOperationLabel by remember { mutableStateOf<Int?>(null) }
    var progressLabel by remember { mutableStateOf<Int?>(null) }
    var showStorageProgress by remember { mutableStateOf(false) }
    val pasteInProgress = storageOperationLabel == R.string.pasting_files
    var showCleanupConfirm by remember { mutableStateOf(false) }
    var showEmptyBinConfirm by remember { mutableStateOf(false) }
    var showPermissionPrompt by remember { mutableStateOf(false) }
    var showSftp by remember { mutableStateOf(false) }
    var sftpUploads by remember { mutableStateOf<List<File>>(emptyList()) }
    var recycleBinEntries by remember { mutableStateOf<List<TrashedFile>>(emptyList()) }
    var pendingTrashDelete by remember { mutableStateOf<TrashedFile?>(null) }
    var pendingDeleteFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var storageStats by remember { mutableStateOf<StorageStats?>(null) }
    var usbStorageStats by remember { mutableStateOf<Map<String, StorageStats?>>(emptyMap()) }
    var receivedSummary by remember { mutableStateOf(ReceivedSummary(0, null)) }
    var recentFiles by remember { mutableStateOf<List<RecentMediaItem>>(emptyList()) }
    var categoryCounts by remember { mutableStateOf(CategoryCounts()) }
    var countsScanning by remember { mutableStateOf(true) }
    var dashboardRefreshVersion by remember { mutableIntStateOf(0) }
    var categoryEntries by remember { mutableStateOf<List<BrowserEntry>>(emptyList()) }
    var categoryLoading by remember { mutableStateOf(false) }

    fun applyDashboardSnapshot(snapshot: DashboardSnapshot) {
        storageStats = snapshot.storageStats
        usbStorageStats = snapshot.usbStorageStats
        receivedSummary = snapshot.receivedSummary
        recentFiles = snapshot.recentFiles
        recycleBinEntries = snapshot.recycleBin
    }

    fun refreshAccess() {
        scope.launch {
            saveDir = withContext(Dispatchers.IO) { LocalSendCore.settings.prepareSaveDirectory() }
            val access = withContext(Dispatchers.IO) { Triple(StorageAccess.hasBasicAccess(context), StorageAccess.hasFullAccess(context), discoverUsbLocations(context)) }
            hasBasic = access.first; hasFull = access.second; usbLocations = access.third; dashboardRefreshVersion++
        }
    }

    LaunchedEffect(Unit) { refreshAccess() }
    LaunchedEffect(hasBasic, hasFull) { FirebaseEvents.track("storage_access_state", "basic" to hasBasic, "full" to hasFull) }
    LaunchedEffect(dashboardRefreshVersion, saveDir, hasBasic, usbLocations, storageOperationLabel) {
        if (storageOperationLabel != null) return@LaunchedEffect
        applyDashboardSnapshot(withContext(Dispatchers.IO) { loadDashboardSnapshot(context, saveDir, usbLocations, hasBasic) })
    }
    LaunchedEffect(dashboardRefreshVersion, hasBasic, hasFull, usbLocations, storageOperationLabel) {
        countsScanning = true
        if (storageOperationLabel != null) return@LaunchedEffect
        categoryCounts = withContext(Dispatchers.IO) {
            MediaLibrary.loadCategoryCounts(context, saveDir, root, usbLocations, hasBasic, hasFull)
        }
        countsScanning = false
    }

    val isMediaCategory = viewMode == FileManagerView.BROWSER && filter in setOf(FileFilter.VIDEOS, FileFilter.MUSIC, FileFilter.IMAGES, FileFilter.DOCUMENTS)
    LaunchedEffect(isMediaCategory, filter, state.version, dashboardRefreshVersion, hasBasic, hasFull, usbLocations, storageOperationLabel) {
        if (!isMediaCategory || storageOperationLabel != null) return@LaunchedEffect
        categoryLoading = true
        categoryEntries = withContext(Dispatchers.IO) { MediaLibrary.loadCategoryEntries(context, filter, saveDir, root, usbLocations, hasBasic, hasFull) }
        categoryLoading = false
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        refreshAccess(); FirebaseEvents.track("permission_result", "permission" to "storage_basic", "granted" to results.values.all { it })
        val denied = results.filterValues { !it }.keys
        permanentlyDenied = denied.isNotEmpty() && denied.none { activity?.shouldShowRequestPermissionRationale(it) == true }
    }
    DisposableEffect(activity, state) {
        if (activity == null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) { refreshAccess(); state.refresh() } }
        activity.lifecycle.addObserver(observer); onDispose { activity.lifecycle.removeObserver(observer) }
    }

    var previewVideos by remember { mutableStateOf<List<File>>(emptyList()) }
    LaunchedEffect(previewFile) { val file = previewFile; previewVideos = if (file != null && isVideoFile(file)) withContext(Dispatchers.IO) { videoSiblings(file) } else emptyList() }
    val previewIndex = previewVideos.indexOfFirst { it.absolutePath == previewFile?.absolutePath }
    val anyDialog = message != null || showCleanupConfirm || showEmptyBinConfirm || showPermissionPrompt ||
        pendingTrashDelete != null || pendingDeleteFiles.isNotEmpty() || infoFile != null
    val receivedFocus = remember { FocusRequester() }
    val permissionFocus = remember { FocusRequester() }
    val searchFieldFocus = remember { FocusRequester() }
    val contentFocus = remember { FocusRequester() }
    val fileListFocus = remember { FocusRequester() }
    val overviewFocus = remember { FocusRequester() }
    var screenHasFocus by remember { mutableStateOf(false) }
    var hasFocusedScreen by remember { mutableStateOf(false) }
    var returnFromOverlay by remember { mutableStateOf(false) }
    val controlsAllowed = !anyDialog && previewFile == null && !showSftp && storageOperationLabel == null && !showStorageProgress
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val usesDirectionalFocus = showFocusIndication()

    fun rememberContentFocus() {
        returnFromOverlay = contentFocus.saveFocusedChild() || returnFromOverlay
    }

    LaunchedEffect(controlsAllowed, windowFocused, usesDirectionalFocus, screenHasFocus, viewMode, returnFromOverlay) {
        if (!controlsAllowed || !windowFocused || !usesDirectionalFocus) return@LaunchedEffect
        if (!screenHasFocus && (hasFocusedScreen || returnFromOverlay)) {
            // Give Compose a frame to restore focus naturally before trying the previous control.
            withFrameNanos { }
            if (!screenHasFocus && !(returnFromOverlay && contentFocus.restoreFocusedChild())) {
                val fallback = when (viewMode) {
                    FileManagerView.HUB -> if (hasBasic) receivedFocus else permissionFocus
                    FileManagerView.RECYCLE_BIN -> overviewFocus
                    FileManagerView.BROWSER -> when {
                        fileListFocus.restoreFocusedChild() -> null
                        showSearchBar -> searchFieldFocus
                        else -> overviewFocus
                    }
                }
                runCatching { fallback?.requestFocus() }
            }
        }
        returnFromOverlay = false
    }
    if (viewMode == FileManagerView.HUB) {
        RequestInitialFocus(if (hasBasic) receivedFocus else permissionFocus)
    }
    if (showSearchBar) RequestInitialFocus(searchFieldFocus)

    LaunchedEffect(startInReceived) { if (startInReceived) { val ok = withContext(Dispatchers.IO) { LocalSendCore.settings.prepareSaveDirectory() == saveDir }; state.open(saveDir, verifiedDirectory = ok); state.refresh(); viewMode = FileManagerView.BROWSER; filter = FileFilter.ALL; sortMode = FileSortMode.NEWEST } }

    fun exitSelection() { selectMode = false; selected = emptySet() }
    fun openOverview() { exitSelection(); query = ""; showSearchBar = false; filter = FileFilter.ALL; enteredDirectlyInReceived = false; viewMode = FileManagerView.HUB; dashboardRefreshVersion++ }
    fun openRecycleBin() { exitSelection(); viewMode = FileManagerView.RECYCLE_BIN; dashboardRefreshVersion++ }
    fun openReceivedFolder() { scope.launch { val ok = withContext(Dispatchers.IO) { LocalSendCore.settings.prepareSaveDirectory() == saveDir }; exitSelection(); filter = FileFilter.ALL; query = ""; showSearchBar = false; sortMode = FileSortMode.NEWEST; state.open(saveDir, verifiedDirectory = ok); state.refresh(); viewMode = FileManagerView.BROWSER } }
    fun openCategory(f: FileFilter) { exitSelection(); query = ""; showSearchBar = false; filter = f; sortMode = FileSortMode.NEWEST; state.returnToCurrentRoot(); viewMode = FileManagerView.BROWSER }
    fun openFolderRoot(target: File?) { exitSelection(); filter = FileFilter.ALL; query = ""; showSearchBar = false; sortMode = FileSortMode.NAME; if (target == null) state.reset() else state.openLocation(target); viewMode = FileManagerView.BROWSER }
    LaunchedEffect(openReceivedSignal) {
        if (openReceivedSignal > 0) {
            previewFile = null; infoFile = null; showSftp = false; showCleanupConfirm = false; showEmptyBinConfirm = false; message = null; showPermissionPrompt = false; pendingTrashDelete = null; pendingDeleteFiles = emptyList()
            query = ""; showSearchBar = false; filter = FileFilter.ALL; searchFromRoot = false; sortMode = FileSortMode.NEWEST; exitSelection()
            val ok = withContext(Dispatchers.IO) { LocalSendCore.settings.prepareSaveDirectory() == saveDir }; state.open(saveDir, verifiedDirectory = ok); state.refresh(); viewMode = FileManagerView.BROWSER; onReceivedSignalHandled()
        }
    }

    fun markFileUsed(file: File) = scope.launch {
        withContext(Dispatchers.IO) { RecentFilesStore.recordUsed(context, file) }
        dashboardRefreshVersion++
    }
    fun shareFilesList(files: List<File>) { scope.launch { shareFilesAsync(context, files)?.let { message = it } } }
    fun openFileExternally(file: File) { markFileUsed(file); scope.launch { openFileWithTvAsync(context, file)?.let { message = it } } }
    fun requestOpenFile(file: File) {
        FirebaseEvents.track("feature_used", "feature_name" to "file_open")
        if (isSupportedMediaFile(file)) {
            returnFromOverlay = contentFocus.saveFocusedChild()
            markFileUsed(file)
            previewFile = file
        } else {
            openFileExternally(file)
        }
    }
    LaunchedEffect(initialFile) {
        initialFile?.let {
            requestOpenFile(it)
            onInitialFileHandled()
        }
    }

    fun <T> runStorageOperation(label: Int, operation: () -> T, onComplete: (T) -> Unit) {
        if (storageOperationLabel != null) return
        rememberContentFocus()
        storageOperationLabel = label
        scope.launch {
            var shownAt: Long? = null
            val showProgress = launch {
                delay(250)
                shownAt = SystemClock.elapsedRealtime()
                progressLabel = label
                showStorageProgress = true
            }
            try {
                val result = withContext(Dispatchers.IO) { operation() }
                onComplete(result)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message = context.getString(R.string.error_storage)
            } finally {
                showProgress.cancel()
                state.refresh()
                dashboardRefreshVersion++
                onFilesChanged()
                try {
                    shownAt?.let { start ->
                        delay((500L - (SystemClock.elapsedRealtime() - start)).coerceAtLeast(0L))
                        showStorageProgress = false
                        delay(popupDuration(simpleUi).toLong())
                    }
                } finally {
                    showStorageProgress = false
                    storageOperationLabel = null
                }
            }
        }
    }

    fun performDelete(files: List<File>, permanent: Boolean) {
        pendingDeleteFiles = emptyList()
        returnFromOverlay = contentFocus.saveFocusedChild() || returnFromOverlay
        if (files.any { previewFile == it }) previewFile = null
        runStorageOperation(
            label = if (permanent) R.string.deleting_files else R.string.moving_files_to_trash,
            operation = { removeSelectedFiles(context, files, permanent) },
        ) { removed ->
            val remaining = files - removed.toSet()
            state.hideRemovedEntries(removed)
            categoryEntries = categoryEntries.filterNot { entry -> removed.any { FileTrash.contains(it, entry.file) } }
            clipboard = clipboard.filterNot { file -> removed.any { FileTrash.contains(it, file) } }
            selected = remaining.mapTo(mutableSetOf()) { it.absolutePath }
            selectMode = selectMode && selected.isNotEmpty()
            message = when {
                remaining.isEmpty() && permanent -> null
                remaining.isEmpty() -> context.getString(R.string.files_moved_to_trash)
                files.size == 1 -> context.getString(R.string.file_remove_failed, files.single().name)
                else -> context.getString(R.string.file_remove_partial, removed.size, files.size)
            }
            val sharedStorage = Environment.getExternalStorageDirectory()
            if (!hasFull && remaining.any { FileTrash.contains(sharedStorage, it) && !FileTrash.contains(saveDir, it) }) {
                showPermissionPrompt = true
            }
            FirebaseEvents.track("file_operation_completed", "operation" to if (permanent) "delete_forever" else "trash", "success" to remaining.isEmpty(), "file_count" to files.size)
        }
    }

    fun restoreFromBin(entry: TrashedFile) {
        runStorageOperation(R.string.restoring_file, { FileTrash.restore(context, entry) }) { ok ->
            message = if (ok) context.getString(R.string.file_restored)
            else context.getString(R.string.file_restore_failed, entry.name)
        }
    }

    fun pasteClipboard() {
        if (clipboard.isEmpty()) return
        val sources = clipboard
        val moving = clipboardMove
        val targetDir = state.currentDir
        runStorageOperation(R.string.pasting_files, { pasteFileEntries(sources, targetDir, moving) }) { ok ->
            clipboard = emptyList()
            message = context.getString(if (ok) R.string.files_pasted else R.string.error_storage)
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
    BackHandler(enabled = controlsAllowed && (viewMode != FileManagerView.HUB || selectMode)) { handleScreenBack() }

    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalControlsFocusable provides (LocalControlsFocusable.current && controlsAllowed)) {
            ScreenScaffold(
                title = stringResource(R.string.file_manager_title),
                onBack = handleScreenBack,
                modifier = Modifier.blockFocusWhen(!controlsAllowed)
                    .onFocusChanged {
                        screenHasFocus = it.hasFocus
                        if (it.hasFocus) hasFocusedScreen = true
                    }
                    .focusGroup(),
                dense = viewMode == FileManagerView.BROWSER,
                actions = {
                    FileManagerHeaderActions(
                        viewMode = viewMode, selectMode = selectMode, showSearchBar = showSearchBar,
                        overviewFocus = overviewFocus,
                        onStartHubSearch = { exitSelection(); filter = FileFilter.ALL; searchFromRoot = true; showSearchBar = true; viewMode = FileManagerView.BROWSER },
                        onExitSelection = ::exitSelection,
                        onToggleBrowserSearch = { showSearchBar = !showSearchBar; if (!showSearchBar) query = "" },
                        onEnterSelection = { selectMode = true }, onOpenOverview = ::openOverview,
                    )
                },
            ) {
                Column(Modifier.fillMaxSize().focusRequester(contentFocus).focusGroup()) {
                    if (!hasBasic) {
                        PermissionBanner(stringResource(R.string.perm_desc), stringResource(if (permanentlyDenied) R.string.perm_full_action else R.string.perm_grant), onAction = { if (permanentlyDenied) StorageAccess.openAppSettings(context) else permissionLauncher.launch(StorageAccess.basicPermissions()) }, actionModifier = Modifier.focusRequester(permissionFocus))
                        Spacer(Modifier.height(10.dp))
                    } else if (!hasFull && viewMode != FileManagerView.BROWSER) {
                        CompactPermissionStrip(stringResource(R.string.perm_full_desc), stringResource(R.string.perm_full_action)) { StorageAccess.openFullAccessSettings(context) }
                        Spacer(Modifier.height(8.dp))
                    }
                    BoxWithConstraints(Modifier.weight(1f).fillMaxSize()) {
                        val isCompact = maxWidth < 720.dp
                        when (viewMode) {
                            FileManagerView.HUB -> FileManagerDashboard(
                                compact = isCompact,
                                receivedSummary = receivedSummary,
                                storageStats = storageStats,
                                usbLocations = usbLocations,
                                usbStorageStats = usbStorageStats,
                                categoryCounts = categoryCounts,
                                countsScanning = countsScanning,
                                recentFiles = recentFiles,
                                recycleBinCount = recycleBinEntries.size,
                                recycleBinBytes = FileTrash.totalBytes(recycleBinEntries),
                                receivedFocus = receivedFocus,
                                onOpenReceived = ::openReceivedFolder,
                                onOpenStorage = {
                                    if (hasBasic) openFolderRoot(null)
                                    else permissionLauncher.launch(StorageAccess.basicPermissions())
                                },
                                onOpenCategory = ::openCategory,
                                onOpenRecentFile = ::requestOpenFile,
                                onOpenUsb = { openFolderRoot(it.root) },
                                onOpenSftp = {
                                    returnFromOverlay = contentFocus.saveFocusedChild()
                                    sftpUploads = emptyList()
                                    showSftp = true
                                },
                                onOpenRecycleBin = ::openRecycleBin,
                                onCleanStorage = { returnFromOverlay = contentFocus.saveFocusedChild(); showCleanupConfirm = true },
                            )
                            FileManagerView.RECYCLE_BIN -> Surface(Modifier.fillMaxSize(), shape = RoundedCornerShape(14.dp), colors = SurfaceDefaults.colors(containerColor = colors.card.copy(alpha = 0.8f))) {
                                RecycleBinView(recycleBinEntries, onRestore = ::restoreFromBin, onDeletePermanently = { pendingTrashDelete = it }, onEmptyAll = { showEmptyBinConfirm = true })
                            }
                            FileManagerView.BROWSER -> FileManagerBrowserView(
                                state = state,
                                saveDir = saveDir,
                                root = root,
                                usbLocations = usbLocations,
                                crumbLabels = crumbLabels,
                                filter = filter,
                                sortMode = sortMode,
                                showSearchBar = showSearchBar,
                                query = query,
                                searchFromRoot = searchFromRoot,
                                searchResultCount = searchResultCount,
                                selectMode = selectMode,
                                selected = selected,
                                clipboard = clipboard,
                                pasteInProgress = pasteInProgress,
                                anyDialog = anyDialog,
                                screenHasFocus = screenHasFocus,
                                isMediaCategory = isMediaCategory,
                                categoryEntries = categoryEntries,
                                categoryLoading = categoryLoading,
                                searchFieldFocus = searchFieldFocus,
                                fileListFocus = fileListFocus,
                                overviewFocus = overviewFocus,
                                gridView = gridView,
                                onToggleGridView = {
                                    gridView = !gridView
                                    LocalSendCore.settings.fileManagerGridView = gridView
                                },
                                onOpenOverview = ::openOverview,
                                onOpenReceived = ::openReceivedFolder,
                                onOpenCategory = ::openCategory,
                                onOpenStorage = { openFolderRoot(null) },
                                onOpenUsb = { openFolderRoot(it.root) },
                                onUpdateQuery = {
                                    query = it
                                    if (it.isBlank() && filter != FileFilter.ALL) state.returnToCurrentRoot()
                                },
                                onToggleSearchScope = { searchFromRoot = !searchFromRoot },
                                onCycleSort = {
                                    sortMode = when (sortMode) {
                                        FileSortMode.NEWEST -> FileSortMode.NAME
                                        FileSortMode.NAME -> FileSortMode.SIZE
                                        FileSortMode.SIZE -> FileSortMode.NEWEST
                                    }
                                },
                                onPaste = ::pasteClipboard,
                                onResultsChanged = { searchResultCount = it },
                                onToggleSelect = { file ->
                                    val path = file.absolutePath
                                    selected = if (path in selected) selected - path else selected + path
                                },
                                onOpenFile = ::requestOpenFile,
                                onLongPressFile = { file ->
                                    selectMode = true
                                    selected = selected + file.absolutePath
                                },
                                onShowDetails = {
                                    rememberContentFocus()
                                    infoFile = File(selected.first())
                                },
                                onCopySelected = {
                                    rememberContentFocus()
                                    clipboard = selected.map(::File)
                                    clipboardMove = false
                                    exitSelection()
                                    message = context.getString(R.string.files_copied)
                                },
                                onMoveSelected = {
                                    rememberContentFocus()
                                    clipboard = selected.map(::File)
                                    clipboardMove = true
                                    exitSelection()
                                    message = context.getString(R.string.files_ready_to_move)
                                },
                                onShareSelected = {
                                    shareFilesList(selected.map(::File))
                                    exitSelection()
                                },
                                onUploadSelected = {
                                    rememberContentFocus()
                                    sftpUploads = selected.map(::File)
                                    showSftp = true
                                },
                                onDeleteSelected = {
                                    rememberContentFocus()
                                    pendingDeleteFiles = selected.map(::File)
                                },
                            )
                        }
                    }
                }
            }
        }
        FileManagerOverlays(
            context = context, message = message.takeIf { storageOperationLabel == null }, onDismissMessage = { message = null }, showCleanupConfirm = showCleanupConfirm,
            onConfirmCleanup = {
                showCleanupConfirm = false
                runStorageOperation(R.string.file_operation_running, { cleanupTemporaryFiles(context, saveDir) }) { removed ->
                    message = context.getString(R.string.clean_storage_result, removed)
                }
            },
            onDismissCleanup = { showCleanupConfirm = false },
            showEmptyBinConfirm = showEmptyBinConfirm, recycleBinEntries = recycleBinEntries,
            onConfirmEmptyBin = {
                showEmptyBinConfirm = false
                runStorageOperation(R.string.deleting_files, { FileTrash.empty(context) }) { ok ->
                    if (!ok) message = context.getString(R.string.recycle_bin_empty_failed)
                }
            },
            onDismissEmptyBin = { showEmptyBinConfirm = false },
            pendingTrashDelete = pendingTrashDelete,
            onConfirmTrashDelete = { entry ->
                pendingTrashDelete = null
                runStorageOperation(R.string.deleting_files, { FileTrash.deletePermanently(context, entry) }) { ok ->
                    if (!ok) message = context.getString(R.string.file_remove_failed, entry.name)
                }
            },
            onDismissTrashDelete = { pendingTrashDelete = null },
            pendingDeleteFiles = pendingDeleteFiles,
            onMoveToRecycleBin = { files -> performDelete(files, permanent = false) },
            onDeleteForever = { files -> performDelete(files, permanent = true) },
            onDismissDeleteChoice = { pendingDeleteFiles = emptyList() },
            showPermissionPrompt = showPermissionPrompt && storageOperationLabel == null,
            onOpenPermissionSettings = { showPermissionPrompt = false; message = null; StorageAccess.openFullAccessSettings(context) },
            onDismissPermissionPrompt = { showPermissionPrompt = false; message = null },
            showSftp = showSftp, sftpUploads = sftpUploads,
            onCloseSftp = { showSftp = false; sftpUploads = emptyList(); state.refresh(); dashboardRefreshVersion++ },
            onSftpFileOpened = { f -> markFileUsed(f); state.refresh(); dashboardRefreshVersion++; if (isSupportedMediaFile(f)) previewFile = f },
            infoFile = infoFile, onDismissInfo = { infoFile = null }, previewFile = previewFile, previewVideos = previewVideos, previewIndex = previewIndex,
            onClosePreview = { previewFile = null },
            onSharePreview = { f -> shareFilesList(listOf(f)) },
            onOpenExternal = { f -> previewFile = null; openFileExternally(f) },
            onOpenPreviewSibling = { sibling -> markFileUsed(sibling); previewFile = sibling },
            onRequestDeletePreview = { f -> pendingDeleteFiles = listOf(f) },
        )
        progressLabel?.let { label ->
            AnimatedPopupDialog(
                visible = showStorageProgress,
                onDismissRequest = {},
                dismissOnBackPress = false,
            ) {
                Surface(shape = RoundedCornerShape(16.dp), colors = SurfaceDefaults.colors(containerColor = colors.card)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        LiveDot(active = true, color = colors.accent)
                        Text(stringResource(label), color = colors.textPrimary)
                    }
                }
            }
        }
    }
}
