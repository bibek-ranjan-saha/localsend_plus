@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.ui.components.AppIcon
import com.crazylabs.localsendplus.ui.components.AppIconKind
import com.crazylabs.localsendplus.ui.components.TvFocusFrame
import com.crazylabs.localsendplus.ui.components.rememberClickSound
import com.crazylabs.localsendplus.ui.components.touchClickable
import com.crazylabs.localsendplus.ui.theme.AppTheme

@Composable
internal fun BottomNavBar(
    onHome: () -> Unit,
    onFiles: () -> Unit,
    onSettings: () -> Unit,
    filesFocus: FocusRequester?,
    settingsFocus: FocusRequester?,
) {
    val colors = AppTheme.colors
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().background(colors.surface)) {
        val showLabel = maxWidth >= 310.dp
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.divider))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BottomNavItem(stringResource(R.string.nav_home), AppIconKind.HOME, selected = true, showLabel = showLabel, onClick = onHome, modifier = Modifier.weight(1f))
                BottomNavItem(stringResource(R.string.nav_files), AppIconKind.FOLDER, selected = false, showLabel = showLabel, onClick = onFiles, modifier = Modifier.weight(1f).forFocus(filesFocus))
                BottomNavItem(stringResource(R.string.nav_settings), AppIconKind.SETTINGS, selected = false, showLabel = showLabel, onClick = onSettings, modifier = Modifier.weight(1f).forFocus(settingsFocus))
            }
        }
    }
}

@Composable
private fun BottomNavItem(
    label: String,
    icon: AppIconKind,
    selected: Boolean,
    showLabel: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AppTheme.colors
    val clickSound = rememberClickSound()
    val activate = { clickSound(); onClick() }
    val tint = if (selected) colors.accent else colors.textSecondary
    var focused by remember { mutableStateOf(false) }
    TvFocusFrame(focused, 14.dp, modifier, ringGap = 0.dp) { highlighted ->
        Surface(
            onClick = activate,
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }
                .height(if (showLabel) 58.dp else 48.dp)
                .semantics { contentDescription = label; role = Role.Tab; this.selected = selected }
                .touchClickable(onClick = activate),
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = Color.Transparent,
                focusedContainerColor = if (highlighted) colors.focusedSurface(Color.Transparent) else Color.Transparent,
                pressedContainerColor = colors.accent.copy(alpha = 0.28f),
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.97f),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
            ) {
                Box(
                    modifier = Modifier
                        .background(if (selected) colors.accent.copy(alpha = 0.16f) else Color.Transparent, RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(kind = icon, tint = tint, size = 19.dp)
                }
                if (showLabel) {
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) colors.textPrimary else colors.textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
