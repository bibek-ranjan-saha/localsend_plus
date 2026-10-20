package com.crazylabs.localsendplus.ui.files

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.components.AppIcon
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvCard
import com.crazylabs.localsendplus.ui.components.TvFocusFrame
import com.crazylabs.localsendplus.ui.components.rememberClickSound
import com.crazylabs.localsendplus.ui.components.rememberFocusScale
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

enum class FileFilter { ALL, IMAGES, VIDEOS, MUSIC, DOCUMENTS, FAVORITES }

/**
 * Navigation state for a single browsing session.
 *
 * The trail is kept as an explicit stack rather than derived from
 * `File.parentFile`. That matters because a folder can be opened that is not
 * below the current trail (for example jumping straight to the app's receive
 * folder), and deriving it would then walk all the way up to the filesystem
 * root and show a path the user never visited.
 */
@Stable
class FileBrowserState(val root: File) {

    private val stack = mutableStateListOf(root)

    val currentDir: File get() = stack.last()

    /** Bump to force the listing to re-read the directory (e.g. after delete). */
    var version by mutableStateOf(0)
        private set

    val canGoUp: Boolean get() = stack.size > 1

    /** The trail from the top of the session down to [currentDir]. */
    val breadcrumbs: List<File> get() = stack

    fun open(dir: File) {
        if (!dir.isDirectory) return

        // Deepest entry that is either the target itself or one of its
        // ancestors — everything below it is replaced by the new path.
        val anchor = stack.indices.lastOrNull { index ->
            val entry = stack[index]
            entry.absolutePath == dir.absolutePath || isAncestorOf(entry, dir)
        }

        if (anchor == null) {
            // Unrelated location (e.g. a receive folder outside this root):
            // treat it as a fresh trail so Back still makes sense.
            stack.clear()
            stack.add(dir)
            return
        }

        while (stack.size > anchor + 1) stack.removeAt(stack.lastIndex)
        if (stack.last().absolutePath != dir.absolutePath) stack.add(dir)
    }

    fun up() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    fun reset() {
        stack.clear()
        stack.add(root)
    }

    fun refresh() {
        version++
    }

    private fun isAncestorOf(ancestor: File, file: File): Boolean {
        var parent = file.parentFile
        while (parent != null) {
            if (parent.absolutePath == ancestor.absolutePath) return true
            parent = parent.parentFile
        }
        return false
    }
}

@Composable
fun rememberFileBrowserState(root: File): FileBrowserState = remember(root) { FileBrowserState(root) }

/**
 * A remote-friendly directory list with a breadcrumb trail.
 *
 * Behaviour mirrors a TV file manager: folders open in place, Back goes up one
 * level (the owning screen wires that up), and files either open or get toggled
 * into a multi-selection. The first row always receives focus so the D-pad is
 * usable the moment the list appears.
 *
 * [rootLabel] names the topmost crumb, so the trail reads "Storage / Movies /
 * Action" instead of exposing a raw path.
 */
