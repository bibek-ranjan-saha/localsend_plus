package com.crazylabs.localsendplus.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.ui.theme.AppTheme

/**
 * The single screen shell used by every sub-screen (Settings, Files, Send).
 *
 * Guarantees the things the user asked for:
 *  - the **Back button is sticky**: it lives in a fixed header that never
 *    scrolls and is always the first thing the remote lands on;
 *  - **one button, everywhere**: the header uses the same [TvButton] as the rest
 *    of the app, so focus styling is identical on every screen and the label
 *    stays readable while focused;
 *  - **smooth arrival**: the body fades and lifts into place, so switching
 *    screens never feels like a hard cut.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun ScreenScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = AppTheme.colors

    Column(modifier = modifier.fillMaxSize()) {
        // ── Sticky header ─────────────────────────────────────────────────────
        Box(modifier = Modifier.fillMaxWidth().background(colors.surface)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TvButton(
                    label = "\u2039 " + stringResource(R.string.go_back),
                    // Back is a fill-only control: solid accent when focused,
                    // no ring — the fill alone is the strongest "this leaves
                    // the screen" signal, and it never looks double-marked.
                    filledFocus = true,
                    onClick = onBack,
                )
                Text(
                    text = title,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.weight(1f))
                actions()
            }
        }

        // Hairline separator.
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.divider))

        // ── Body ──────────────────────────────────────────────────────────────
        AnimatedAppear(modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp, vertical = 20.dp),
            ) {
                content()
            }
        }
    }
}
