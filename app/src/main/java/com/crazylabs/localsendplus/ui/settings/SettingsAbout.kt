package com.crazylabs.localsendplus.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.components.ModalOverlayDialog
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.TvFocusFrame
import com.crazylabs.localsendplus.ui.components.rememberClickSound
import com.crazylabs.localsendplus.ui.components.touchClickable
import com.crazylabs.localsendplus.ui.theme.AppTheme

/** Which legal/help page an overlay is showing. */
internal enum class AboutKind { PRIVACY, LICENSES, FAQ }

/**
 * A settings line that opens a reading page: same focus language as the toggle
 * rows (outside ring + shared pop), but a chevron instead of a switch, because
 * it navigates rather than flips.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun NavRow(
    label: String,
    description: String,
    modifier: Modifier = Modifier,
    descriptionMaxLines: Int = Int.MAX_VALUE,
    onClick: () -> Unit,
) {
    val colors = AppTheme.colors
    val gate = LocalControlsFocusable.current
    val cornerRadius = 14.dp
    var focused by remember { mutableStateOf(false) }
    val clickSound = rememberClickSound()
    TvFocusFrame(
        focused = focused,
        cornerRadius = cornerRadius,
        modifier = modifier,
    ) { highlighted ->
        val activate = {
            clickSound()
            onClick()
        }
        Surface(
            onClick = activate,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    role = Role.Button
                    contentDescription = "$label. $description"
                }
                .touchClickable(enabled = gate, onClick = activate)
                .focusProperties { canFocus = gate }
                .onFocusChanged { focused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(cornerRadius)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = colors.card,
                focusedContainerColor = if (highlighted) colors.focusedSurface(colors.card) else colors.card,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.99f),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = description,
                        maxLines = descriptionMaxLines,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 14.sp,
                        color = colors.textMuted,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Text(
                    text = "\u203A",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.accent,
                )
            }
        }
    }
}

/**
 * A scrollable reading overlay for the legal texts and the FAQ.
 *
 * The overlay opens with the Close button focused: it is the only action and
 * it is visible at once, so one OK press dismisses — no hunting for focus in
 * the text. Pressing Up moves into the document; each paragraph is its own
 * focus target and carries the same focus cue as every other control (outside
 * ring + tint), so the remote walks down the text visibly and the list keeps
 * the focused line in view. A paragraph with two lines renders its first line
 * as a heading, which is what turns the FAQ string into questions with
 * answers. Back and Close both dismiss.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun AboutTextOverlay(
    title: String,
    body: String,
    onDismiss: () -> Unit,
) {
    val colors = AppTheme.colors
    val paragraphs = remember(body) { body.split("\n\n") }
    val closeFocus = remember { FocusRequester() }

    ModalOverlayDialog(onDismiss = onDismiss, initialFocus = closeFocus) { closeThen ->
        Surface(
            modifier = Modifier.widthIn(max = 780.dp).fillMaxWidth(0.95f).fillMaxHeight(0.92f),
            shape = RoundedCornerShape(18.dp),
            colors = SurfaceDefaults.colors(containerColor = colors.card),
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(16.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    itemsIndexed(paragraphs) { _, paragraph ->
                        AboutParagraph(text = paragraph)
                    }
                }

                Spacer(Modifier.height(16.dp))
                TvButton(
                    label = stringResource(R.string.close),
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .focusRequester(closeFocus),
                    onClick = { closeThen(onDismiss) },
                )
            }
        }
    }
}

/**
 * One block of reading text; focusable so the remote can scroll the page.
 *
 * Focus indication shows which paragraph the remote is on.
 */
@Composable
internal fun AboutParagraph(text: String) {
    val colors = AppTheme.colors
    val lines = remember(text) { text.split("\n") }
    var focused by remember { mutableStateOf(false) }
    val cornerRadius = 10.dp
    TvFocusFrame(
        focused = focused,
        cornerRadius = cornerRadius,
    ) { highlighted ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // onFocusChanged must sit BEFORE focusable() to observe the
                // target it creates — the other way round nothing is reported
                // and the ring never appears.
                .onFocusChanged { focused = it.isFocused }
                .focusable()
                .background(
                    if (highlighted) colors.focusedSurface(colors.card) else Color.Transparent,
                    RoundedCornerShape(cornerRadius),
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            if (lines.size > 1) {
                Text(
                    text = lines.first(),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = lines.drop(1).joinToString("\n"),
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    color = colors.textSecondary,
                )
            } else {
                Text(
                    text = text,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    color = colors.textSecondary,
                )
            }
        }
    }
}