@Composable
fun FileBrowser(
    state: FileBrowserState,
    emptyText: String,
    modifier: Modifier = Modifier,
    labels: Map<String, String> = emptyMap(),
    allowMultiSelect: Boolean = false,
    selectedPaths: Set<String> = emptySet(),
    onToggleSelect: (File) -> Unit = {},
    onOpenFile: (File) -> Unit = {},
    query: String = "",
    filter: FileFilter = FileFilter.ALL,
    favoritePaths: Set<String> = emptySet(),
    onToggleFavorite: (File) -> Unit = {},
    onResultsChanged: (Int) -> Unit = {},
) {
    val dir = state.currentDir
    val version = state.version
    var entries by remember(dir) { mutableStateOf(emptyList<File>()) }
    var searching by remember { mutableStateOf(false) }
    LaunchedEffect(dir, version, query, filter, favoritePaths) {
        val term = query.trim()
        searching = term.isNotEmpty() || filter != FileFilter.ALL
        entries = emptyList()
        if (term.isNotEmpty()) delay(250)
        entries = withContext(Dispatchers.IO) {
            findEntries(
                directory = dir,
                searchRoot = state.root,
                query = term,
                filter = filter,
                favoritePaths = favoritePaths,
            )
        }
        onResultsChanged(entries.size)
        searching = false
    }

    val firstFocus = remember(dir) { FocusRequester() }
    val listState = rememberLazyListState()
    LaunchedEffect(dir) { runCatching { firstFocus.requestFocus() } }

    Column(modifier = modifier.fillMaxWidth()) {
        BreadcrumbBar(state = state, labels = labels)

        Spacer(Modifier.size(12.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (state.canGoUp) {
                val parent = state.breadcrumbs.dropLast(1).lastOrNull()
                item(key = "__up__") {
                    BackRow(
                        // Only a fallback for the empty-folder case: the way
                        // back should never be what the remote lands on when
                        // there is content to browse.
                        modifier = if (entries.isEmpty()) {
                            Modifier.focusRequester(firstFocus)
                        } else {
                            Modifier
                        },
                        parentName = parent?.let { labels[it.absolutePath] ?: it.name }.orEmpty(),
                        onClick = { state.up() },
                    )
                }
            }

            if (entries.isEmpty()) {
                item(key = "__empty__") {
                    Text(
                        text = when {
                            searching -> stringResource(R.string.file_searching)
                            query.isNotBlank() -> stringResource(R.string.file_search_no_results, query)
                            filter != FileFilter.ALL -> stringResource(R.string.file_filter_no_results)
                            else -> emptyText
                        },
                        fontSize = 15.sp,
                        color = AppTheme.colors.textMuted,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            } else {
                items(entries, key = { it.absolutePath }) { file ->
                    val isSelected = file.absolutePath in selectedPaths
                    BrowserRow(
                        // Focus lands on the first real entry, so entering a
                        // folder immediately offers its contents.
                        modifier = if (file == entries.first()) {
                            Modifier.focusRequester(firstFocus)
                        } else {
                            Modifier
                        },
                        icon = if (file.isDirectory) AppIconKind.FOLDER else AppIconKind.FILE,
                        badge = if (file.isDirectory) "" else extensionBadge(file),
                        badgeColor = if (file.isDirectory) {
                            AppTheme.colors.accentSecondary
                        } else {
                            AppTheme.colors.textMuted
                        },
                        title = file.name,
                        subtitle = if (file.isDirectory) {
                            stringResource(R.string.folder_label)
                        } else if (query.isNotBlank() || filter == FileFilter.FAVORITES) {
                            file.parentFile?.absolutePath.orEmpty()
                        } else {
                            formatBytes(file.length())
                        },
                        selected = isSelected,
                        showCheckbox = allowMultiSelect,
                        onClick = {
                            when {
                                file.isDirectory -> state.open(file)
                                allowMultiSelect -> onToggleSelect(file)
                                else -> onOpenFile(file)
                            }
                        },
                        favorite = file.absolutePath in favoritePaths,
                        onToggleFavorite = { onToggleFavorite(file) },
                    )
                }
            }
        }
        if (listState.canScrollForward || listState.canScrollBackward) {
            Text(
                text = "↕  " + stringResource(R.string.scroll_hint),
                fontSize = 11.sp,
                color = AppTheme.colors.textMuted,
                modifier = Modifier.align(Alignment.End).padding(top = 4.dp, end = 8.dp),
            )
        }
    }
}

/** Directory traversal runs off the UI thread, is bounded, and skips hidden folders. */
private fun findEntries(
    directory: File,
    searchRoot: File,
    query: String,
    filter: FileFilter,
    favoritePaths: Set<String>,
): List<File> {
    val term = query.lowercase()
    if (filter == FileFilter.FAVORITES) {
        return favoritePaths.asSequence().map(::File).filter { it.exists() && !it.name.startsWith(".") }
            .filter { term.isBlank() || it.name.contains(term, ignoreCase = true) }
            .sortedBy { it.name.lowercase() }.take(500).toList()
    }

    val needsTree = term.isNotBlank() || filter != FileFilter.ALL
    val found = ArrayList<File>()
    if (!needsTree) {
        directory.listFiles()?.filterNot { it.name.startsWith(".") }?.let(found::addAll)
    } else {
        val visited = HashSet<String>()
        fun visit(folder: File, depth: Int) {
            if (found.size >= 500 || depth > 40 || !visited.add(folder.canonicalPath)) return
            folder.listFiles()?.forEach { child ->
                if (found.size >= 500 || child.name.startsWith(".")) return@forEach
                val matchesName = term.isBlank() || child.name.contains(term, ignoreCase = true)
                if (matchesName && filter.matches(child)) found += child
                if (child.isDirectory) runCatching { visit(child, depth + 1) }
            }
        }
        runCatching { visit(searchRoot, 0) }
    }
    return found.filter { filter.matches(it) && (term.isBlank() || it.name.contains(term, ignoreCase = true)) }
        .distinctBy { it.absolutePath }
        .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
}

/**
 * The path trail. Each crumb is a real button, so the user can jump several
 * levels up with a single press instead of backing out one folder at a time.
 * The bar scrolls horizontally when the path is deep, and the last crumb is
 * marked as the current location.
 *
 * [labels] renames well-known folders (the storage root, the receive folder) so
 * the trail reads "Storage › Received files › Holiday" rather than exposing raw
 * directory names.
 */
@Composable
private fun BreadcrumbBar(
    state: FileBrowserState,
    labels: Map<String, String>,
) {
    val colors = AppTheme.colors
    val crumbs = state.breadcrumbs

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        crumbs.forEachIndexed { index, file ->
            val isLast = index == crumbs.lastIndex
            val label = labels[file.absolutePath] ?: file.name

            TvButton(
                label = label,
                compact = true,
                containerColor = if (isLast) colors.accent.copy(alpha = 0.22f) else colors.surface,
                contentColor = if (isLast) colors.textPrimary else colors.textSecondary,
                onClick = { state.open(file) },
            )

            if (!isLast) {
                Text(
                    text = "\u203a",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textMuted,
                )
            }
        }
    }
}

/**
 * The way back up: deliberately *not* a folder card.
 *
 * No badge box, no checkbox, no card background — just a chevron and the
 * parent's name, left-aligned like a link. On focus it **fills** with the
 * accent, the way a TV back affordance should: unmistakably an action, never
 * something that looks like another folder.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun BackRow(
    parentName: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    var focused by remember { mutableStateOf(false) }
    val clickSound = rememberClickSound()
    // The same pop as every other control, so the way back up animates exactly
    // like the folder rows around it.
    val scale = rememberFocusScale(focused)
    val nameColor by animateColorAsState(
        targetValue = if (focused) colors.onAccent else colors.accent,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(150),
        label = "backName",
    )
    val hintColor by animateColorAsState(
        targetValue = if (focused) colors.onAccent.copy(alpha = 0.75f) else colors.textMuted,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(150),
        label = "backHint",
    )

    TvFocusFrame(
        focused = focused,
        cornerRadius = 10.dp,
        ringColor = colors.accent,
        // Fill-only by design: the accent wash *is* the focus cue. The frame
        // stays so the row keeps the same inset as the folder cards around it.
        ringEnabled = false,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
    ) {
        Surface(
            onClick = {
                clickSound()
                onClick()
            },
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                focusedContainerColor = colors.accent,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.99f),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "\u2039",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = nameColor,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = parentName,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = nameColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.go_back),
                        fontSize = 12.sp,
                        color = hintColor,
                    )
                }
            }
        }
    }
}

private fun extensionBadge(file: File): String {
    val ext = file.extension.uppercase()
    return if (ext.isBlank()) "FILE" else ext.take(4)
}

private fun FileFilter.matches(file: File): Boolean {
    if (this == FileFilter.ALL || this == FileFilter.FAVORITES || file.isDirectory) return true
    val ext = file.extension.lowercase()
    return when (this) {
        FileFilter.IMAGES -> ext in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp")
        FileFilter.VIDEOS -> ext in setOf("mp4", "mkv", "webm", "avi", "mov", "3gp")
        FileFilter.MUSIC -> ext in setOf("mp3", "m4a", "aac", "flac", "wav", "ogg")
        FileFilter.DOCUMENTS -> ext in setOf("pdf", "txt", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "zip")
        else -> true
    }
}

@Composable
private fun BrowserRow(
    badge: String,
    badgeColor: Color,
    title: String,
    subtitle: String,
    selected: Boolean,
    showCheckbox: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: AppIconKind? = null,
    favorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
) {
    val colors = AppTheme.colors
    TvCard(onClick = onClick, modifier = modifier, selected = selected) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(width = 52.dp, height = 34.dp)
                    .background(color = colors.surface, shape = RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (icon != null) {
                    AppIcon(kind = icon, tint = badgeColor, size = 22.dp)
                } else {
                    Text(text = badge, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = badgeColor)
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(text = subtitle, fontSize = 12.sp, color = colors.textSecondary)
            }

            if (icon != null && !showCheckbox && badge.isNotBlank()) {
                Text(
                    text = badge,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textMuted,
                    modifier = Modifier.width(40.dp),
                )
            }

            if (showCheckbox) {
                val boxColor by animateColorAsState(
                    targetValue = if (selected) colors.accent else Color.Transparent,
                    animationSpec = if (AppTheme.simpleUi) snap() else tween(150),
                    label = "checkbox",
                )
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .background(color = boxColor, shape = RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        Text("\u2713", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            } else if (selected) {
                Text("\u2713", fontSize = 16.sp, color = colors.success)
            }
            if (!showCheckbox) {
                TvButton(
                    label = if (favorite) "★" else "☆",
                    compact = true,
                    containerColor = Color.Transparent,
                    contentColor = if (favorite) colors.warning else colors.textMuted,
                    onClick = onToggleFavorite,
                )
            }
        }
    }
}
