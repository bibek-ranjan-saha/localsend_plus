package com.crazylabs.localsendplus.ui.files

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.crazylabs.localsendplus.data.model.formatBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.crazylabs.localsendplus.ui.components.AppIcon
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvCard
import com.crazylabs.localsendplus.ui.components.TvFocusFrame
import com.crazylabs.localsendplus.ui.components.rememberClickSound
import com.crazylabs.localsendplus.ui.components.rememberFocusScale
import com.crazylabs.localsendplus.ui.theme.AppTheme
import java.io.File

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
internal fun BreadcrumbBar(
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
internal fun BackRow(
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

@Composable
internal fun BrowserRow(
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
