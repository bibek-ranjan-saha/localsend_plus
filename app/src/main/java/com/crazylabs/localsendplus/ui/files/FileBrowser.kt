package com.crazylabs.localsendplus.ui.files

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvCard
import com.crazylabs.localsendplus.ui.components.TvFocusFrame
import com.crazylabs.localsendplus.ui.components.rememberClickSound
import com.crazylabs.localsendplus.ui.components.rememberFocusScale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.data.model.formatBytes
import com.crazylabs.localsendplus.ui.components.AppIconKind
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
