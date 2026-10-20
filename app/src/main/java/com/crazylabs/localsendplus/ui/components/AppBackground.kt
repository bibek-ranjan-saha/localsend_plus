package com.crazylabs.localsendplus.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.crazylabs.localsendplus.ui.theme.AppTheme

/**
 * Quiet, solid canvas. Content surfaces and a single accent carry the hierarchy;
 * decorative glows are intentionally avoided for a more native, restrained UI.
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
        content()
    }
}
