package com.crazylabs.localsendplus.ui.files

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.files.FileTrash
import com.crazylabs.localsendplus.data.files.TrashedFile
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.LocalCompactHeader
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File

internal enum class FileManagerView { HUB, BROWSER, RECYCLE_BIN }

@Composable
internal fun FileManagerHeaderActions(
    viewMode: FileManagerView,
    selectMode: Boolean,
    showSearchBar: Boolean,
    recycleBinCount: Int,
    onStartHubSearch: () -> Unit,
    onOpenRecycleBin: () -> Unit,
    onExitSelection: () -> Unit,
    onToggleBrowserSearch: () -> Unit,
    onEnterSelection: () -> Unit,
    onOpenOverview: () -> Unit,
) {
    val colors = AppTheme.colors
    val compact = LocalCompactHeader.current
    when (viewMode) {
        FileManagerView.HUB -> {
            TvButton(
                label = stringResource(R.string.file_manager_search_action),
                compact = true,
                icon = if (compact) AppIconKind.SEARCH else null,
                iconOnly = compact,
                onClick = onStartHubSearch,
            )
            val binLabel = if (recycleBinCount > 0) "${stringResource(R.string.action_recycle_bin)} ($recycleBinCount)"
            else stringResource(R.string.action_recycle_bin)
            TvButton(
                label = binLabel,
                compact = true,
                icon = if (compact) AppIconKind.TRASH else null,
                iconOnly = compact,
                badge = if (compact && recycleBinCount > 0) recycleBinCount.toString() else null,
                onClick = onOpenRecycleBin,
            )
        }
        FileManagerView.BROWSER -> if (selectMode) {
            TvButton(
                label = stringResource(R.string.action_cancel_selection),
                compact = true,
                icon = if (compact) AppIconKind.CLOSE else null,
                iconOnly = compact,
                onClick = onExitSelection,
            )
        } else {
            TvButton(
                label = stringResource(R.string.file_manager_search_action),
                compact = true,
                containerColor = if (showSearchBar) colors.accent.copy(alpha = 0.22f) else Color.Unspecified,
                icon = if (compact) AppIconKind.SEARCH else null,
                iconOnly = compact,
                onClick = onToggleBrowserSearch,
            )
            TvButton(
                label = stringResource(R.string.action_select),
                compact = true,
                icon = if (compact) AppIconKind.SELECT else null,
                iconOnly = compact,
                onClick = onEnterSelection,
            )
        }
        FileManagerView.RECYCLE_BIN -> TvButton(
            label = stringResource(R.string.file_manager_overview),
            compact = true,
            icon = if (compact) AppIconKind.HOME else null,
            iconOnly = compact,
            onClick = onOpenOverview,
        )
    }
}

