@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.files

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.ui.components.AppIcon
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvCard
import com.crazylabs.localsendplus.ui.components.TvFocusFrame
import com.crazylabs.localsendplus.ui.components.rememberClickSound
import com.crazylabs.localsendplus.ui.components.touchClickable
import com.crazylabs.localsendplus.ui.theme.AppTheme

@Composable
internal fun EmptyBrowserState(
    accessRestricted: Boolean,
    searching: Boolean,
    query: String,
    filter: FileFilter,
    emptyText: String,
) {
    val colors = AppTheme.colors
    val plainEmpty = !accessRestricted && !searching && query.isBlank() && filter == FileFilter.ALL
    val icon = if (accessRestricted || plainEmpty) AppIconKind.FOLDER else AppIconKind.FILE
    val tint = if (accessRestricted) colors.warning else colors.textSecondary
    val message = when {
        accessRestricted -> stringResource(R.string.file_access_restricted)
        searching -> stringResource(R.string.file_searching)
        query.isNotBlank() -> stringResource(R.string.file_search_no_results, query)
        filter != FileFilter.ALL -> stringResource(R.string.file_filter_no_results)
        else -> stringResource(R.string.folder_empty_hint)
    }

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        AppIcon(kind = icon, tint = tint, size = 34.dp)
        Spacer(Modifier.size(14.dp))
        if (plainEmpty) {
            Text(text = emptyText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, textAlign = TextAlign.Center)
            Spacer(Modifier.size(6.dp))
            Text(text = message, modifier = Modifier.widthIn(max = 420.dp), fontSize = 13.sp, lineHeight = 19.sp, color = colors.textMuted, textAlign = TextAlign.Center)
        } else {
            Text(text = message, modifier = Modifier.widthIn(max = 480.dp), fontSize = 15.sp, lineHeight = 21.sp, color = colors.textSecondary, textAlign = TextAlign.Center)
        }
    }
}

@Composable
internal fun BreadcrumbBar(
    state: FileBrowserState,
    labels: Map<String, String>,
    modifier: Modifier = Modifier.fillMaxWidth(),
    compact: Boolean = false,
) {
    val colors = AppTheme.colors
    val crumbs = state.breadcrumbs
    val scroll = rememberScrollState()
    val scrollEnd = scroll.maxValue
    LaunchedEffect(state.currentDir, scrollEnd) {
        if (compact && scrollEnd != Int.MAX_VALUE) scroll.scrollTo(scrollEnd)
    }
    Row(
        modifier = modifier.horizontalScroll(scroll)
            .padding(horizontal = if (compact) 2.dp else 20.dp, vertical = if (compact) 0.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
    ) {
        crumbs.forEachIndexed { index, file ->
            val isLast = index == crumbs.lastIndex
            TvButton(
                label = labels[file.absolutePath] ?: file.name,
                compact = true,
                focusable = !isLast,
                containerColor = if (isLast) colors.accent.copy(alpha = 0.22f) else colors.surface,
                contentColor = if (isLast) colors.textPrimary else colors.textSecondary,
                onClick = { state.open(file) },
            )
            if (!isLast) Text(text = "\u203a", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = colors.textSecondary)
        }
    }
}

@Composable
internal fun BackRow(parentName: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val gate = LocalControlsFocusable.current
    var focused by remember { mutableStateOf(false) }
    val clickSound = rememberClickSound()
    val shape = RoundedCornerShape(10.dp)
    val label = if (parentName.isBlank()) stringResource(R.string.go_back) else stringResource(R.string.back_to_folder, parentName)


    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        TvFocusFrame(focused = focused, cornerRadius = 10.dp) { highlighted ->
            val activate = { clickSound(); onClick() }
            Surface(
                onClick = activate,
                modifier = Modifier
                    .height(40.dp)
                    .semantics { contentDescription = label; role = Role.Button }
                    .touchClickable(enabled = gate, onClick = activate)
                    .focusProperties { canFocus = gate }
                    .onFocusChanged { focused = it.isFocused },
                shape = ClickableSurfaceDefaults.shape(shape),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = colors.surface,
                    focusedContainerColor = if (highlighted) colors.focusedSurface(colors.surface) else colors.surface,
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.97f),
            ) {
                Row(modifier = Modifier.fillMaxHeight().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = "\u2039", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    Text(text = label, modifier = Modifier.widthIn(max = 300.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
internal fun BrowserRow(
    entry: BrowserEntry,
    badge: String,
    title: String,
    subtitle: String,
    selected: Boolean,
    showCheckbox: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongPress: (() -> Unit)? = null,
    compact: Boolean = false,
    gridView: Boolean = false,
) {
    val colors = AppTheme.colors
    val file = entry.file
    val currentOnLongPress by rememberUpdatedState(onLongPress)
    TvCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().then(
            if (currentOnLongPress != null) Modifier.pointerInput(Unit) { detectTapGestures(onTap = { onClick() }, onLongPress = { currentOnLongPress?.invoke() }) }
            else Modifier,
        ),
        selected = selected,
    ) {
        val media: @Composable () -> Unit = {
            if (entry.isDirectory) AppIcon(kind = AppIconKind.FOLDER, tint = colors.textSecondary, size = 24.dp)
            else FileThumbnail(file = file, modifier = Modifier.fillMaxSize(), cornerRadius = 8.dp, knownSize = entry.size, knownLastModified = entry.lastModified)
        }
        val details: @Composable () -> Unit = {
            Text(text = title, fontSize = if (compact) 14.sp else 16.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(text = subtitle, fontSize = if (compact) 12.sp else 13.sp, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val marker: @Composable () -> Unit = {
            if (showCheckbox) {
                val boxColor by animateColorAsState(if (selected) colors.accent else colors.surface, if (AppTheme.simpleUi) snap() else tween(150), label = "checkbox")
                Box(modifier = Modifier.size(22.dp).background(color = boxColor, shape = RoundedCornerShape(6.dp)).border(1.dp, colors.cardBorder, RoundedCornerShape(6.dp)), contentAlignment = Alignment.Center) {
                    if (selected) Text("\u2713", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.onAccent)
                }
            } else if (selected) {
                Text("\u2713", fontSize = 16.sp, color = colors.success)
            } else if (badge.isNotBlank()) {
                StatusBadge(text = badge, tint = colors.textSecondary)
            }
        }

        if (gridView) {
            Column(Modifier.fillMaxWidth().padding(7.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.fillMaxWidth().height(50.dp), contentAlignment = Alignment.Center) {
                    media()
                    if (showCheckbox) Box(Modifier.align(Alignment.TopEnd)) { marker() }
                }
                details()
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = if (compact) 10.dp else 18.dp, vertical = if (compact) 5.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (compact) 9.dp else 16.dp),
            ) {
                Box(
                    modifier = Modifier.size(width = if (compact) 44.dp else 64.dp, height = if (compact) 34.dp else 44.dp),
                    contentAlignment = Alignment.Center,
                ) { media() }
                Column(Modifier.weight(1f)) { details() }
                marker()
            }
        }
    }
}
