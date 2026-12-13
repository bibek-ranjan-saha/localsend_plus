package com.crazylabs.localsendplus.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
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
val LocalCompactHeader = staticCompositionLocalOf { false }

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

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val compact = windowClassFor(maxWidth) == WindowClass.COMPACT
        val compactHeader = maxWidth < 640.dp
        val insets = screenInsetsFor(maxWidth)
        CompositionLocalProvider(LocalCompactHeader provides compactHeader) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.fillMaxWidth().background(colors.background)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = insets.horizontal,
                                end = insets.horizontal,
                                top = insets.vertical,
                                bottom = if (compact) 6.dp else 10.dp,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (compactHeader) 8.dp else 12.dp),
                    ) {
                        val backLabel = stringResource(R.string.go_back)
                        TvButton(
                            label = if (compactHeader) backLabel else "\u2039 $backLabel",
                            containerColor = colors.card,
                            contentColor = colors.textPrimary,
                            compact = compactHeader,
                            filledFocus = true,
                            icon = if (compactHeader) AppIconKind.BACK else null,
                            iconOnly = compactHeader,
                            onClick = onBack,
                        )
                        Text(
                            text = title,
                            modifier = Modifier.weight(1f),
                            fontSize = if (compactHeader) 18.sp else 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        actions()
                    }
                }

                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.divider.copy(alpha = 0.65f)))

                AnimatedAppear(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                start = insets.horizontal,
                                end = insets.horizontal,
                                top = if (compact) 8.dp else 16.dp,
                                bottom = insets.vertical,
                            ),
                    ) {
                        content()
                    }
                }
            }
        }
    }
}
