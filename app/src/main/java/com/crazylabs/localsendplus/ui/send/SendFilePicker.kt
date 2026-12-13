@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.send

import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.core.LocalSendCore
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.LocalCompactHeader
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.files.FileBrowser
import com.crazylabs.localsendplus.ui.files.StorageAccess
import com.crazylabs.localsendplus.ui.files.rememberFileBrowserState
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun FilePicker(
    targetName: String?,
    onChangeDevice: () -> Unit,
    selected: Set<String>,
    onToggle: (File) -> Unit,
    onSelectAll: (List<File>) -> Unit,
    onClearSelection: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val context = LocalContext.current
    val saveDir = remember { LocalSendCore.settings.saveDirectory }
    var root by remember { mutableStateOf<File?>(null) }
    var visibleFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    LaunchedEffect(Unit) {
        root = withContext(Dispatchers.IO) {
            saveDir.mkdirs()
            @Suppress("DEPRECATION")
            val external = Environment.getExternalStorageDirectory()
            if (StorageAccess.hasFullAccess(context) && external != null) external else saveDir
        }
    }
    val browserRoot = root
    if (browserRoot == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(text = stringResource(R.string.media_preparing), fontSize = 15.sp, color = colors.textMuted)
        }
        return
    }
    val rootLabel = stringResource(if (browserRoot.absolutePath == saveDir.absolutePath) R.string.breadcrumb_received else R.string.breadcrumb_root)
    val crumbLabels = mapOf(browserRoot.absolutePath to rootLabel, saveDir.absolutePath to stringResource(R.string.breadcrumb_received))
    val state = rememberFileBrowserState(browserRoot)

    BackHandler(enabled = state.canGoUp) { state.up() }

    Column(modifier = modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = stringResource(R.string.send_choose_files), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    targetName?.let {
                        Text(text = stringResource(R.string.send_to, it), fontSize = 15.sp, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                TvButton(
                    label = stringResource(R.string.send_change),
                    compact = true,
                    containerColor = colors.card,
                    icon = if (LocalCompactHeader.current) AppIconKind.LINK else null,
                    iconOnly = LocalCompactHeader.current,
                    onClick = onChangeDevice,
                )
            }
            Text(text = stringResource(R.string.send_pick_hint), fontSize = 13.sp, color = colors.textMuted)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TvButton(label = stringResource(R.string.file_manager_received), compact = true, containerColor = colors.card) { state.open(saveDir) }
                TvButton(label = stringResource(R.string.file_manager_storage), compact = true, containerColor = colors.card) { state.reset() }
            }
        }

        Spacer(Modifier.height(12.dp))
        Box(modifier = Modifier.weight(1f)) {
            FileBrowser(
                state = state,
                emptyText = stringResource(R.string.folder_empty),
                modifier = Modifier.fillMaxSize(),
                labels = crumbLabels,
                allowMultiSelect = true,
                selectedPaths = selected,
                onToggleSelect = onToggle,
                onVisibleFilesChanged = { visibleFiles = it },
            )
        }
        Spacer(Modifier.height(12.dp))
        SelectionBar(
            selected = selected,
            visibleFileCount = visibleFiles.size,
            onSelectAll = { onSelectAll(visibleFiles) },
            onClearSelection = onClearSelection,
            onSend = onSend,
        )
    }
}
