@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.crazylabs.localsendplus.ui.components.TvFocusFrame
import com.crazylabs.localsendplus.ui.components.rememberClickSound
import com.crazylabs.localsendplus.ui.components.rememberFocusScale
import com.crazylabs.localsendplus.ui.components.touchClickable
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.MotionTokens

@Composable
internal fun NavTab(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = AppTheme.colors
    var focused by remember { mutableStateOf(false) }
    val scale = rememberFocusScale(focused)
    val clickSound = rememberClickSound()
    val spec = if (AppTheme.simpleUi) snap<Color>() else tween<Color>(MotionTokens.ControlColorDurationMs, easing = FastOutSlowInEasing)
    val bg by animateColorAsState(
        targetValue = when {
            focused -> colors.accent
            selected -> colors.accent.copy(alpha = 0.22f)
            else -> Color.Transparent
        },
        animationSpec = spec,
        label = "navTabBg",
    )
    val fg by animateColorAsState(
        targetValue = when {
            focused -> colors.onAccent
            selected -> colors.textPrimary
            else -> colors.textSecondary
        },
        animationSpec = spec,
        label = "navTabFg",
    )
    TvFocusFrame(
        focused = focused,
        cornerRadius = 22.dp,
        ringColor = colors.focusRing,
        modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        val activate = { clickSound(); onClick() }
        Surface(
            onClick = activate,
            modifier = Modifier
                .semantics { contentDescription = label; role = Role.Tab; this.selected = selected }
                .touchClickable(onClick = activate)
                .onFocusChanged { focused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(22.dp)),
            colors = ClickableSurfaceDefaults.colors(containerColor = bg, focusedContainerColor = bg),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.97f),
        ) {
            Text(
                text = label,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                fontSize = 16.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = fg,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun BottomNavBar(onFiles: () -> Unit, onSettings: () -> Unit) {
    val colors = AppTheme.colors
    Column(modifier = Modifier.fillMaxWidth().background(colors.surface)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.divider))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BottomNavItem(stringResource(R.string.nav_home), selected = true, onClick = {}, modifier = Modifier.weight(1f))
            BottomNavItem(stringResource(R.string.nav_files), selected = false, onClick = onFiles, modifier = Modifier.weight(1f))
            BottomNavItem(stringResource(R.string.nav_settings), selected = false, onClick = onSettings, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun BottomNavItem(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val clickSound = rememberClickSound()
    val activate = { clickSound(); onClick() }
    Surface(
        onClick = activate,
        modifier = modifier
            .height(52.dp)
            .semantics { contentDescription = label; role = Role.Tab; this.selected = selected }
            .touchClickable(onClick = activate),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(14.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) colors.accent.copy(alpha = 0.18f) else Color.Transparent,
            focusedContainerColor = colors.accent,
            pressedContainerColor = colors.accent.copy(alpha = 0.3f),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.97f),
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(52.dp), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = 15.sp,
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
