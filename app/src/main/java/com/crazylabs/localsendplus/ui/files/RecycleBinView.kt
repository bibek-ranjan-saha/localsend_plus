@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.files

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.files.FileTrash
import com.crazylabs.localsendplus.data.files.TrashedFile
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.components.RequestInitialFocus
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.theme.AppTheme

@Composable
internal fun RecycleBinView(
    entries: List<TrashedFile>,
    onRestore: (TrashedFile) -> Unit,
    onDeletePermanently: (TrashedFile) -> Unit,
    onEmptyAll: () -> Unit,
) {
    val colors = AppTheme.colors
    val totalBytes = FileTrash.totalBytes(entries)
    val firstRestoreFocus = remember { FocusRequester() }
    var focusedOnEntry by remember { mutableStateOf(false) }
    if (entries.isNotEmpty() && !focusedOnEntry) {
        RequestInitialFocus(firstRestoreFocus, onFocused = { focusedOnEntry = true })
    }
    Column(Modifier.fillMaxSize().padding(18.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.recycle_bin_title),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    modifier = Modifier.semantics { heading() },
                )
                val subtitle = if (entries.isEmpty()) stringResource(R.string.recycle_bin_description)
                else stringResource(R.string.recycle_bin_summary, entries.size, formatBytes(totalBytes))
                Text(subtitle, fontSize = 13.sp, color = colors.textMuted, modifier = Modifier.padding(top = 3.dp))
            }
            if (entries.isNotEmpty()) {
                TvButton(
                    label = stringResource(R.string.empty_recycle_bin),
                    compact = true,
                    containerColor = colors.error,
                    onClick = onEmptyAll,
                )
            }
        }
        if (entries.isEmpty()) {
            Text(stringResource(R.string.recycle_bin_empty), color = colors.textSecondary)
        } else {
            LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                itemsIndexed(entries, key = { _, e -> e.id }) { index, entry ->
                    Surface(shape = RoundedCornerShape(12.dp), colors = SurfaceDefaults.colors(containerColor = colors.surface)) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(entry.name, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(formatBytes(entry.sizeBytes), fontSize = 12.sp, color = colors.textSecondary, maxLines = 1)
                            }
                            TvButton(label = stringResource(R.string.restore_file), modifier = if (index == 0) Modifier.focusRequester(firstRestoreFocus) else Modifier, compact = true, onClick = { onRestore(entry) })
                            TvButton(label = stringResource(R.string.delete_permanently), compact = true, containerColor = colors.error, onClick = { onDeletePermanently(entry) })
                        }
                    }
                }
            }
        }
    }
}
