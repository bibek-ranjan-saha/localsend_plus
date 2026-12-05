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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import com.crazylabs.localsendplus.ui.components.AppIcon
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.FavoriteStar
import com.crazylabs.localsendplus.ui.components.TvFocusFrame
import com.crazylabs.localsendplus.ui.components.rememberClickSound
import com.crazylabs.localsendplus.ui.components.rememberFocusScale
import com.crazylabs.localsendplus.ui.components.touchClickable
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
 * Rooted at the device's shared storage when it is readable, and at the app's
 * own receive folder otherwise — so it always works, even on scoped-storage
 * builds where the shared root cannot be listed.
 *
 * Layout:
 *  - wide screens: a sidebar of Places / Browse by type / Tools beside the list;
 *  - phones: a search bar, one row of place + type chips, then the list.
 *
 * Interaction follows the conventions people already know from phone file
 * managers: tap opens, long-press (or holding OK on a remote, or "Select")
 * starts a selection, and a contextual action bar shows what can be done with
 * the selection. Copy/Move put items on a clipboard shown as a "Paste here"
 * bar; short confirmations appear as a snackbar instead of a modal dialog.
 */
@OptIn(ExperimentalTvMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun FileManagerScreen(
    onBack: () -> Unit,
    startInReceived: Boolean = false,
    openReceivedSignal: Int = 0,
    onReceivedSignalHandled: () -> Unit = {},
    /** Hands files to the LocalSend send flow. */
    onSendFiles: (List<File>) -> Unit = {},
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
    // browser stays rooted at what the app can always see.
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
    // The receive folder is created lazily. Create it off-main and re-list once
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
                state.refresh()
            }
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }

    var selectMode by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var visibleEntries by remember { mutableStateOf<List<File>>(emptyList()) }
    var pendingDelete by remember { mutableStateOf<List<File>>(emptyList()) }
    var snackbar by remember { mutableStateOf<String?>(null) }
    var snackbarId by remember { mutableStateOf(0) }
    var query by remember { mutableStateOf("") }
    var searchFromRoot by remember { mutableStateOf(false) }
    var searchResultCount by remember { mutableStateOf(0) }
    var filter by remember { mutableStateOf(FileFilter.ALL) }
    var sortOrder by remember { mutableStateOf(SortOrder.NAME) }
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
    var showMoreMenu by remember { mutableStateOf(false) }
    // Search is opened on purpose. A text field that sits in the D-pad path
    // pops the keyboard whenever focus passes over it.
    var searchOpen by remember { mutableStateOf(false) }
    /** Items an open "⋮" menu acts on (one row, or the whole selection). */
    var menuTarget by remember { mutableStateOf<List<File>?>(null) }
    /** Bumped to send focus back to the list row the user was on. */
    var listFocusSignal by remember { mutableStateOf(0) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showNewFolder by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<File?>(null) }
    var sftpUploads by remember { mutableStateOf<List<File>>(emptyList()) }
    var recycleBinEntries by remember { mutableStateOf<List<TrashedFile>>(emptyList()) }
    var pendingTrashDelete by remember { mutableStateOf<TrashedFile?>(null) }

    fun notify(text: String) {
        snackbar = text
        snackbarId++
    }

    // SharedPreferences are disk-backed. Load once, off-main.
    LaunchedEffect(Unit) {
        val (savedFavorites, savedSort) = withContext(Dispatchers.IO) {
            loadFavorites(context) to loadSortOrder(context)
        }
        favorites = savedFavorites
        sortOrder = savedSort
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

    val anyDialog = pendingDelete.isNotEmpty() || showCleanupConfirm ||
        pendingTrashDelete != null || pendingOpenFile != null || infoFile != null ||
        showMoreMenu || showSortMenu || showNewFolder || renameTarget != null || menuTarget != null

    // While a dialog is up, the page behind it refuses focus (so the D-pad
    // can't get lost back there); when it closes, focus returns to the list.
    val folderFocus = remember { FocusRequester() }
    val sftpFocus = remember { FocusRequester() }
    val permissionFocus = remember { FocusRequester() }
    val needsPermission = !hasBasic || !hasFull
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
                if (needsPermission) permissionFocus.requestFocus() else listFocusSignal++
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

    fun toggleSelected(file: File) {
        val path = file.absolutePath
        selected = if (path in selected) selected - path else selected + path
        if (selected.isEmpty()) selectMode = false
    }

    fun startSelection(file: File) {
        FirebaseEvents.track("feature_used", "feature_name" to "file_selection")
        selectMode = true
        selected = selected + file.absolutePath
    }

    /** Leaves search, type filters and the recycle bin: back to plain browsing. */
    fun clearBrowseModes() {
        query = ""
        filter = FileFilter.ALL
        showRecycleBin = false
    }

    fun openReceivedFolder() {
        scope.launch {
            withContext(Dispatchers.IO) { saveDir.mkdirs() }
            exitSelection()
            clearBrowseModes()
            state.open(saveDir)
            state.refresh()
        }
    }

    fun openStorageRoot() {
        exitSelection()
        clearBrowseModes()
        state.reset()
    }

    fun openUsb(location: StorageLocation) {
        exitSelection()
        clearBrowseModes()
        state.openLocation(location.root)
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
            showMoreMenu = false
            showSortMenu = false
            showNewFolder = false
            renameTarget = null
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
        showRecycleBin = false
        if (value.isBlank() && filter != FileFilter.ALL) state.returnToCurrentRoot()
    }

    fun updateFilter(value: FileFilter) {
        // Choosing the active type again turns it off, like a chip should.
        val next = if (filter == value) FileFilter.ALL else value
        filter = next
        showRecycleBin = false
        exitSelection()
        if (next != FileFilter.ALL && query.isBlank()) state.returnToCurrentRoot()
    }

    fun updateSort(value: SortOrder) {
        sortOrder = value
        LocalSendCore.backgroundScope.launch(Dispatchers.IO) { saveSortOrder(context, value) }
    }

    fun setFavorite(paths: Collection<String>, favorite: Boolean) {
        val updated = if (favorite) favorites + paths else favorites - paths.toSet()
        favorites = updated
        LocalSendCore.backgroundScope.launch(Dispatchers.IO) { saveFavorites(context, updated) }
    }

    fun openFileExternally(file: File) {
        openFileWithTv(context, file)?.let { notify(it) }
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
        exitSelection()
        query = ""
        filter = FileFilter.ALL
        showRecycleBin = true
        scope.launch {
            recycleBinEntries = withContext(Dispatchers.IO) { FileTrash.list(context) }
        }
    }

    fun openSftp(uploads: List<File> = emptyList()) {
        sftpUploads = uploads
        showSftp = true
    }

    fun restoreFromRecycleBin(entry: TrashedFile) {
        scope.launch {
            val restored = withContext(Dispatchers.IO) { FileTrash.restore(context, entry) }
            recycleBinEntries = withContext(Dispatchers.IO) { FileTrash.list(context) }
            if (restored) {
                MediaScannerConnection.scanFile(context, arrayOf(entry.originalPath), null, null)
                state.refresh()
                notify(context.getString(R.string.file_restored))
            } else notify(context.getString(R.string.error_storage))
        }
    }

    fun copyToClipboard(move: Boolean) {
        clipboard = selected.map(::File)
        clipboardMove = move
        exitSelection()
    }

    fun pasteClipboard() {
        if (pasteInProgress) return
        val sources = clipboard
        if (sources.isEmpty()) return
        val moving = clipboardMove
        val targetDirectory = state.currentDir
        if (sources.any { it.isDirectory && isSameOrAncestor(it, targetDirectory) }) {
            notify(context.getString(R.string.fm_paste_into_itself))
            return
        }
        pasteInProgress = true
        scope.launch {
            val succeeded = withContext(Dispatchers.IO) {
                sources.map { source -> pasteOne(source, targetDirectory, moving) }.all { it }
            }
            FirebaseEvents.track(
                "file_operation_completed",
                "operation" to if (moving) "move" else "copy",
                "success" to succeeded,
                "file_count" to sources.size,
            )
            if (moving && succeeded) {
                // Moved favourites keep pointing at nothing otherwise.
                val moved = sources.map { it.absolutePath }.filter { it in favorites }
                if (moved.isNotEmpty()) setFavorite(moved, favorite = false)
            }
            clipboard = emptyList()
            state.refresh()
            notify(
                context.getString(
                    when {
                        !succeeded -> R.string.error_storage
                        moving -> R.string.fm_pasted_move
                        else -> R.string.fm_pasted_copy
                    },
                ),
            )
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
            notify(context.getString(if (succeeded) R.string.files_moved_to_trash else R.string.error_storage))
        }
    }

    /** Validates a name; returns an error message, or null when it can be used. */
    fun nameError(name: String, directory: File, current: File? = null): String? {
        val trimmed = name.trim()
        if (!isValidFileName(trimmed)) return context.getString(R.string.fm_name_invalid)
        val target = File(directory, trimmed)
        if (target.exists() && target.absolutePath != current?.absolutePath) {
            return context.getString(R.string.fm_name_exists)
        }
        return null
    }

    fun createFolder(name: String) {
        val directory = state.currentDir
        showNewFolder = false
        scope.launch {
            val created = withContext(Dispatchers.IO) { File(directory, name.trim()).mkdir() }
            FirebaseEvents.track("file_operation_completed", "operation" to "new_folder", "success" to created, "file_count" to 1)
            state.refresh()
            notify(context.getString(if (created) R.string.fm_folder_created else R.string.error_storage))
        }
    }

    fun renameFile(file: File, name: String) {
        renameTarget = null
        val target = File(file.parentFile ?: return, name.trim())
        if (target.absolutePath == file.absolutePath) return
        scope.launch {
            val renamed = withContext(Dispatchers.IO) { file.renameTo(target) }
            FirebaseEvents.track("file_operation_completed", "operation" to "rename", "success" to renamed, "file_count" to 1)
            if (renamed && file.absolutePath in favorites) {
                val updated = favorites - file.absolutePath + target.absolutePath
                favorites = updated
                LocalSendCore.backgroundScope.launch(Dispatchers.IO) { saveFavorites(context, updated) }
            }
            if (renamed) MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath, target.absolutePath), null, null)
            exitSelection()
            state.refresh()
            notify(context.getString(if (renamed) R.string.fm_renamed else R.string.error_storage))
        }
    }

    /**
     * Everything that can be done with [files]. Shared by the bottom selection
     * bar and the "⋮" menu, so both always offer the same actions.
     */
    fun actionsFor(files: List<File>, includeOpen: Boolean = false): List<SelectionAction> {
        if (files.isEmpty()) return emptyList()
        val paths = files.map { it.absolutePath }
        val single = files.singleOrNull()
        val allFiles = files.all { it.isFile }
        val allFavorite = paths.all { it in favorites }
        fun finish() { if (selectMode) exitSelection() }
        return buildList {
            if (includeOpen && single != null) {
                add(SelectionAction(context.getString(R.string.fm_open)) {
                    if (single.isDirectory) state.open(single) else requestOpenFile(single)
                })
            }
            if (allFiles) {
                add(SelectionAction(context.getString(R.string.fm_send), primary = true) {
                    finish()
                    onSendFiles(files)
                })
                add(SelectionAction(context.getString(R.string.action_share)) {
                    finish()
                    shareFiles(context, files)
                })
            }
            add(SelectionAction(context.getString(R.string.action_copy)) {
                clipboard = files; clipboardMove = false; finish()
            })
            add(SelectionAction(context.getString(R.string.action_move)) {
                clipboard = files; clipboardMove = true; finish()
            })
            if (single != null) {
                add(SelectionAction(context.getString(R.string.fm_rename)) { renameTarget = single })
                add(SelectionAction(context.getString(R.string.action_details)) { infoFile = single })
            }
            add(SelectionAction(context.getString(if (allFavorite) R.string.fm_unfavorite else R.string.fm_favorite)) {
                setFavorite(paths, favorite = !allFavorite)
                finish()
            })
            if (includeOpen && !selectMode) {
                add(SelectionAction(context.getString(R.string.action_select)) { startSelection(files.first()) })
            }
            if (allFiles) {
                add(SelectionAction(context.getString(R.string.sftp_upload_action)) { openSftp(files) })
            }
            add(SelectionAction(context.getString(R.string.delete_file), danger = true) {
                pendingDelete = files
            })
        }
    }

    // Back is layered: close the selection, then the recycle bin, then a
    // search or filter, then walk up the tree; only then leave the screen.
    val browsing = query.isNotBlank() || filter != FileFilter.ALL
    BackHandler(
        enabled = previewFile == null && !showSftp &&
            (showRecycleBin || selectMode || browsing || searchOpen || state.canGoUp),
    ) {
        when {
            selectMode -> exitSelection()
            showRecycleBin -> showRecycleBin = false
            searchOpen -> {
                searchOpen = false
                query = ""
            }
            browsing -> {
                query = ""
                filter = FileFilter.ALL
            }
            else -> state.up()
        }
    }

    // What the sidebar / chips highlight as "where am I".
    val currentPath = state.currentDir.absolutePath
    val activePlace: String = when {
        showRecycleBin -> PLACE_TRASH
        filter == FileFilter.FAVORITES -> PLACE_FAVORITES
        filter != FileFilter.ALL -> "type:" + filter.name
        currentPath == saveDir.absolutePath ||
            currentPath.startsWith(saveDir.absolutePath + File.separator) -> PLACE_RECEIVED
        else -> usbLocations.firstOrNull {
            currentPath == it.root.absolutePath || currentPath.startsWith(it.root.absolutePath + File.separator)
        }?.let { "usb:" + it.root.absolutePath } ?: PLACE_STORAGE
    }

    val selectedFiles = selected.map(::File)
    val allSelectedAreFiles = selectedFiles.isNotEmpty() && selectedFiles.all { it.isFile }

    Box(modifier = Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalControlsFocusable provides (!anyDialog && previewFile == null && !showSftp)) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wide = maxWidth >= 720.dp
                ScreenScaffold(
                    title = if (selectMode) {
                        stringResource(R.string.fm_selected, selected.size)
                    } else {
                        stringResource(R.string.file_manager_title)
                    },
                    onBack = { if (selectMode) exitSelection() else onBack() },
                    actions = {
                        if (selectMode) {
                            TvButton(
                                label = stringResource(R.string.fm_select_all),
                                compact = !wide,
                                onClick = {
                                    selected = selected + visibleEntries.map { it.absolutePath }
                                },
                            )
                            TvButton(
                                label = stringResource(R.string.cancel),
                                compact = !wide,
                                onClick = ::exitSelection,
                            )
                        } else {
                            if (wide) {
                                TvButton(
                                    label = stringResource(R.string.fm_sort_label, stringResource(sortOrder.labelResource())),
                                    onClick = { showSortMenu = true },
                                )
                                if (!showRecycleBin && !browsing) {
                                    TvButton(
                                        label = stringResource(R.string.fm_new_folder),
                                        onClick = { showNewFolder = true },
                                    )
                                }
                            }
                            if (!showRecycleBin && !searchOpen) {
                                TvButton(
                                    label = stringResource(R.string.fm_search),
                                    compact = !wide,
                                    onClick = {
                                        exitSelection()
                                        showRecycleBin = false
                                        searchOpen = true
                                    },
                                )
                            }
                            if (!showRecycleBin) {
                                TvButton(
                                    label = stringResource(R.string.action_select),
                                    compact = !wide,
                                    onClick = { selectMode = true },
                                )
                            }
                            if (!wide) {
                                TvButton(
                                    label = "⋯",
                                    compact = true,
                                    containerColor = colors.card,
                                    contentColor = colors.textPrimary,
                                    onClick = { showMoreMenu = true },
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
                            Spacer(Modifier.height(12.dp))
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
                            Spacer(Modifier.height(12.dp))
                        }

                        // Places + types, shared by the sidebar and the chip row.
                        val places = buildList {
                            add(NavEntry(PLACE_RECEIVED, receivedLabel, AppIconKind.RECEIVE, onClick = ::openReceivedFolder))
                            if (root.absolutePath != saveDir.absolutePath) {
                                add(NavEntry(PLACE_STORAGE, stringResource(R.string.file_manager_storage), AppIconKind.FOLDER, onClick = ::openStorageRoot))
                            }
                            usbLocations.forEach { location ->
                                add(NavEntry("usb:" + location.root.absolutePath, location.label, AppIconKind.FOLDER) { openUsb(location) })
                            }
                            add(NavEntry(PLACE_FAVORITES, stringResource(R.string.file_filter_favorites), null, star = true) {
                                updateFilter(FileFilter.FAVORITES)
                            })
                        }
                        val types = listOf(
                            NavEntry("type:" + FileFilter.IMAGES.name, stringResource(R.string.category_image), AppIconKind.IMAGE) { updateFilter(FileFilter.IMAGES) },
                            NavEntry("type:" + FileFilter.VIDEOS.name, stringResource(R.string.category_video), AppIconKind.VIDEO) { updateFilter(FileFilter.VIDEOS) },
                            NavEntry("type:" + FileFilter.MUSIC.name, stringResource(R.string.category_audio), AppIconKind.MUSIC) { updateFilter(FileFilter.MUSIC) },
                            NavEntry("type:" + FileFilter.DOCUMENTS.name, stringResource(R.string.category_document), AppIconKind.FILE) { updateFilter(FileFilter.DOCUMENTS) },
                        )

                        val mainPane: @Composable (Modifier) -> Unit = { paneModifier ->
                            Column(modifier = paneModifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (searchOpen) Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val searchFocus = remember { FocusRequester() }
                                    LaunchedEffect(Unit) {
                                        delay(80)
                                        runCatching { searchFocus.requestFocus() }
                                    }
                                    BasicSearchField(
                                        value = query,
                                        onValueChange = ::updateQuery,
                                        onClear = { updateQuery("") },
                                        onSearch = {
                                            // Done typing: drop the keyboard and land on the results.
                                            keyboardController?.hide()
                                            listFocusSignal++
                                        },
                                        modifier = Modifier.weight(1f).focusRequester(searchFocus),
                                    )
                                    TvButton(
                                        label = stringResource(R.string.fm_close),
                                        compact = true,
                                        onClick = {
                                            searchOpen = false
                                            updateQuery("")
                                        },
                                    )
                                    if (query.isNotBlank()) {
                                        TvButton(
                                            label = stringResource(if (searchFromRoot) R.string.fm_everywhere else R.string.fm_this_folder),
                                            compact = true,
                                            containerColor = colors.card,
                                            contentColor = colors.textPrimary,
                                            onClick = { searchFromRoot = !searchFromRoot },
                                        )
                                    }
                                }

                                if (!wide) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            // Room for the focus ring inside the scroll viewport.
                                            .padding(vertical = 4.dp, horizontal = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        places.forEachIndexed { index, entry ->
                                            NavChip(
                                                entry = entry,
                                                active = activePlace == entry.id,
                                                modifier = if (index == 0) Modifier.focusRequester(folderFocus) else Modifier,
                                            )
                                        }
                                        Box(Modifier.width(1.dp).height(24.dp).background(colors.divider))
                                        types.forEach { entry ->
                                            NavChip(entry = entry, active = activePlace == entry.id)
                                        }
                                    }
                                }

                                if (browsing && !showRecycleBin) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = pluralStringResource(R.plurals.fm_results, searchResultCount, searchResultCount),
                                            modifier = Modifier.weight(1f),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textSecondary,
                                        )
                                        TvButton(
                                            label = stringResource(R.string.file_search_clear),
                                            compact = true,
                                            onClick = {
                                                query = ""
                                                filter = FileFilter.ALL
                                                searchOpen = false
                                            },
                                        )
                                    }
                                }

                                if (clipboard.isNotEmpty() && !showRecycleBin) {
                                    ClipboardBar(
                                        count = clipboard.size,
                                        moving = clipboardMove,
                                        busy = pasteInProgress,
                                        canPaste = !browsing,
                                        onPaste = ::pasteClipboard,
                                        onCancel = { clipboard = emptyList() },
                                    )
                                }

                                if (selectMode && selected.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.fm_select_hint),
                                        modifier = Modifier.padding(horizontal = 4.dp),
                                        fontSize = 13.sp,
                                        color = colors.textMuted,
                                    )
                                }

                                Surface(
                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = SurfaceDefaults.colors(containerColor = colors.card.copy(alpha = 0.55f)),
                                ) {
                                    if (showRecycleBin) {
                                        RecycleBinView(
                                            entries = recycleBinEntries,
                                            onRestore = ::restoreFromRecycleBin,
                                            onDeletePermanently = { pendingTrashDelete = it },
                                        )
                                    } else {
                                        FileBrowser(
                                            state = state,
                                            emptyText = stringResource(R.string.folder_empty),
                                            modifier = Modifier.fillMaxSize().padding(vertical = 6.dp),
                                            labels = crumbLabels,
                                            allowMultiSelect = selectMode,
                                            selectFolders = true,
                                            selectedPaths = selected,
                                            autoFocus = !needsPermission,
                                            onToggleSelect = ::toggleSelected,
                                            onOpenFile = ::requestOpenFile,
                                            onLongPress = { file ->
                                                if (selectMode) toggleSelected(file) else startSelection(file)
                                            },
                                            query = query,
                                            searchFromRoot = searchFromRoot,
                                            filter = filter,
                                            sortOrder = sortOrder,
                                            favoritePaths = favorites,
                                            onResultsChanged = { searchResultCount = it },
                                            onVisibleEntriesChanged = { visibleEntries = it },
                                            onItemMenu = { file ->
                                                // In a selection, "⋮" on a selected row acts on the
                                                // whole selection; otherwise just on that row.
                                                menuTarget = if (selectMode && file.absolutePath in selected) {
                                                    selectedFiles
                                                } else {
                                                    listOf(file)
                                                }
                                            },
                                            restoreFocusSignal = listFocusSignal,
                                        )
                                    }
                                }

                                if (selectMode && selected.isNotEmpty()) {
                                    SelectionBar(actions = actionsFor(selectedFiles))
                                }
                            }
                        }

                        if (wide) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.spacedBy(18.dp),
                            ) {
                                Sidebar(
                                    modifier = Modifier.width(232.dp).fillMaxSize(),
                                    places = places,
                                    types = types,
                                    activePlace = activePlace,
                                    firstFocus = folderFocus,
                                    sftpFocus = sftpFocus,
                                    onSftp = { exitSelection(); openSftp() },
                                    onRecycleBin = ::openRecycleBin,
                                    recycleActive = showRecycleBin,
                                    onCleanup = { showCleanupConfirm = true },
                                )
                                mainPane(Modifier.weight(1f).fillMaxSize())
                            }
                        } else {
                            mainPane(Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }

        // Short, non-blocking confirmations.
        Snackbar(
            message = snackbar,
            id = snackbarId,
            onDismiss = { snackbar = null },
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        // Dialogs live outside the scaffold so the scrim covers the whole
        // screen, header included.
        if (pendingDelete.isNotEmpty()) {
            DialogOverlay(
                title = stringResource(R.string.fm_items_selected_delete_title),
                message = stringResource(R.string.fm_items_selected_delete, pendingDelete.size),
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
                        notify(context.getString(R.string.clean_storage_result, removed))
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
                        if (!deleted) notify(context.getString(R.string.error_storage))
                    }
                },
            )
        }

        if (showNewFolder) {
            val directory = state.currentDir
            TextInputDialog(
                title = stringResource(R.string.fm_new_folder),
                label = stringResource(R.string.fm_folder_name),
                initialValue = "",
                confirmLabel = stringResource(R.string.fm_create),
                validate = { nameError(it, directory) },
                onConfirm = ::createFolder,
                onDismiss = { showNewFolder = false },
            )
        }

        renameTarget?.let { file ->
            TextInputDialog(
                title = stringResource(R.string.fm_rename),
                label = stringResource(R.string.fm_new_name),
                initialValue = file.name,
                confirmLabel = stringResource(R.string.fm_save),
                validate = { nameError(it, file.parentFile ?: file, current = file) },
                onConfirm = { renameFile(file, it) },
                onDismiss = { renameTarget = null },
            )
        }

        menuTarget?.let { files ->
            val single = files.singleOrNull()
            ChoiceMenu(
                title = single?.name ?: stringResource(R.string.fm_selected, files.size),
                options = actionsFor(files, includeOpen = true).map { action ->
                    MenuOption(action.label, danger = action.danger, onClick = action.onClick)
                },
                onDismiss = { menuTarget = null },
            )
        }

        if (showSortMenu) {
            ChoiceMenu(
                title = stringResource(R.string.fm_sort_title),
                options = SortOrder.entries.map { order ->
                    MenuOption(stringResource(order.labelResource()), checked = order == sortOrder) {
                        updateSort(order)
                    }
                },
                onDismiss = { showSortMenu = false },
            )
        }

        if (showMoreMenu) {
            val sortLabel = stringResource(R.string.fm_sort_label, stringResource(sortOrder.labelResource()))
            ChoiceMenu(
                title = stringResource(R.string.fm_more),
                options = buildList {
                    if (!showRecycleBin && !browsing) {
                        add(MenuOption(stringResource(R.string.fm_new_folder)) { showNewFolder = true })
                    }
                    add(MenuOption(sortLabel) { showSortMenu = true })
                    add(MenuOption(stringResource(R.string.sftp_action)) { exitSelection(); openSftp() })
                    add(MenuOption(stringResource(R.string.action_recycle_bin)) { openRecycleBin() })
                    add(MenuOption(stringResource(R.string.action_clean_storage)) { showCleanupConfirm = true })
                },
                onDismiss = { showMoreMenu = false },
            )
        }

        if (showSftp) {
            CompositionLocalProvider(LocalControlsFocusable provides (previewFile == null)) {
                SftpScreen(
                    uploadFiles = sftpUploads,
                    onClose = {
                        showSftp = false
                        sftpUploads = emptyList()
                        exitSelection()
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
                    listFocusSignal++
                }
                val openExternally: () -> Unit = {
                    previewFile = null
                    openFileExternally(file)
                    listFocusSignal++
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

private const val PLACE_RECEIVED = "received"
private const val PLACE_STORAGE = "storage"
private const val PLACE_FAVORITES = "favorites"
private const val PLACE_TRASH = "trash"

/** One destination in the sidebar / chip row. */
private class NavEntry(
    val id: String,
    val label: String,
    val icon: AppIconKind?,
    val star: Boolean = false,
    val onClick: () -> Unit,
)

private class SelectionAction(
    val label: String,
    val primary: Boolean = false,
    val danger: Boolean = false,
    val onClick: () -> Unit,
)

private class MenuOption(
    val label: String,
    val checked: Boolean = false,
    val danger: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
private fun Sidebar(
    places: List<NavEntry>,
    types: List<NavEntry>,
    activePlace: String,
    firstFocus: FocusRequester,
    sftpFocus: FocusRequester,
    onSftp: () -> Unit,
    onRecycleBin: () -> Unit,
    recycleActive: Boolean,
    onCleanup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    Column(
        modifier = modifier
            .background(colors.card.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SidebarHeading(stringResource(R.string.fm_places))
        places.forEachIndexed { index, entry ->
            NavRow(
                entry = entry,
                active = activePlace == entry.id,
                modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
            )
        }
        Spacer(Modifier.height(10.dp))
        SidebarHeading(stringResource(R.string.fm_library))
        types.forEach { entry -> NavRow(entry = entry, active = activePlace == entry.id) }
        Spacer(Modifier.height(10.dp))
        SidebarHeading(stringResource(R.string.fm_tools))
        NavRow(
            entry = NavEntry("sftp", stringResource(R.string.sftp_action), AppIconKind.LINK, onClick = onSftp),
            active = false,
            modifier = Modifier.focusRequester(sftpFocus),
        )
        NavRow(
            entry = NavEntry(PLACE_TRASH, stringResource(R.string.action_recycle_bin), AppIconKind.FILE, onClick = onRecycleBin),
            active = recycleActive,
        )
        NavRow(
            entry = NavEntry("cleanup", stringResource(R.string.action_clean_storage), AppIconKind.SLIDERS, onClick = onCleanup),
            active = false,
        )
    }
}

@Composable
private fun SidebarHeading(text: String) {
    Text(
        text = text.uppercase(),
        modifier = Modifier.padding(start = 10.dp, top = 4.dp, bottom = 4.dp),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        color = AppTheme.colors.textMuted,
    )
}

/** Sidebar destination: icon + label, accent-tinted when it is where you are. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun NavRow(entry: NavEntry, active: Boolean, modifier: Modifier = Modifier) {
    NavSurface(
        onClick = entry.onClick,
        active = active,
        shape = RoundedCornerShape(10.dp),
        fill = true,
        modifier = modifier.fillMaxWidth(),
    ) { content ->
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NavIcon(entry = entry, tint = content, size = 20.dp)
            Text(
                text = entry.label,
                fontSize = 15.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Phone chip: the same destinations as the sidebar, in one scrollable row. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun NavChip(entry: NavEntry, active: Boolean, modifier: Modifier = Modifier) {
    NavSurface(
        onClick = entry.onClick,
        active = active,
        shape = RoundedCornerShape(50),
        outlined = true,
        modifier = modifier,
    ) { content ->
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            NavIcon(entry = entry, tint = content, size = 16.dp)
            Text(
                text = entry.label,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = content,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun NavIcon(entry: NavEntry, tint: Color, size: androidx.compose.ui.unit.Dp) {
    when {
        entry.star -> FavoriteStar(filled = true, tint = if (tint == AppTheme.colors.onAccent) tint else AppTheme.colors.warning, size = size)
        entry.icon != null -> AppIcon(kind = entry.icon, tint = tint, size = size)
    }
}

/** Focusable, tappable surface shared by nav rows and chips. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun NavSurface(
    onClick: () -> Unit,
    active: Boolean,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
    outlined: Boolean = false,
    fill: Boolean = false,
    content: @Composable (contentColor: Color) -> Unit,
) {
    val colors = AppTheme.colors
    val gate = LocalControlsFocusable.current
    var focused by remember { mutableStateOf(false) }
    val clickSound = rememberClickSound()
    val scale = rememberFocusScale(focused)
    val container = when {
        focused -> colors.accent
        active -> colors.accent.copy(alpha = 0.18f)
        else -> Color.Transparent
    }
    val contentColor = when {
        focused -> colors.onAccent
        active -> colors.textPrimary
        else -> colors.textSecondary
    }
    val activate = {
        clickSound()
        onClick()
    }
    TvFocusFrame(
        focused = focused,
        cornerRadius = 10.dp,
        ringColor = colors.focusRing,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
    ) {
        Surface(
            onClick = activate,
            modifier = Modifier
                .then(if (fill) Modifier.fillMaxWidth() else Modifier)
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
                    border = BorderStroke(
                        1.dp,
                        if (outlined && !active && !focused) colors.cardBorder else Color.Transparent,
                    ),
                    shape = shape,
                ),
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.97f),
        ) {
            content(contentColor)
        }
    }
}

/** "3 items to move · Paste here · Cancel" while something is on the clipboard. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ClipboardBar(
    count: Int,
    moving: Boolean,
    busy: Boolean,
    canPaste: Boolean,
    onPaste: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = AppTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.accent.copy(alpha = 0.14f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = pluralStringResource(
                        if (moving) R.plurals.fm_clipboard_move else R.plurals.fm_clipboard_copy,
                        count,
                        count,
                    ),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.fm_clipboard_hint),
                    fontSize = 12.sp,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TvButton(label = stringResource(R.string.cancel), compact = true, onClick = onCancel)
            TvButton(
                label = stringResource(if (busy) R.string.file_operation_running else R.string.action_paste),
                compact = true,
                primary = canPaste && !busy,
                focusable = canPaste && !busy,
                onClick = onPaste,
            )
        }
    }
}

/** Contextual actions for the current selection; scrolls sideways if needed. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun SelectionBar(actions: List<SelectionAction>) {
    val colors = AppTheme.colors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = SurfaceDefaults.colors(containerColor = colors.card),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            actions.forEach { action ->
                TvButton(
                    label = action.label,
                    compact = true,
                    primary = action.primary,
                    containerColor = when {
                        action.danger -> colors.error
                        action.primary -> Color.Unspecified
                        else -> colors.surface
                    },
                    contentColor = when {
                        action.danger -> Color.White
                        action.primary -> Color.Unspecified
                        else -> colors.textPrimary
                    },
                    onClick = action.onClick,
                )
            }
        }
    }
}

/** A transient message at the bottom of the screen. Never takes focus. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun Snackbar(
    message: String?,
    id: Int,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(id) {
        if (message != null) {
            delay(3_500)
            onDismiss()
        }
    }
    val alpha by animateFloatAsState(if (message != null) 1f else 0f, label = "snackbar")
    var lastMessage by remember { mutableStateOf("") }
    if (message != null) lastMessage = message
    if (alpha <= 0.01f) return
    Box(
        modifier = modifier
            .padding(start = 16.dp, end = 16.dp, bottom = 28.dp)
            .graphicsLayer { this.alpha = alpha },
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            colors = SurfaceDefaults.colors(containerColor = Color(0xFF2B2D31)),
        ) {
            Text(
                text = lastMessage,
                modifier = Modifier.widthIn(max = 520.dp).padding(horizontal = 18.dp, vertical = 12.dp),
                fontSize = 14.sp,
                color = Color.White,
            )
        }
    }
}

/** A small list of choices in a popup (sort order, the phone "More" menu). */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ChoiceMenu(
    title: String,
    options: List<MenuOption>,
    onDismiss: () -> Unit,
) {
    val colors = AppTheme.colors
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { firstFocus.requestFocus() }
    }
    BackHandler(onBack = onDismiss)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .consumeTaps { onDismiss() }
            .background(Color.Black.copy(alpha = 0.6f)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.consumeTaps().widthIn(max = 380.dp).fillMaxWidth(0.9f),
            shape = RoundedCornerShape(16.dp),
            colors = SurfaceDefaults.colors(containerColor = colors.card),
        ) {
            Column(
                modifier = Modifier
                    .heightIn(max = 560.dp)
                    // Long menus scroll; focus moving down scrolls them too.
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 18.dp, horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                options.forEachIndexed { index, option ->
                    TvButton(
                        label = (if (option.checked) "✓  " else "") + option.label,
                        modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
                        fillWidth = true,
                        containerColor = if (option.checked) colors.accent.copy(alpha = 0.18f) else Color.Unspecified,
                        contentColor = if (option.danger) colors.error else colors.textPrimary,
                        onClick = {
                            onDismiss()
                            option.onClick()
                        },
                    )
                }
            }
        }
    }
}

/** Name entry for New folder and Rename, with inline validation. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TextInputDialog(
    title: String,
    label: String,
    initialValue: String,
    confirmLabel: String,
    validate: (String) -> String?,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AppTheme.colors
    // Select the base name (not the extension) so typing replaces just that.
    val baseEnd = initialValue.lastIndexOf('.').takeIf { it > 0 } ?: initialValue.length
    var value by remember {
        mutableStateOf(TextFieldValue(initialValue, selection = androidx.compose.ui.text.TextRange(0, baseEnd)))
    }
    var error by remember { mutableStateOf<String?>(null) }
    var focused by remember { mutableStateOf(false) }
    val fieldFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { fieldFocus.requestFocus() }
    }
    fun submit() {
        val problem = validate(value.text)
        if (problem != null) error = problem else onConfirm(value.text.trim())
    }
    BackHandler(onBack = onDismiss)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .consumeTaps { onDismiss() }
            .background(Color.Black.copy(alpha = 0.7f)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.consumeTaps().widthIn(max = 480.dp).fillMaxWidth(0.92f),
            shape = RoundedCornerShape(16.dp),
            colors = SurfaceDefaults.colors(containerColor = colors.card),
        ) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                Text(label, fontSize = 13.sp, color = colors.textSecondary)
                BasicTextField(
                    value = value,
                    onValueChange = {
                        value = it
                        error = null
                    },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = colors.textPrimary, fontSize = 17.sp),
                    cursorBrush = SolidColor(colors.accent),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                    ),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { submit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(fieldFocus)
                        .background(colors.surface, RoundedCornerShape(10.dp))
                        .border(
                            width = if (focused) 2.dp else 1.dp,
                            color = when {
                                error != null -> colors.error
                                focused -> colors.accent
                                else -> colors.textMuted.copy(alpha = 0.35f)
                            },
                            shape = RoundedCornerShape(10.dp),
                        )
                        .onFocusChanged { focused = it.isFocused }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                )
                error?.let { Text(it, fontSize = 13.sp, color = colors.error) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                ) {
                    TvButton(label = stringResource(R.string.cancel), onClick = onDismiss)
                    TvButton(label = confirmLabel, primary = true, onClick = ::submit)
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
private fun BasicSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    onClear: () -> Unit = { onValueChange("") },
    onSearch: () -> Unit = {},
) {
    val colors = AppTheme.colors
    val controlsFocusable = LocalControlsFocusable.current
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(color = colors.textPrimary, fontSize = 16.sp),
        cursorBrush = SolidColor(colors.accent),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            imeAction = androidx.compose.ui.text.input.ImeAction.Search,
        ),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(
            onSearch = { onSearch() },
            onDone = { onSearch() },
        ),
        modifier = modifier
            .background(colors.surface, RoundedCornerShape(50))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) colors.accent else colors.textMuted.copy(alpha = 0.3f),
                shape = RoundedCornerShape(50),
            )
            // The text field is not a TvButton, so it needs the same dialog
            // focus gate or the D-pad can wander behind an open popup.
            .focusProperties { canFocus = controlsFocusable }
            .onFocusChanged { focused = it.isFocused }
            .padding(start = 16.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
        decorationBox = { inner ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("\u2315", fontSize = 18.sp, color = colors.textMuted)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(
                            stringResource(R.string.file_search_hint),
                            color = colors.textMuted,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
                if (value.isNotEmpty()) {
                    // Touch shortcut; remote users clear with the "Clear" button or Back.
                    Text(
                        text = "\u2715",
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .consumeTaps { onClear() }
                            .padding(horizontal = 6.dp),
                        fontSize = 15.sp,
                        color = colors.textMuted,
                    )
                }
            }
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

private fun SortOrder.labelResource(): Int = when (this) {
    SortOrder.NAME -> R.string.fm_sort_name
    SortOrder.DATE -> R.string.fm_sort_date
    SortOrder.SIZE -> R.string.fm_sort_size
}

private fun loadSortOrder(context: Context): SortOrder {
    val stored = context.getSharedPreferences("localsend_prefs", Context.MODE_PRIVATE)
        .getString("file_sort_order", null)
    return SortOrder.entries.firstOrNull { it.name == stored } ?: SortOrder.NAME
}

private fun saveSortOrder(context: Context, order: SortOrder) {
    context.getSharedPreferences("localsend_prefs", Context.MODE_PRIVATE)
        .edit().putString("file_sort_order", order.name).apply()
}

/** Rejects empty names, "." / "..", path separators and characters FAT/exFAT refuse. */
private fun isValidFileName(name: String): Boolean {
    if (name.isBlank() || name == "." || name == ".." || name.length > 255) return false
    return name.none { it in "/\\:*?\"<>|" || it.code < 32 }
}

/** True when [candidate] is [folder] itself or somewhere inside it. */
private fun isSameOrAncestor(folder: File, candidate: File): Boolean {
    val base = runCatching { folder.canonicalPath }.getOrDefault(folder.absolutePath)
    val target = runCatching { candidate.canonicalPath }.getOrDefault(candidate.absolutePath)
    return target == base || target.startsWith(base + File.separator)
}

/** "photo.jpg" -> "photo (1).jpg", "photo (2).jpg", ... until the name is free. */
private fun uniqueTarget(directory: File, name: String): File {
    var candidate = File(directory, name)
    if (!candidate.exists()) return candidate
    val dot = name.lastIndexOf('.').takeIf { it > 0 }
    val base = if (dot != null) name.substring(0, dot) else name
    val ext = if (dot != null) name.substring(dot) else ""
    var index = 1
    while (candidate.exists() && index < 10_000) {
        candidate = File(directory, "$base ($index)$ext")
        index++
    }
    return candidate
}

/**
 * Copies or moves one item into [targetDirectory] without ever overwriting:
 * a clash gets a numbered name. Moves fall back to copy + delete when a plain
 * rename can't cross storage volumes (e.g. internal -> USB).
 */
private fun pasteOne(source: File, targetDirectory: File, moving: Boolean): Boolean = try {
    if (moving && source.parentFile?.absolutePath == targetDirectory.absolutePath) {
        true // Already here.
    } else {
        val target = uniqueTarget(targetDirectory, source.name)
        if (moving) {
            source.renameTo(target) || (source.copyRecursively(target, overwrite = false) && source.deleteRecursively())
        } else {
            source.copyRecursively(target, overwrite = false)
        }
    }
} catch (error: Exception) {
    FirebaseDiagnostics.recordException(error)
    false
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
