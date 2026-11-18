package com.crazylabs.localsendplus.ui.files

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.webkit.MimeTypeMap
import android.media.MediaScannerConnection
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.font.FontWeight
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
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.data.files.FileTrash
import com.crazylabs.localsendplus.data.files.TrashedFile
import com.crazylabs.localsendplus.core.FirebaseEvents
import com.crazylabs.localsendplus.core.FirebaseDiagnostics
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.components.ScreenScaffold
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.PopupMotion
import com.crazylabs.localsendplus.ui.components.POPUP_EXIT_DURATION_MS
import com.crazylabs.localsendplus.ui.components.consumeTaps
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Full file manager.
 *
 * Rooted at the device's shared storage when it is readable (legacy TV boxes),
 * and at the app's own receive folder otherwise — so it always works, even on
 * scoped-storage builds where the shared root cannot be listed.
 *
 * Everything is D-pad driven: folders open in place, the breadcrumb bar jumps
 * straight to any ancestor, and Back steps up a level and only leaves the
 * screen once you are at the root. Files can be opened with the TV's own
 * player, or selected and deleted in bulk.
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

    // Storage permission state. Re-checked every time the screen comes back to
    // the foreground (grants can happen in system settings, so we only learn
    // about them on return) and after the runtime dialog closes. The checks and
    // USB enumeration run off-main so the first frame is never delayed by a
    // mounted-volume query.
    var hasBasic by remember { mutableStateOf(StorageAccess.hasBasicAccess(context)) }
    var hasFull by remember { mutableStateOf(StorageAccess.hasFullAccess(context)) }
    var permanentlyDenied by remember { mutableStateOf(false) }
    var usbLocations by remember { mutableStateOf<List<StorageLocation>>(emptyList()) }
    fun refreshAccess() {
        scope.launch {
            val access = withContext(Dispatchers.IO) {
                Triple(
                    StorageAccess.hasBasicAccess(context),
                    StorageAccess.hasFullAccess(context),
                    discoverUsbLocations(context),
                )
            }
            hasBasic = access.first
            hasFull = access.second
            usbLocations = access.third
        }
    }
    LaunchedEffect(Unit) { refreshAccess() }

    LaunchedEffect(hasBasic, hasFull) {
        FirebaseEvents.track("storage_access_state", "basic" to hasBasic, "full" to hasFull)
    }

    val activity = context as? androidx.activity.ComponentActivity
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        refreshAccess()
        FirebaseEvents.track("permission_result", "permission" to "storage_basic", "granted" to results.values.all { it })
        // Denied AND the system won't show the dialog again = "don't ask
        // again" (or policy). Stop asking; point at system settings instead.
        val denied = results.filterValues { !it }.keys
        permanentlyDenied = denied.isNotEmpty() && denied.none { perm ->
            activity?.shouldShowRequestPermissionRationale(perm) == true
        }
    }

    // Without full access the shared storage root is unreadable, so the
    // browser stays rooted at what the app can always see. Denying the
    // permission limits the feature instead of breaking it.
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
    // The receive folder is stored lazily. Create it off-main and re-list once
    // it exists so the first visit to a fresh install is not an empty screen.
    LaunchedEffect(saveDir) {
        withContext(Dispatchers.IO) { saveDir.mkdirs() }
        state.refresh()
    }
    DisposableEffect(activity, state) {
        if (activity == null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshAccess()
                // A transfer may have landed while another app was open.
                // Re-read the current folder so the new file is visible
                // without leaving and re-entering the screen.
                state.refresh()
            }
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }
    var selectMode by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var pendingDelete by remember { mutableStateOf<List<File>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var searchFromRoot by remember { mutableStateOf(false) }
    var searchResultCount by remember { mutableStateOf(0) }
    var filter by remember { mutableStateOf(FileFilter.ALL) }
    var favorites by remember { mutableStateOf<Set<String>>(emptySet()) }
    var previewFile by remember { mutableStateOf<File?>(null) }
    var pendingOpenFile by remember { mutableStateOf<File?>(null) }
    var infoFile by remember { mutableStateOf<File?>(null) }
    var clipboard by remember { mutableStateOf<List<File>>(emptyList()) }
    var clipboardMove by remember { mutableStateOf(false) }
    var pasteInProgress by remember { mutableStateOf(false) }
    var showCleanupConfirm by remember { mutableStateOf(false) }
    var showRecycleBin by remember { mutableStateOf(false) }
    var showSftp by remember { mutableStateOf(false) }
    var sftpUploads by remember { mutableStateOf<List<File>>(emptyList()) }
    var recycleBinEntries by remember { mutableStateOf<List<TrashedFile>>(emptyList()) }
    var pendingTrashDelete by remember { mutableStateOf<TrashedFile?>(null) }

    // SharedPreferences and the trash index are disk-backed. Load them once,
    // off-main, so opening the file manager never waits on storage.
    LaunchedEffect(Unit) {
        favorites = withContext(Dispatchers.IO) { loadFavorites(context) }
    }

    // Only videos get previous/next navigation; the sibling list is built when
    // the player opens, not while browsing, so large folders stay cheap.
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
    // A search field may still own focus when the player opens. Clear it and
    // dismiss the IME so the remote-driven player never flashes a keyboard.
    LaunchedEffect(previewFile, pendingOpenFile) {
        if (previewFile != null || pendingOpenFile != null) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    val anyDialog = message != null || pendingDelete.isNotEmpty() || showCleanupConfirm ||
        pendingTrashDelete != null || pendingOpenFile != null || infoFile != null

    // While a dialog is up, the page behind it refuses focus (so the D-pad
    // can't get lost back there); when it closes, focus returns to the folder
    // row instead of vanishing.
    val folderFocus = remember { FocusRequester() }
    val sftpFocus = remember { FocusRequester() }
    val permissionFocus = remember { FocusRequester() }
    val needsPermission = !hasBasic || !hasFull
    // Missing access is the first thing the user should be able to fix. The
    // browser below yields initial focus while the banner is present, so the
    // D-pad lands on "Allow access"/"Open settings" instead of a file row.
    LaunchedEffect(needsPermission) {
        if (needsPermission) {
            delay(120)
            runCatching { permissionFocus.requestFocus() }
        }
    }
    var dialogWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(anyDialog, needsPermission) {
        if (anyDialog) dialogWasOpen = true
        else if (dialogWasOpen) {
            runCatching {
                if (needsPermission) permissionFocus.requestFocus() else folderFocus.requestFocus()
            }
        }
    }

    // Put focus back on the SFTP entry after the popup's exit animation.
    var sftpWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(showSftp) {
        if (showSftp) {
            sftpWasOpen = true
        } else if (sftpWasOpen) {
            sftpWasOpen = false
            delay(80)
            runCatching { sftpFocus.requestFocus() }
        }
    }

    // Deep links (home "Received files" tile, notifications) land straight in
    // the receive folder instead of the storage root.
    LaunchedEffect(startInReceived) {
        if (startInReceived) {
            withContext(Dispatchers.IO) { saveDir.mkdirs() }
            state.open(saveDir)
            state.refresh()
        }
    }

    fun exitSelection() {
        selectMode = false
        selected = emptySet()
    }

    fun openReceivedFolder() {
        scope.launch {
            withContext(Dispatchers.IO) { saveDir.mkdirs() }
            exitSelection()
            state.open(saveDir)
            state.refresh()
        }
    }

    // The success popup can ask an already-open File Manager to jump straight
    // to the received folder. Close any layer that would hide the result first,
    // then consume the one-shot signal so a later visit starts normally.
    LaunchedEffect(openReceivedSignal) {
        if (openReceivedSignal > 0) {
            previewFile = null
            pendingOpenFile = null
            infoFile = null
            showSftp = false
            showRecycleBin = false
            showCleanupConfirm = false
            message = null
            pendingDelete = emptyList()
            pendingTrashDelete = null
            query = ""
            filter = FileFilter.ALL
            searchFromRoot = false
            exitSelection()
            withContext(Dispatchers.IO) { saveDir.mkdirs() }
            state.open(saveDir)
            state.refresh()
            onReceivedSignalHandled()
        }
    }

    fun updateQuery(value: String) {
        query = value
        if (value.isBlank() && filter != FileFilter.ALL) state.returnToCurrentRoot()
    }

    fun updateFilter(value: FileFilter) {
        filter = value
        if (value != FileFilter.ALL && query.isBlank()) state.returnToCurrentRoot()
    }

    fun toggleFavorite(file: File) {
        val path = file.absolutePath
        val updated = if (path in favorites) favorites - path else favorites + path
        favorites = updated
        LocalSendCore.backgroundScope.launch(Dispatchers.IO) {
            saveFavorites(context, updated)
        }
    }

    fun openFileExternally(file: File) {
        openFileWithTv(context, file)?.let { message = it }
    }

    // The built-in viewer only handles media. Other files go straight to the
    // system "Open with" chooser; media gets a small in-app vs external choice
    // so a codec the TV cannot decode never becomes a dead end.
    fun requestOpenFile(file: File) {
        FirebaseEvents.track("feature_used", "feature_name" to "file_open")
        if (isSupportedMediaFile(file)) {
            pendingOpenFile = file
        } else {
            openFileExternally(file)
        }
    }

    fun openRecycleBin() {
        showRecycleBin = true
        scope.launch {
            recycleBinEntries = withContext(Dispatchers.IO) { FileTrash.list(context) }
        }
    }

    fun restoreFromRecycleBin(entry: TrashedFile) {
        scope.launch {
            val restored = withContext(Dispatchers.IO) { FileTrash.restore(context, entry) }
            recycleBinEntries = withContext(Dispatchers.IO) { FileTrash.list(context) }
            if (restored) {
                MediaScannerConnection.scanFile(context, arrayOf(entry.originalPath), null, null)
                state.refresh()
                message = context.getString(R.string.file_restored)
            } else message = context.getString(R.string.error_storage)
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
                allMoved
            }
            FirebaseEvents.track("file_operation_completed", "operation" to "delete", "success" to succeeded, "file_count" to count)
            exitSelection()
            state.refresh()
            recycleBinEntries = withContext(Dispatchers.IO) { FileTrash.list(context) }
            message = context.getString(if (succeeded) R.string.files_moved_to_trash else R.string.error_storage)
        }
    }

    // Back is layered: first leave selection mode, then walk up the tree, and
    // only when both are exhausted does the system pop the screen.
    BackHandler(enabled = previewFile == null && !showSftp && (showRecycleBin || selectMode || state.canGoUp)) {
        when {
            showRecycleBin -> showRecycleBin = false
            selectMode -> exitSelection()
            else -> state.up()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalControlsFocusable provides (!anyDialog && previewFile == null && !showSftp)) {
            ScreenScaffold(
                title = stringResource(R.string.file_manager_title),
                onBack = onBack,
                actions = {
                    if (selectMode) {
                        TvButton(
                            label = stringResource(R.string.action_cancel_selection),
                            onClick = ::exitSelection,
                        )
                    } else {
                        TvButton(
                            label = stringResource(R.string.action_select),
                            onClick = { selectMode = true },
                        )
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
                    Spacer(Modifier.height(14.dp))
                } else if (!hasFull) {
                    PermissionBanner(
                        description = stringResource(R.string.perm_full_desc),
                        actionLabel = stringResource(R.string.perm_full_action),
                        actionModifier = Modifier.focusRequester(permissionFocus),
                        onAction = {
                            FirebaseEvents.track("permission_settings_opened", "permission" to "all_files_access")
                            StorageAccess.openFullAccessSettings(context)
                        },
                    )
                    Spacer(Modifier.height(14.dp))
                }

                BoxWithConstraints(Modifier.fillMaxSize()) {
                val compactHeight = maxHeight < 760.dp
                if (maxWidth < 720.dp) {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                BasicSearchField(value = query, onValueChange = ::updateQuery,
                                    modifier = Modifier.weight(1f))
                                TvButton(
                                    label = stringResource(if (searchFromRoot) R.string.search_scope_root else R.string.search_scope_folder),
                                    compact = true,
                                    onClick = { searchFromRoot = !searchFromRoot },
                                )
                                if (query.isNotBlank()) TvButton(label = stringResource(R.string.file_search_clear), compact = true,
                                    onClick = { query = "" })
                            }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(androidx.compose.foundation.rememberScrollState())
                                // Keep the focus ring inside the scroll
                                // viewport when the chip pops on focus.
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            fileFilters().forEach { (kind, label) ->
                                TvButton(label = label, compact = true,
                                    containerColor = if (filter == kind) colors.accent else colors.surface,
                                    contentColor = if (filter == kind) colors.onAccent else colors.textSecondary,
                                    onClick = { updateFilter(kind) })
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(androidx.compose.foundation.rememberScrollState())
                                // Keep the focus ring inside the scroll
                                // viewport when the chip pops on focus.
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            TvButton(label = stringResource(R.string.file_manager_received),
                                modifier = Modifier.focusRequester(folderFocus), compact = true,
                                onClick = ::openReceivedFolder)
                            if (root.absolutePath != saveDir.absolutePath) TvButton(
                                label = stringResource(R.string.file_manager_storage), compact = true,
                                onClick = { exitSelection(); state.reset() })
                            TvButton(label = stringResource(R.string.action_clean_storage), compact = true,
                                onClick = { showCleanupConfirm = true })
                            TvButton(label = stringResource(R.string.action_recycle_bin), compact = true,
                                onClick = ::openRecycleBin)
                            TvButton(label = stringResource(R.string.sftp_action), compact = true,
                                modifier = Modifier.focusRequester(sftpFocus),
                                onClick = { exitSelection(); sftpUploads = emptyList(); showSftp = true })
                            usbLocations.forEach { location ->
                                TvButton(label = location.label, compact = true,
                                    onClick = { exitSelection(); state.openLocation(location.root) })
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (query.isNotBlank()) stringResource(R.string.file_search_results_count, query, searchResultCount)
                                else stringResource(R.string.file_filter_active, stringResource(filter.labelResource())),
                                modifier = Modifier.weight(1f), fontSize = 14.sp, color = colors.textSecondary,
                            )
                            if (selectMode && selected.isNotEmpty()) {
                                if (selected.size == 1) {
                                    TvButton(label = stringResource(R.string.action_details), compact = true, onClick = {
                                        infoFile = File(selected.first())
                                    })
                                }
                                TvButton(label = stringResource(R.string.action_copy), compact = true, onClick = {
                                    clipboard = selected.map(::File); clipboardMove = false; exitSelection(); message = context.getString(R.string.files_copied)
                                })
                                TvButton(label = stringResource(R.string.action_move), compact = true, onClick = {
                                    clipboard = selected.map(::File); clipboardMove = true; exitSelection(); message = context.getString(R.string.files_ready_to_move)
                                })
                                TvButton(label = stringResource(R.string.action_share), compact = true, onClick = {
                                    shareFiles(context, selected.map(::File)); exitSelection()
                                })
                                TvButton(label = stringResource(R.string.sftp_upload_action), compact = true,
                                    onClick = { sftpUploads = selected.map(::File); showSftp = true })
                                TvButton(label = stringResource(R.string.delete_file), compact = true, containerColor = colors.error,
                                    onClick = { pendingDelete = selected.map(::File) })
                            }
                        }
                        if (clipboard.isNotEmpty()) TvButton(
                            label = stringResource(
                                if (pasteInProgress) R.string.file_operation_running else R.string.action_paste,
                            ),
                            fillWidth = true,
                            focusable = !pasteInProgress,
                            onClick = ::pasteClipboard,
                        )
                        Surface(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = SurfaceDefaults.colors(containerColor = colors.card),
                        ) {
                            if (showRecycleBin) {
                                RecycleBinView(
                                    entries = recycleBinEntries,
                                    onRestore = ::restoreFromRecycleBin,
                                    onDeletePermanently = { pendingTrashDelete = it },
                                )
                            } else FileBrowser(
                                state = state, emptyText = stringResource(R.string.folder_empty),
                                modifier = Modifier.fillMaxSize().padding(12.dp), labels = crumbLabels,
                                allowMultiSelect = selectMode, selectedPaths = selected,
                                autoFocus = !needsPermission,
                                onToggleSelect = { file ->
                                    FirebaseEvents.track("feature_used", "feature_name" to "file_selection")
                                    selected = if (file.absolutePath in selected) selected - file.absolutePath else selected + file.absolutePath
                                },
                                onOpenFile = { file ->
                                    requestOpenFile(file)
                                },
                                query = query, filter = filter, favoritePaths = favorites,
                                searchFromRoot = searchFromRoot,
                                onResultsChanged = { searchResultCount = it },
                                onToggleFavorite = ::toggleFavorite,
                            )
                        }
                    }
                } else {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Surface(
                        modifier = Modifier.width(248.dp).fillMaxSize(),
                        shape = RoundedCornerShape(12.dp),
                        colors = SurfaceDefaults.colors(containerColor = colors.card),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            // Where to look comes first: the folders people open most.
                            TvButton(label = stringResource(R.string.file_manager_received),
                                modifier = Modifier.focusRequester(folderFocus), fillWidth = true,
                                containerColor = colors.surface, contentColor = colors.textPrimary,
                                onClick = ::openReceivedFolder)
                            if (root.absolutePath != saveDir.absolutePath) {
                                TvButton(label = stringResource(R.string.file_manager_storage), fillWidth = true,
                                    containerColor = colors.surface, contentColor = colors.textPrimary,
                                    onClick = { exitSelection(); state.reset() })
                            }
                            usbLocations.forEach { location ->
                                TvButton(label = location.label, fillWidth = true,
                                    containerColor = colors.surface, contentColor = colors.textPrimary,
                                    onClick = { exitSelection(); state.openLocation(location.root) })
                            }
                            TvButton(label = stringResource(R.string.sftp_action), fillWidth = true,
                                modifier = Modifier.focusRequester(sftpFocus),
                                containerColor = colors.surface, contentColor = colors.textPrimary,
                                onClick = { exitSelection(); sftpUploads = emptyList(); showSftp = true })

                            Spacer(Modifier.height(6.dp))
                            Text(stringResource(R.string.file_search_heading), fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
                            BasicSearchField(value = query, onValueChange = ::updateQuery,
                                modifier = Modifier.fillMaxWidth())
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TvButton(
                                    label = stringResource(if (searchFromRoot) R.string.search_scope_root else R.string.search_scope_folder),
                                    compact = true,
                                    onClick = { searchFromRoot = !searchFromRoot },
                                )
                                if (query.isNotEmpty()) TvButton(label = stringResource(R.string.file_search_clear), compact = true,
                                    onClick = { query = "" })
                            }

                            Spacer(Modifier.height(6.dp))
                            Text(stringResource(R.string.file_filter_heading), fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold, color = colors.textSecondary)
                            fileFilters().forEach { (kind, label) ->
                                TvButton(label = (if (filter == kind) "\u2713  " else "") + label,
                                    fillWidth = true,
                                    containerColor = if (filter == kind) colors.accent.copy(alpha = 0.18f) else Color.Transparent,
                                    contentColor = if (filter == kind) colors.textPrimary else colors.textSecondary,
                                    onClick = { updateFilter(kind) })
                            }
                            if (compactHeight) {
                                Text(stringResource(R.string.scroll_hint), fontSize = 14.sp,
                                    color = colors.textMuted, modifier = Modifier.padding(start = 6.dp, top = 2.dp))
                            }

                            // Housekeeping last, set apart from navigation.
                            Spacer(Modifier.height(6.dp))
                            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.divider))
                            TvButton(label = stringResource(R.string.action_recycle_bin), fillWidth = true,
                                onClick = ::openRecycleBin)
                            TvButton(label = stringResource(R.string.action_clean_storage), fillWidth = true,
                                onClick = { showCleanupConfirm = true })
                        }
                    }

                    Column(modifier = Modifier.weight(1f).fillMaxSize()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (query.isNotBlank()) stringResource(R.string.file_search_results_count, query, searchResultCount)
                                    else stringResource(R.string.file_filter_active, stringResource(filter.labelResource())),
                                    fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary,
                                )
                            }
                        }
                        if (clipboard.isNotEmpty()) {
                            TvButton(
                                label = stringResource(
                                    if (pasteInProgress) R.string.file_operation_running else R.string.action_paste,
                                ),
                                fillWidth = true,
                                focusable = !pasteInProgress,
                                onClick = ::pasteClipboard,
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        Surface(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = SurfaceDefaults.colors(containerColor = colors.card.copy(alpha = 0.7f)),
                        ) {
                            if (showRecycleBin) {
                                RecycleBinView(
                                    entries = recycleBinEntries,
                                    onRestore = ::restoreFromRecycleBin,
                                    onDeletePermanently = { pendingTrashDelete = it },
                                )
                            } else FileBrowser(
                                state = state,
                                emptyText = stringResource(R.string.folder_empty),
                                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
                                labels = crumbLabels,
                                allowMultiSelect = selectMode,
                                selectedPaths = selected,
                                autoFocus = !needsPermission,
                                onToggleSelect = { file ->
                                    FirebaseEvents.track("feature_used", "feature_name" to "file_selection")
                                    val path = file.absolutePath
                                    selected = if (path in selected) selected - path else selected + path
                                },
                                onOpenFile = { file ->
                                    requestOpenFile(file)
                                },
                                query = query,
                                searchFromRoot = searchFromRoot,
                                filter = filter,
                                favoritePaths = favorites,
                                onResultsChanged = { searchResultCount = it },
                                onToggleFavorite = ::toggleFavorite,
                            )
                        }
                        // Pinned while items are selected: what is selected
                        // and everything that can be done with it.
                        if (selectMode && selected.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = SurfaceDefaults.colors(containerColor = colors.card),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = pluralStringResource(R.plurals.file_count_plural, selected.size, selected.size),
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                    )
                                    // Scrolls sideways if the actions do not fit.
                                    Row(
                                        modifier = Modifier.weight(1f)
                                            .horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (selected.size == 1) {
                                            TvButton(label = stringResource(R.string.action_details), compact = true, onClick = {
                                                infoFile = File(selected.first())
                                            })
                                        }
                                        TvButton(label = stringResource(R.string.action_copy), compact = true, onClick = {
                                            clipboard = selected.map { File(it) }; clipboardMove = false; exitSelection(); message = context.getString(R.string.files_copied)
                                        })
                                        TvButton(label = stringResource(R.string.action_move), compact = true, onClick = {
                                            clipboard = selected.map { File(it) }; clipboardMove = true; exitSelection(); message = context.getString(R.string.files_ready_to_move)
                                        })
                                        TvButton(label = stringResource(R.string.action_share), compact = true, onClick = {
                                            shareFiles(context, selected.map { File(it) }); exitSelection()
                                        })
                                        TvButton(label = stringResource(R.string.sftp_upload_action), compact = true,
                                            onClick = { sftpUploads = selected.map { File(it) }; showSftp = true })
                                        TvButton(label = stringResource(R.string.delete_file), compact = true, containerColor = colors.error,
                                            onClick = { pendingDelete = selected.map { File(it) } })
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

        // Dialogs live outside the scaffold so the scrim covers the whole
        // screen, header included.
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
                    },
                    onDownloaded = { file ->
                        state.refresh()
                        // A remote photo/video/song opens straight in the
                        // full-screen player; closing it returns to the popup.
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
                    scope.launch {
                        delay(80)
                        runCatching { folderFocus.requestFocus() }
                    }
                }
                val openExternally: () -> Unit = {
                    previewFile = null
                    openFileExternally(file)
                    scope.launch {
                        delay(80)
                        runCatching { folderFocus.requestFocus() }
                    }
                }
                val previous = previousPreview?.let { previous -> { previewFile = previous } }
                val next = nextPreview?.let { next -> { previewFile = next } }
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
                .padding(horizontal = 20.dp, vertical = 16.dp),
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
                    modifier = Modifier.padding(top = 4.dp),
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
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Text(stringResource(R.string.recycle_bin_title), fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
        Text(stringResource(R.string.recycle_bin_description), fontSize = 13.sp,
            color = colors.textMuted, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
        if (entries.isEmpty()) {
            Text(stringResource(R.string.recycle_bin_empty), color = colors.textSecondary)
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp),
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
                                Text(entry.name, fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary, maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Text(entry.originalPath, fontSize = 11.sp,
                                    color = colors.textMuted, maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                            TvButton(label = stringResource(R.string.restore_file), compact = true,
                                onClick = { onRestore(entry) })
                            TvButton(label = stringResource(R.string.delete_permanently), compact = true,
                                containerColor = colors.error,
                                onClick = { onDeletePermanently(entry) })
                        }
                    }
                }
            }
        }
    }
}