@Composable
internal fun FileManagerOverlays(
    context: Context,
    message: String?,
    onDismissMessage: () -> Unit,
    showCleanupConfirm: Boolean,
    onConfirmCleanup: () -> Unit,
    onDismissCleanup: () -> Unit,
    showEmptyBinConfirm: Boolean,
    recycleBinEntries: List<TrashedFile>,
    onConfirmEmptyBin: () -> Unit,
    onDismissEmptyBin: () -> Unit,
    pendingTrashDelete: TrashedFile?,
    onConfirmTrashDelete: (TrashedFile) -> Unit,
    onDismissTrashDelete: () -> Unit,
    pendingDeleteFiles: List<File>,
    onMoveToRecycleBin: (List<File>) -> Unit,
    onDeleteForever: (List<File>) -> Unit,
    onDismissDeleteChoice: () -> Unit,
    showPermissionPrompt: Boolean,
    onOpenPermissionSettings: () -> Unit,
    onDismissPermissionPrompt: () -> Unit,
    showSftp: Boolean,
    sftpUploads: List<File>,
    onCloseSftp: () -> Unit,
    onSftpFileOpened: (File) -> Unit,
    infoFile: File?,
    onDismissInfo: () -> Unit,
    previewFile: File?,
    previewVideos: List<File>,
    previewIndex: Int,
    onClosePreview: () -> Unit,
    onSharePreview: (File) -> Unit,
    onOpenExternal: (File) -> Unit,
    onOpenPreviewSibling: (File) -> Unit,
    onRequestDeletePreview: (File) -> Unit,
) {
    val colors = AppTheme.colors
    val dialogVisible = message != null || showCleanupConfirm || showEmptyBinConfirm || pendingTrashDelete != null || pendingDeleteFiles.isNotEmpty() || showPermissionPrompt
    if (showSftp) {
        CompositionLocalProvider(LocalControlsFocusable provides (previewFile == null && !dialogVisible)) {
            SftpScreen(uploadFiles = sftpUploads, onClose = onCloseSftp, onDownloaded = onSftpFileOpened)
        }
    }
    infoFile?.let { FileInfoOverlay(file = it, onDismiss = onDismissInfo) }
    previewFile?.let { file ->
        CompositionLocalProvider(LocalControlsFocusable provides !dialogVisible) {
            key(file.absolutePath) {
                MediaPlayerScreen(
                    file = file,
                    onClose = onClosePreview,
                    onShare = { onSharePreview(file) },
                    onOpenExternal = { onOpenExternal(file) },
                    onPrevious = previewVideos.getOrNull(previewIndex - 1)?.let { prev -> { onOpenPreviewSibling(prev) } },
                    onNext = previewVideos.getOrNull(previewIndex + 1)?.let { next -> { onOpenPreviewSibling(next) } },
                    onDelete = { onRequestDeletePreview(file) },
                )
            }
        }
    }
    if (pendingDeleteFiles.isNotEmpty()) {
        DeleteChoiceOverlay(
            files = pendingDeleteFiles,
            onMoveToBin = { onMoveToRecycleBin(pendingDeleteFiles) },
            onDeleteForever = { onDeleteForever(pendingDeleteFiles) },
            onDismiss = onDismissDeleteChoice,
        )
    }
    if (showEmptyBinConfirm) {
        DialogOverlay(
            stringResource(R.string.empty_recycle_bin),
            stringResource(R.string.empty_recycle_bin_confirm, recycleBinEntries.size, formatBytes(FileTrash.totalBytes(recycleBinEntries))),
            stringResource(R.string.delete_permanently),
            confirmColor = colors.error,
            onConfirm = onConfirmEmptyBin,
            dismissLabel = stringResource(R.string.cancel),
            onDismiss = onDismissEmptyBin,
        )
    }
    pendingTrashDelete?.let { entry ->
        DialogOverlay(
            stringResource(R.string.recycle_bin_title),
            stringResource(R.string.recycle_bin_delete_confirm, entry.name),
            stringResource(R.string.delete_permanently),
            confirmColor = colors.error,
            onConfirm = { onConfirmTrashDelete(entry) },
            dismissLabel = stringResource(R.string.cancel),
            onDismiss = onDismissTrashDelete,
        )
    }
    if (showCleanupConfirm) {
        DialogOverlay(
            stringResource(R.string.action_clean_storage),
            stringResource(R.string.clean_storage_confirm),
            stringResource(R.string.action_clean_storage),
            onConfirm = onConfirmCleanup,
            dismissLabel = stringResource(R.string.cancel),
            onDismiss = onDismissCleanup,
        )
    }
    if (showPermissionPrompt) {
        DialogOverlay(
            title = stringResource(R.string.perm_full_delete_title),
            message = stringResource(R.string.perm_full_delete_desc),
            confirmLabel = stringResource(R.string.perm_full_action),
            onConfirm = onOpenPermissionSettings,
            dismissLabel = stringResource(R.string.cancel),
            onDismiss = onDismissPermissionPrompt,
            focusDismiss = false,
        )
    }
    message?.let { DialogOverlay(stringResource(R.string.file_manager_title), it, stringResource(R.string.ok), onDismissMessage) }
}
