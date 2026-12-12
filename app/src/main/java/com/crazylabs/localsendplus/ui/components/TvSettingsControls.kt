@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.MotionTokens

@Composable
fun TvToggleRow(
    label: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    descriptionColor: Color = Color.Unspecified,
    enabled: Boolean = true,
    focusable: Boolean = true,
) {
    val colors = AppTheme.colors
    val gate = LocalControlsFocusable.current
    val descColor = if (descriptionColor == Color.Unspecified) colors.textMuted else descriptionColor
    val cornerRadius = 14.dp
    var focused by remember { mutableStateOf(false) }
    val clickSound = rememberClickSound()
    val tint by animateColorAsState(
        targetValue = if (focused && enabled) lerp(colors.card, colors.accent, 0.14f) else colors.card,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(MotionTokens.ControlColorDurationMs, easing = FastOutSlowInEasing),
        label = "rowTint",
    )
    val scale = rememberFocusScale(focused && enabled)
    val activate = { clickSound(); if (enabled) onCheckedChange(!checked) }
    TvFocusFrame(
        focused = focused && enabled,
        cornerRadius = cornerRadius,
        ringColor = colors.focusRing,
        modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale },
    ) {
        Surface(
            onClick = activate,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = label
                    role = Role.Switch
                    toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
                }
                .touchClickable(enabled = enabled && focusable && gate, onClick = activate)
                .focusProperties { canFocus = focusable && gate }
                .onFocusChanged { focused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(cornerRadius)),
            colors = ClickableSurfaceDefaults.colors(containerColor = tint, focusedContainerColor = tint),
            border = ClickableSurfaceDefaults.border(border = Border(BorderStroke(1.dp, colors.cardBorder))),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.985f),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                    Text(text = description, fontSize = 13.sp, color = descColor, modifier = Modifier.padding(top = 4.dp))
                }
                TvSwitch(checked = checked)
            }
        }
    }
}

@Composable
fun TvSwitch(checked: Boolean, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val knobOffset by animateDpAsState(
        targetValue = if (checked) 24.dp else 2.dp,
        animationSpec = if (AppTheme.simpleUi) snap() else spring(dampingRatio = MotionTokens.FocusDampingRatio, stiffness = MotionTokens.FocusStiffness),
        label = "knob",
    )
    val spec = if (AppTheme.simpleUi) snap<Color>() else tween<Color>(MotionTokens.ControlColorDurationMs, easing = FastOutSlowInEasing)
    val trackColor by animateColorAsState(if (checked) colors.accent else colors.track, spec, label = "track")
    val knobColor by animateColorAsState(if (checked) Color.White else colors.textMuted, spec, label = "knobColor")
    Box(
        modifier = modifier.width(50.dp).height(28.dp).clip(RoundedCornerShape(14.dp)).background(trackColor),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(modifier = Modifier.offset(x = knobOffset).size(24.dp).clip(CircleShape).background(knobColor))
    }
}

@Composable
fun AccentSwatch(
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusable: Boolean = true,
) {
    val colors = AppTheme.colors
    val gate = LocalControlsFocusable.current
    var focused by remember { mutableStateOf(false) }
    val clickSound = rememberClickSound()
    val scale = rememberFocusScale(focused)
    val ring by animateColorAsState(
        targetValue = when {
            focused -> colors.focusRing
            selected -> color
            else -> Color.Transparent
        },
        animationSpec = if (AppTheme.simpleUi) snap() else tween(MotionTokens.ControlColorDurationMs, easing = FastOutSlowInEasing),
        label = "swatchRing",
    )
    val activate = { clickSound(); onClick() }
    Box(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .border(width = 3.dp, color = ring, shape = CircleShape)
            .padding(5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            onClick = activate,
            modifier = Modifier
                .semantics { role = Role.Button; this.selected = selected }
                .touchClickable(enabled = focusable && gate, onClick = activate)
                .focusProperties { canFocus = focusable && gate }
                .onFocusChanged { focused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(CircleShape),
            colors = ClickableSurfaceDefaults.colors(containerColor = color, focusedContainerColor = color),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.985f),
        ) {
            Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                if (selected) Text("\u2713", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}
