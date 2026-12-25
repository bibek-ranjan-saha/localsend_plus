@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.MotionTokens

@Composable
fun TvCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    focusable: Boolean = true,
    containerColor: Color = Color.Unspecified,
    onLongClick: (() -> Unit)? = null,
    checkable: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colors = AppTheme.colors
    val gate = LocalControlsFocusable.current
    val cornerRadius = 16.dp
    var focused by remember { mutableStateOf(false) }
    val clickSound = rememberClickSound()
    val base = if (containerColor == Color.Unspecified) colors.card else containerColor
    val tint = if (selected) lerp(base, colors.accent, 0.18f) else base
    val activate = { clickSound(); onClick() }
    val longActivate = onLongClick?.takeIf { focusable && gate }?.let { action ->
        { clickSound(); action() }
    }
    TvFocusFrame(
        focused = focused,
        cornerRadius = cornerRadius,
        ringGap = 0.dp,
        modifier = modifier,
        ringColor = colors.focusRingAgainst(tint),
    ) { highlighted ->
        val fill = if (highlighted) colors.focusedSurface(tint) else tint
        Surface(
            onClick = activate,
            onLongClick = longActivate,
            modifier = Modifier
                .fillMaxWidth()
                .touchClickable(enabled = focusable && gate, onLongClick = longActivate, onClick = activate)
                .then(
                    if (checkable) Modifier.semantics {
                        role = Role.Checkbox
                        toggleableState = ToggleableState(selected)
                    } else Modifier,
                )
                .focusProperties { canFocus = focusable && gate }
                .onFocusChanged { focused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(cornerRadius)),
            colors = ClickableSurfaceDefaults.colors(containerColor = tint, focusedContainerColor = fill),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.985f),
        ) { content() }
    }
}

@Composable
fun TvButton(
    label: String,
    modifier: Modifier = Modifier,
    containerColor: Color = Color.Unspecified,
    contentColor: Color = Color.Unspecified,
    compact: Boolean = false,
    fillWidth: Boolean = false,
    focusable: Boolean = true,
    primary: Boolean = false,
    icon: AppIconKind? = null,
    iconOnly: Boolean = false,
    badge: String? = null,
    accessibilityLabel: String = label,
    selected: Boolean? = null,
    onClick: () -> Unit,
) {
    val colors = AppTheme.colors
    val gate = LocalControlsFocusable.current
    val destructive = !primary && containerColor == colors.error
    val accentButton = primary || containerColor == colors.accent
    // Neutral buttons use a tonal surface instead of a transparent body: on a
    // TV a borderless transparent label reads as plain text, not a control.
    val bg = when {
        accentButton -> colors.primaryButton
        containerColor == Color.Unspecified -> colors.track
        else -> containerColor
    }
    val baseContentColor = when {
        accentButton -> colors.textPrimary
        destructive -> Color.White
        contentColor == Color.Unspecified -> colors.textPrimary
        else -> contentColor
    }
    val cornerRadius = if (iconOnly && badge == null) 24.dp else if (compact) 11.dp else 14.dp
    var focused by remember { mutableStateOf(false) }
    val clickSound = rememberClickSound()
    val activate = { clickSound(); onClick() }

    TvFocusFrame(
        focused = focused,
        cornerRadius = cornerRadius,
        modifier = modifier,
        // The ring sits outside the red button, against the light panel.
        ringColor = if (destructive && colors.isLight) colors.onDestructiveFocus else colors.focusRingAgainst(bg),
    ) { highlighted ->
        val fill = when {
            !highlighted -> bg
            destructive -> colors.destructiveFocus
            else -> colors.textPrimary
        }
        val fg = when {
            !highlighted -> baseContentColor
            destructive -> colors.onDestructiveFocus
            else -> focusFillContentColor(fill)
        }
        Surface(
            onClick = activate,
            modifier = Modifier
                .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                .semantics {
                    contentDescription = accessibilityLabel
                    role = Role.Button
                    if (selected != null) this.selected = selected
                }
                .touchClickable(enabled = focusable && gate, onClick = activate)
                .focusProperties { canFocus = focusable && gate }
                .onFocusChanged { focused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(cornerRadius)),
            colors = ClickableSurfaceDefaults.colors(containerColor = bg, focusedContainerColor = fill),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.985f),
        ) {
            if (icon != null && iconOnly) {
                val minSide = if (compact) 38.dp else 44.dp
                Row(
                    modifier = Modifier
                        .defaultMinSize(minWidth = minSide, minHeight = minSide)
                        .padding(horizontal = if (badge != null) 9.dp else 8.dp, vertical = if (compact) 7.dp else 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                ) {
                    AppIcon(kind = icon, tint = fg, size = if (compact) 19.dp else 21.dp)
                    if (!badge.isNullOrBlank()) {
                        Text(
                            text = badge,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = fg,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.defaultMinSize(minHeight = if (compact) 38.dp else 44.dp).padding(horizontal = if (compact) 12.dp else 18.dp, vertical = if (compact) 7.dp else 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (icon != null) AppIcon(kind = icon, tint = fg, size = if (compact) 17.dp else 19.dp)
                    Text(
                        text = label,
                        fontSize = if (compact) 14.sp else 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = fg,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier.semantics { heading() },
        fontSize = 19.sp,
        fontWeight = FontWeight.Bold,
        color = AppTheme.colors.textPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun AnimatedAppear(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val simple = AppTheme.simpleUi
    val progress = remember { Animatable(if (simple) 1f else 0f) }
    LaunchedEffect(simple) {
        if (simple) progress.snapTo(1f)
        else progress.animateTo(1f, spring(dampingRatio = MotionTokens.ContentSpringDampingRatio, stiffness = MotionTokens.ContentSpringStiffness))
    }
    Box(modifier = modifier.graphicsLayer { alpha = progress.value; translationY = (1f - progress.value) * 10f }) {
        content()
    }
}
