@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.crazylabs.localsendplus.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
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
    content: @Composable () -> Unit,
) {
    val colors = AppTheme.colors
    val gate = LocalControlsFocusable.current
    val cornerRadius = 10.dp
    var focused by remember { mutableStateOf(false) }
    val clickSound = rememberClickSound()
    val tint by animateColorAsState(
        targetValue = when {
            selected && focused -> lerp(colors.card, colors.accent, 0.22f)
            selected -> lerp(colors.card, colors.accent, 0.14f)
            focused -> lerp(colors.card, colors.accent, 0.08f)
            else -> colors.card
        },
        animationSpec = if (AppTheme.simpleUi) snap() else tween(MotionTokens.ControlColorDurationMs, easing = FastOutSlowInEasing),
        label = "cardTint",
    )
    val activate = { clickSound(); onClick() }
    TvFocusFrame(
        focused = focused,
        cornerRadius = cornerRadius,
        ringColor = colors.focusRing,
        ringGap = 0.dp,
        modifier = modifier,
    ) {
        Surface(
            onClick = activate,
            modifier = Modifier
                .fillMaxWidth()
                .touchClickable(enabled = focusable && gate, onClick = activate)
                .focusProperties { canFocus = focusable && gate }
                .onFocusChanged { focused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(cornerRadius)),
            colors = ClickableSurfaceDefaults.colors(containerColor = tint, focusedContainerColor = tint),
            border = ClickableSurfaceDefaults.border(border = Border(BorderStroke(1.dp, colors.cardBorder))),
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
    filledFocus: Boolean = true,
    icon: AppIconKind? = null,
    iconOnly: Boolean = false,
    badge: String? = null,
    onClick: () -> Unit,
) {
    val colors = AppTheme.colors
    val gate = LocalControlsFocusable.current
    val bg = when {
        primary -> colors.accent
        containerColor == Color.Unspecified -> Color.Transparent
        else -> containerColor
    }
    val fg = when {
        primary -> colors.onAccent
        contentColor == Color.Unspecified -> colors.textSecondary
        else -> contentColor
    }
    val cornerRadius = if (compact) 7.dp else 9.dp
    var focused by remember { mutableStateOf(false) }
    val clickSound = rememberClickSound()
    val isPlain = containerColor == Color.Unspecified || containerColor == colors.card || containerColor == colors.surface
    val usesAccentFocus = (isPlain && !primary) || (bg.alpha in 0.01f..0.95f)
    val filledBg = if (usesAccentFocus) colors.accent else focusFill(bg, colors.isLight)
    val filledFg = if (usesAccentFocus) colors.onAccent else contrastLabel(filledBg)
    val spec = if (AppTheme.simpleUi) snap<Color>() else tween<Color>(MotionTokens.ControlColorDurationMs, easing = FastOutSlowInEasing)

    val animatedBg by animateColorAsState(if (focused && filledFocus) filledBg else bg, spec, label = "buttonBg")
    val animatedFg by animateColorAsState(if (focused && filledFocus) filledFg else fg, spec, label = "buttonFg")
    val borderColor by animateColorAsState(
        when {
            primary && focused -> contrastLabel(filledBg).copy(alpha = 0.30f)
            primary -> colors.onAccent.copy(alpha = 0.18f)
            focused -> Color.Transparent
            else -> colors.cardBorder
        },
        spec,
        label = "buttonBorder",
    )
    val activate = { clickSound(); onClick() }

    TvFocusFrame(
        focused = focused,
        cornerRadius = cornerRadius,
        ringColor = colors.focusRing,
        modifier = modifier,
    ) {
        Surface(
            onClick = activate,
            modifier = Modifier
                .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                .semantics { contentDescription = label; role = Role.Button }
                .touchClickable(enabled = focusable && gate, onClick = activate)
                .focusProperties { canFocus = focusable && gate }
                .onFocusChanged { focused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(cornerRadius)),
            colors = ClickableSurfaceDefaults.colors(containerColor = animatedBg, focusedContainerColor = animatedBg),
            border = ClickableSurfaceDefaults.border(border = Border(BorderStroke(1.dp, borderColor))),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.985f),
        ) {
            if (icon != null && iconOnly) {
                val minSide = if (compact) 34.dp else 40.dp
                Row(
                    modifier = Modifier
                        .defaultMinSize(minWidth = minSide, minHeight = minSide)
                        .padding(horizontal = if (badge != null) 9.dp else 8.dp, vertical = if (compact) 7.dp else 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                ) {
                    AppIcon(kind = icon, tint = animatedFg, size = if (compact) 17.dp else 19.dp)
                    if (!badge.isNullOrBlank()) {
                        Text(
                            text = badge,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = animatedFg,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.padding(horizontal = if (compact) 12.dp else 18.dp, vertical = if (compact) 7.dp else 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                ) {
                    if (icon != null) AppIcon(kind = icon, tint = animatedFg, size = if (compact) 15.dp else 17.dp)
                    Text(
                        text = label,
                        fontSize = if (compact) 14.sp else 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = animatedFg,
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
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        color = AppTheme.colors.textSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun StatusPill(text: String, active: Boolean, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val color by animateColorAsState(
        targetValue = if (active) colors.success else colors.textMuted,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(MotionTokens.ControlColorDurationMs, easing = FastOutSlowInEasing),
        label = "statusColor",
    )
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(modifier = Modifier.size(10.dp).background(color = color, shape = CircleShape))
        Text(text = text, fontSize = 14.sp, color = color, maxLines = 1)
    }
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
