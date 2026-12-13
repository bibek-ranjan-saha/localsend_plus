package com.crazylabs.localsendplus.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.crazylabs.localsendplus.ui.theme.AppTheme

/**
 * Quiet, solid canvas. Content surfaces and a single accent carry the hierarchy;
 * decorative glows are intentionally avoided for a more native, restrained UI.
 *
 * The canvas paints edge to edge, then pads its content by the device's
 * safe-drawing insets. That keeps the background under status bars and display
 * cutouts on phones/tablets without letting buttons, text or players slide
 * under the notch or navigation bar. On TVs the insets are normally zero, so
 * the existing title-safe margins remain the only outer spacing.
 */
@Composable
fun AppBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(AppTheme.colors.background),
    ) {
        FocusRingHost(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            content = content,
        )
    }
}
