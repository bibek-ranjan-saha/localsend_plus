@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.files

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.AppSpinner
import com.crazylabs.localsendplus.ui.components.LocalControlsFocusable
import com.crazylabs.localsendplus.ui.components.RequestInitialFocus
import com.crazylabs.localsendplus.ui.components.TvButton
import com.crazylabs.localsendplus.ui.components.consumeTaps
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.DarkSurface

@Composable
internal fun ViewerSurface(onClose: () -> Unit, content: @Composable () -> Unit) {
    BackHandler(onBack = onClose)
    val view = LocalView.current
    DisposableEffect(view) {
        val wasOn = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = wasOn }
    }
    DarkSurface {
        Box(
            Modifier.fillMaxSize().consumeTaps().background(Color.Black)
                .focusProperties { onExit = { cancelFocusChange() } }.focusGroup(),
        ) { content() }
    }
}

/** Passing an onClose action makes this a standalone loading or error view. */
@Composable
internal fun ViewerStatus(
    label: String,
    title: String? = null,
    onClose: (() -> Unit)? = null,
    failed: Boolean = false,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
) {
    val colors = AppTheme.colors
    val focus = remember { FocusRequester() }
    val modal = onClose != null
    if (modal && LocalControlsFocusable.current) RequestInitialFocus(focus, failed)
    Box(
        Modifier.fillMaxSize().background(if (modal) colors.background else Color.Transparent).padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 480.dp)
                .background(if (modal) Color.Transparent else colors.surface.copy(alpha = 0.95f), RoundedCornerShape(18.dp))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!failed) AppSpinner(size = 34.dp, strokeWidth = 3.dp)
            Text(label, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = colors.textPrimary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            if (title != null) {
                Text(title, color = colors.textSecondary, fontSize = 15.sp, textAlign = TextAlign.Center,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (onClose != null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                    if (failed && onAction != null && actionLabel != null) {
                        TvButton(actionLabel, modifier = Modifier.focusRequester(focus), primary = true, onClick = onAction)
                    }
                    if (failed && secondaryActionLabel != null && onSecondaryAction != null) {
                        TvButton(secondaryActionLabel, onClick = onSecondaryAction)
                    }
                    val closeModifier = if (failed && onAction != null && actionLabel != null) Modifier else Modifier.focusRequester(focus)
                    TvButton(stringResource(R.string.close), modifier = closeModifier,
                        icon = AppIconKind.CLOSE, onClick = onClose)
                }
            }
        }
    }
}