/** Opens [file] in whatever the TV provides. Returns an error message on failure. */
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
        // createChooser always shows the system "Open with" popup instead of
        // silently launching a default handler, which matters on TVs where the
        // only installed player may not decode the file.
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

/**
 * Simple modal card used for confirmations and messages. Kept hand-rolled so it
 * matches the TV focus/border language and avoids pulling in extra dialogs.
 */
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

    // Land focus inside the dialog, and let Back dismiss it.
    LaunchedEffect(Unit) { runCatching { confirmFocus.requestFocus() } }
    if (onDismiss != null) BackHandler(enabled = !closing) { closeWithAnimation(onDismiss) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // Swallow taps so they never reach the page behind; a tap on the
            // scrim itself dismisses, like any phone dialog.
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
        textStyle = androidx.compose.ui.text.TextStyle(color = colors.textPrimary, fontSize = 16.sp),
        cursorBrush = SolidColor(colors.accent),
        modifier = modifier
            .background(colors.surface, RoundedCornerShape(10.dp))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) colors.accent else colors.textMuted.copy(alpha = 0.35f),
                shape = RoundedCornerShape(10.dp),
            )
            // The text field is not a TvButton, so it needs the same dialog
            // focus gate or the D-pad can wander behind an open popup.
            .focusProperties { canFocus = controlsFocusable }
            .onFocusChanged { focused = it.isFocused }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        decorationBox = { inner ->
            if (value.isBlank()) Text(stringResource(R.string.file_search_hint), color = colors.textMuted, fontSize = 16.sp)
            inner()
        },
    )
}


