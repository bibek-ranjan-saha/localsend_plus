package com.crazylabs.localsendplus.ui.files

import android.media.audiofx.LoudnessEnhancer
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.webkit.MimeTypeMap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.core.FirebaseEvents
import com.crazylabs.localsendplus.core.FirebaseDiagnostics
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.components.ScreenScaffold
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File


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
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun FileManagerScreen(
    onBack: () -> Unit,
    startInReceived: Boolean = false,
) {
    val context = LocalContext.current
    val colors = AppTheme.colors

    LaunchedEffect(Unit) {
        FirebaseEvents.track("file_manager_opened", "received_folder" to startInReceived)
    }

    val saveDir = remember { LocalSendCore.settings.saveDirectory.apply { mkdirs() } }

    // Storage permission state. Re-checked every time the screen comes back to
    // the foreground (grants can happen in system settings, so we only learn
    // about them on return) and after the runtime dialog closes.
    var hasBasic by remember { mutableStateOf(StorageAccess.hasBasicAccess(context)) }
    var hasFull by remember { mutableStateOf(StorageAccess.hasFullAccess(context)) }
    var permanentlyDenied by remember { mutableStateOf(false) }
    fun refreshAccess() {
        hasBasic = StorageAccess.hasBasicAccess(context)
        hasFull = StorageAccess.hasFullAccess(context)
    }

    LaunchedEffect(hasBasic, hasFull) {
        FirebaseEvents.track("storage_access_state", "basic" to hasBasic, "full" to hasFull)
    }

    val activity = context as? androidx.activity.ComponentActivity
    DisposableEffect(activity) {
        if (activity == null) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshAccess()
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer) }
    }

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
        if (hasFull && external != null && external.canRead() && !external.listFiles().isNullOrEmpty()) {
            external
        } else {
            saveDir
        }
    }
    val rootLabel = if (root.absolutePath == saveDir.absolutePath) {
        stringResource(R.string.breadcrumb_received)
    } else {
        stringResource(R.string.breadcrumb_root)
    }
    val receivedLabel = stringResource(R.string.breadcrumb_received)
    val crumbLabels = mapOf(
        root.absolutePath to rootLabel,
        saveDir.absolutePath to receivedLabel,
    )

    val state = rememberFileBrowserState(root)
    var selectMode by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var pendingDelete by remember { mutableStateOf<List<File>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var searchResultCount by remember { mutableStateOf(0) }
    var filter by remember { mutableStateOf(FileFilter.ALL) }
    var favorites by remember { mutableStateOf(loadFavorites(context)) }
    var previewFile by remember { mutableStateOf<File?>(null) }
    var videoPlayerFile by remember { mutableStateOf<File?>(null) }
    var clipboard by remember { mutableStateOf<List<File>>(emptyList()) }
    var clipboardMove by remember { mutableStateOf(false) }
    var showCleanupConfirm by remember { mutableStateOf(false) }

    val anyDialog = message != null || pendingDelete.isNotEmpty() || showCleanupConfirm

    // While a dialog is up, the page behind it refuses focus (so the D-pad
    // can't get lost back there); when it closes, focus returns to the folder
    // row instead of vanishing.
    val folderFocus = remember { FocusRequester() }
    var dialogWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(anyDialog) {
        if (anyDialog) dialogWasOpen = true
        else if (dialogWasOpen) runCatching { folderFocus.requestFocus() }
    }

    // Deep links (home "Received files" tile, notifications) land straight in
    // the receive folder instead of the storage root.
    LaunchedEffect(startInReceived) {
        if (startInReceived) state.open(saveDir)
    }

    fun exitSelection() {
        selectMode = false
        selected = emptySet()
    }

    fun pasteClipboard() {
        val moving = clipboardMove
        val succeeded = clipboard.map { source ->
            try {
                val target = File(state.currentDir, source.name)
                if (moving) source.renameTo(target).also { if (!it) error("Move failed") }
                else {
                    source.copyRecursively(target, overwrite = true)
                    true
                }
            } catch (error: Exception) {
                FirebaseDiagnostics.recordException(error)
                false
            }
        }.all { it }
        FirebaseEvents.track("file_operation_completed", "operation" to if (moving) "move" else "copy", "success" to succeeded, "file_count" to clipboard.size)
        clipboard = emptyList()
        state.refresh()
        message = context.getString(if (succeeded) R.string.files_pasted else R.string.error_storage)
    }

    fun deletePendingFiles() {
        val count = pendingDelete.size
        val succeeded = pendingDelete.map { file ->
            try {
                if (file.isDirectory) file.deleteRecursively() else file.delete()
            } catch (error: Exception) {
                FirebaseDiagnostics.recordException(error)
                false
            }
        }.all { it }
        FirebaseEvents.track("file_operation_completed", "operation" to "delete", "success" to succeeded, "file_count" to count)
        pendingDelete = emptyList()
        exitSelection()
        state.refresh()
        if (!succeeded) message = context.getString(R.string.error_storage)
    }

    // Back is layered: first leave selection mode, then walk up the tree, and
    // only when both are exhausted does the system pop the screen.
    BackHandler(enabled = selectMode || state.canGoUp) {
        when {
            selectMode -> exitSelection()
            else -> state.up()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalControlsFocusable provides (!anyDialog && previewFile == null && videoPlayerFile == null)) {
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
                            BasicSearchField(value = query, onValueChange = { query = it }, modifier = Modifier.weight(1f))
                            if (query.isNotBlank()) {
                                TvButton(label = stringResource(R.string.file_search_clear), compact = true,
                                    onClick = { query = "" })
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            fileFilters().forEach { (kind, label) ->
                                TvButton(label = label, compact = true,
                                    containerColor = if (filter == kind) colors.accent else colors.surface,
                                    contentColor = if (filter == kind) colors.onAccent else colors.textSecondary,
                                    onClick = { filter = kind })
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            TvButton(label = stringResource(R.string.file_manager_received),
                                modifier = Modifier.focusRequester(folderFocus), compact = true,
                                onClick = { exitSelection(); state.open(saveDir) })
                            if (root.absolutePath != saveDir.absolutePath) TvButton(
                                label = stringResource(R.string.file_manager_storage), compact = true,
                                onClick = { exitSelection(); state.reset() })
                            TvButton(label = stringResource(R.string.action_clean_storage), compact = true,
                                onClick = { showCleanupConfirm = true })
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = if (query.isNotBlank()) stringResource(R.string.file_search_results_count, query, searchResultCount)
                                else stringResource(R.string.file_filter_active, stringResource(filter.labelResource())),
                                modifier = Modifier.weight(1f), fontSize = 14.sp, color = colors.textSecondary,
                            )
                            if (selectMode && selected.isNotEmpty()) {
                                TvButton(label = stringResource(R.string.action_copy), compact = true, onClick = {
                                    clipboard = selected.map(::File); clipboardMove = false; exitSelection(); message = context.getString(R.string.files_copied)
                                })
                                TvButton(label = stringResource(R.string.action_move), compact = true, onClick = {
                                    clipboard = selected.map(::File); clipboardMove = true; exitSelection(); message = context.getString(R.string.files_ready_to_move)
                                })
                                TvButton(label = stringResource(R.string.action_share), compact = true, onClick = {
                                    shareFiles(context, selected.map(::File)); exitSelection()
                                })
                                TvButton(label = stringResource(R.string.delete_file), compact = true, containerColor = colors.error,
                                    onClick = { pendingDelete = selected.map(::File) })
                            }
                        }
                        if (clipboard.isNotEmpty()) TvButton(label = stringResource(R.string.action_paste), fillWidth = true, onClick = ::pasteClipboard)
                        Surface(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = SurfaceDefaults.colors(containerColor = colors.card),
                        ) {
                            FileBrowser(
                                state = state, emptyText = stringResource(R.string.folder_empty),
                                modifier = Modifier.fillMaxSize().padding(12.dp), labels = crumbLabels,
                                allowMultiSelect = selectMode, selectedPaths = selected,
                                onToggleSelect = { file ->
                                    FirebaseEvents.track("feature_used", "feature_name" to "file_selection")
                                    selected = if (file.absolutePath in selected) selected - file.absolutePath else selected + file.absolutePath
                                },
                                onOpenFile = { file ->
                                    FirebaseEvents.track("feature_used", "feature_name" to "file_open")
                                    when {
                                        isImageFile(file) -> previewFile = file
                                        isVideoFile(file) -> videoPlayerFile = file
                                        else -> openFileWithTv(context, file)?.let { message = it }
                                    }
                                },
                                query = query, filter = filter, favoritePaths = favorites,
                                onResultsChanged = { searchResultCount = it },
                                onToggleFavorite = { file ->
                                    favorites = if (file.absolutePath in favorites) favorites - file.absolutePath else favorites + file.absolutePath
                                    saveFavorites(context, favorites)
                                },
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
                        modifier = Modifier.width(280.dp).fillMaxSize(),
                        shape = RoundedCornerShape(12.dp),
                        colors = SurfaceDefaults.colors(containerColor = colors.card),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(stringResource(R.string.file_search_heading), fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold, color = colors.textMuted)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                BasicSearchField(value = query, onValueChange = { query = it },
                                    modifier = Modifier.weight(1f))
                                if (query.isNotEmpty()) {
                                    TvButton(label = stringResource(R.string.file_search_clear), compact = true,
                                        onClick = { query = "" })
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(stringResource(R.string.file_filter_heading), fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold, color = colors.textMuted)
                            fileFilters().forEach { (kind, label) ->
                                TvButton(label = (if (filter == kind) "✓  " else "") + label,
                                    fillWidth = true,
                                    containerColor = if (filter == kind) colors.accent.copy(alpha = 0.18f) else Color.Transparent,
                                    contentColor = if (filter == kind) colors.accent else colors.textSecondary,
                                    onClick = { filter = kind })
                            }
                            if (compactHeight) {
                                Text(stringResource(R.string.scroll_hint), fontSize = 11.sp,
                                    color = colors.textMuted, modifier = Modifier.padding(start = 6.dp, top = 2.dp))
                            }
                            Spacer(Modifier.height(8.dp))
                            TvButton(label = stringResource(R.string.file_manager_received),
                                modifier = Modifier.focusRequester(folderFocus), fillWidth = true,
                                onClick = { exitSelection(); state.open(saveDir) })
                            if (root.absolutePath != saveDir.absolutePath) {
                                TvButton(label = stringResource(R.string.file_manager_storage), fillWidth = true,
                                    onClick = { exitSelection(); state.reset() })
                            }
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
                                Text(state.currentDir.absolutePath, fontSize = 12.sp, color = colors.textMuted,
                                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                            if (selectMode && selected.isNotEmpty()) {
                                TvButton(label = stringResource(R.string.action_copy), compact = true, onClick = {
                                    clipboard = selected.map { File(it) }; clipboardMove = false; exitSelection(); message = context.getString(R.string.files_copied)
                                })
                                TvButton(label = stringResource(R.string.action_move), compact = true, onClick = {
                                    clipboard = selected.map { File(it) }; clipboardMove = true; exitSelection(); message = context.getString(R.string.files_ready_to_move)
                                })
                                TvButton(label = stringResource(R.string.action_share), compact = true, onClick = {
                                    shareFiles(context, selected.map { File(it) }); exitSelection()
                                })
                                TvButton(label = stringResource(R.string.delete_file), compact = true, containerColor = colors.error,
                                    onClick = { pendingDelete = selected.map { File(it) } })
                            }
                        }
                        if (clipboard.isNotEmpty()) {
                            TvButton(label = stringResource(R.string.action_paste), fillWidth = true, onClick = ::pasteClipboard)
                            Spacer(Modifier.height(8.dp))
                        }
                        Surface(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = SurfaceDefaults.colors(containerColor = colors.card.copy(alpha = 0.7f)),
                        ) {
                            FileBrowser(
                                state = state,
                                emptyText = stringResource(R.string.folder_empty),
                                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
                                labels = crumbLabels,
                                allowMultiSelect = selectMode,
                                selectedPaths = selected,
                                onToggleSelect = { file ->
                                    FirebaseEvents.track("feature_used", "feature_name" to "file_selection")
                                    val path = file.absolutePath
                                    selected = if (path in selected) selected - path else selected + path
                                },
                                onOpenFile = { file ->
                                    FirebaseEvents.track("feature_used", "feature_name" to "file_open")
                                    when {
                                        isImageFile(file) -> previewFile = file
                                        isVideoFile(file) -> videoPlayerFile = file
                                        else -> openFileWithTv(context, file)?.let { message = it }
                                    }
                                },
                                query = query,
                                filter = filter,
                                favoritePaths = favorites,
                                onResultsChanged = { searchResultCount = it },
                                onToggleFavorite = { file ->
                                    favorites = if (file.absolutePath in favorites) favorites - file.absolutePath else favorites + file.absolutePath
                                    saveFavorites(context, favorites)
                                },
                            )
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
                    val removed = cleanupTemporaryFiles(context, saveDir)
                    showCleanupConfirm = false
                    state.refresh()
                    message = context.getString(R.string.clean_storage_result, removed)
                },
            )
        }

        previewFile?.let { file ->
            ImageViewer(file = file, onDismiss = { previewFile = null }, onShare = { shareFiles(context, listOf(file)) })
        }
        videoPlayerFile?.let { file ->
            VideoPlayer(file = file, onDismiss = { videoPlayerFile = null })
        }
    }
}
