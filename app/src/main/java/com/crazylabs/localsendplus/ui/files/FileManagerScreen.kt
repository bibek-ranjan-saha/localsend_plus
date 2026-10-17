package com.crazylabs.localsendplus.ui.files

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.webkit.MimeTypeMap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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

    val anyDialog = message != null || pendingDelete.isNotEmpty()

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

    // Back is layered: first leave selection mode, then walk up the tree, and
    // only when both are exhausted does the system pop the screen.
    BackHandler(enabled = selectMode || state.canGoUp) {
        when {
            selectMode -> exitSelection()
            else -> state.up()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalControlsFocusable provides !anyDialog) {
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
                                StorageAccess.openAppSettings(context)
                            } else {
                                permissionLauncher.launch(StorageAccess.basicPermissions())
                            }
                        },
                    )
                    Spacer(Modifier.height(14.dp))
                } else if (!hasFull) {
                    PermissionBanner(
                        description = stringResource(R.string.perm_full_desc),
                        actionLabel = stringResource(R.string.perm_full_action),
                        onAction = { StorageAccess.openFullAccessSettings(context) },
                    )
                    Spacer(Modifier.height(14.dp))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TvButton(
                        label = stringResource(R.string.file_manager_received),
                        modifier = Modifier.focusRequester(folderFocus),
                    ) {
                        exitSelection()
                        state.open(saveDir)
                    }
                    // The storage root only exists with full access; otherwise
                    // this button would just reload the same folder.
                    if (root.absolutePath != saveDir.absolutePath) {
                        TvButton(label = stringResource(R.string.file_manager_storage)) {
                            exitSelection()
                            state.reset()
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                FileBrowser(
                    state = state,
                    emptyText = stringResource(R.string.folder_empty),
                    modifier = Modifier.weight(1f),
                    labels = crumbLabels,
                    allowMultiSelect = selectMode,
                    selectedPaths = selected,
                    onToggleSelect = { file ->
                        val path = file.absolutePath
                        selected = if (path in selected) selected - path else selected + path
                    },
                    onOpenFile = { file ->
                        val error = openFileWithTv(context, file)
                        if (error != null) message = error
                    },
                )

                if (selectMode && selected.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    TvButton(
                        label = stringResource(R.string.delete_count, selected.size),
                        containerColor = colors.error,
                        fillWidth = true,
                        onClick = { pendingDelete = selected.map { File(it) } },
                    )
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
                onConfirm = {
                    pendingDelete.forEach { runCatching { it.delete() } }
                    pendingDelete = emptyList()
                    exitSelection()
                    state.refresh()
                },
                dismissLabel = stringResource(R.string.cancel),
                onDismiss = { pendingDelete = emptyList() },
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
                primary = true,
                onClick = onAction,
            )
        }
    }
}

/** Opens [file] in whatever the TV provides. Returns an error message on failure. */private fun openFileWithTv(context: Context, file: File): String? {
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
        context.startActivity(intent)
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
) {
    val colors = AppTheme.colors
    val confirmBg = if (confirmColor == Color.Unspecified) colors.accent else confirmColor
    val confirmFocus = remember { FocusRequester() }

    // Land focus inside the dialog, and let Back dismiss it.
    LaunchedEffect(Unit) { runCatching { confirmFocus.requestFocus() } }
    if (onDismiss != null) BackHandler { onDismiss() }

    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xCC000000)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.width(520.dp),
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
                        TvButton(label = dismissLabel, onClick = onDismiss)
                    }
                    TvButton(
                        label = confirmLabel,
                        modifier = Modifier.focusRequester(confirmFocus),
                        containerColor = confirmBg,
                        onClick = onConfirm,
                    )
                }
            }
        }
    }
}