private fun isSupportedMediaFile(file: File): Boolean = when (file.extension.lowercase()) {
    "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif",
    "mp4", "mkv", "webm", "avi", "mov", "m4v", "3gp", "ts", "mpeg", "mpg",
    "mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "mid", "midi" -> true
    else -> false
}

private fun isVideoFile(file: File): Boolean = when (file.extension.lowercase()) {
    "mp4", "mkv", "webm", "avi", "mov", "m4v", "3gp", "ts", "mpeg", "mpg" -> true
    else -> false
}

/**
 * Videos in the same folder, in the same order the browser sorts them. This is
 * only consulted when the player opens, so a huge folder costs one directory
 * read rather than a scan for every visible row.
 */
private fun videoSiblings(file: File): List<File> {
    val parent = file.parentFile ?: return listOf(file)
    return runCatching {
        parent.listFiles()
            ?.filter { it.isFile && !it.name.startsWith(".") && isVideoFile(it) }
            ?.sortedBy { it.name.lowercase() }
    }.getOrNull().orEmpty().ifEmpty { listOf(file) }
}

@Composable
private fun fileFilters(): List<Pair<FileFilter, String>> = listOf(
    FileFilter.ALL to stringResource(R.string.category_all),
    FileFilter.IMAGES to stringResource(R.string.category_image),
    FileFilter.VIDEOS to stringResource(R.string.category_video),
    FileFilter.MUSIC to stringResource(R.string.category_audio),
    FileFilter.DOCUMENTS to stringResource(R.string.category_document),
    FileFilter.FAVORITES to stringResource(R.string.file_filter_favorites),
)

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
            else if (file.extension.lowercase() in setOf("tmp", "part", "temp", "download") &&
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
