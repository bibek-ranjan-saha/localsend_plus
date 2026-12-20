package com.crazylabs.localsendplus.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.crazylabs.localsendplus.ui.theme.AppTheme

/**
 * Paint the base color edge to edge. Each screen applies safe-drawing insets
 * to its controls so it can draw its background behind the system bars.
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
        FocusRingHost(content = content)
    }
}
