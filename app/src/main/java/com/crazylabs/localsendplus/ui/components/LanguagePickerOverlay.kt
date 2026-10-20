package com.crazylabs.localsendplus.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.ui.settings.LanguageCatalog
import com.crazylabs.localsendplus.ui.theme.AppTheme

/**
 * Language chooser, shared by Settings and the onboarding setup page.
 *
 * A full-screen overlay rather than an inline list: 45 languages would bury
 * whatever screen hosts it, and a dedicated list is far easier to scroll with a
 * remote. Focus lands on the current language so the user can see where they
 * are, and Back closes the overlay without picking anything.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun LanguagePickerOverlay(
    currentTag: String?,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AppTheme.colors
    val listState = rememberLazyListState()
    val currentFocus = remember { FocusRequester() }

    // Open on the language the user is actually using (or "System default"),
    // so the list starts where they left off instead of at the top — and focus
    // lands on that same row, visibly.
    val initialIndex = remember(currentTag) {
        LanguageCatalog.options.indexOfFirst { it.tag == currentTag }.coerceAtLeast(0)
    }
    LaunchedEffect(Unit) {
        runCatching { listState.scrollToItem(initialIndex) }
        runCatching { currentFocus.requestFocus() }
    }
    BackHandler { onDismiss() }

    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xCC000000)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(0.95f).fillMaxHeight(0.92f),
            shape = RoundedCornerShape(18.dp),
            colors = SurfaceDefaults.colors(containerColor = colors.card),
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = stringResource(R.string.settings_choose_language),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(16.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    state = listState,
                    // Breathing room so the outside focus ring is never clipped
                    // by the dialog edges or the neighbouring row.
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(LanguageCatalog.options, key = { it.tag ?: "__system__" }) { option ->
                        val selected = option.tag == currentTag
                        TvButton(
                            label = if (option.tag == null) {
                                stringResource(R.string.settings_language_system)
                            } else {
                                option.label
                            },
                            modifier = if (LanguageCatalog.options.indexOf(option) == initialIndex) {
                                Modifier.focusRequester(currentFocus)
                            } else {
                                Modifier
                            },
                            containerColor = if (selected) colors.accent else colors.surface,
                            contentColor = if (selected) colors.onAccent else colors.textPrimary,
                            fillWidth = true,
                            onClick = { onPick(option.tag) },
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                TvButton(
                    label = stringResource(R.string.close),
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    onClick = onDismiss,
                )
            }
        }
    }
}
