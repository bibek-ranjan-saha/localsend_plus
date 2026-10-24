package com.crazylabs.localsendplus.ui.components

import android.view.SoundEffectConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.ui.theme.AppTheme

/**
 * The app's one and only button. Used for the back affordance, chips, dialog
 * actions — everything — so focus behaviour can never drift between screens.
 *
 * Unfocused buttons are quiet text actions; focus fills them with the accent,
 * making the current action unmistakable from across the room.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvButton(
    label: String,
    modifier: Modifier = Modifier,
    containerColor: Color = Color.Unspecified,
    contentColor: Color = Color.Unspecified,
    compact: Boolean = false,
    /** Set when the button sits alone in a column and should stretch. */
    fillWidth: Boolean = false,
    focusable: Boolean = true,
    /**
     * The screen's primary action: takes the accent colour automatically —
     * nothing is passed in, so the button always follows the user's accent
     * picker. No fixed colours, no per-screen configuration.
     */
    primary: Boolean = false,
    /** Use a filled focus state; can be disabled for controls that need a ring. */
    filledFocus: Boolean = true,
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

    // Fill-only buttons: plain ones turn solid accent, coloured ones brighten
    // and re-pick their label colour for contrast. Everyone else keeps their
    // fill untouched — the ring is the focus cue.
    val isPlain = containerColor == Color.Unspecified ||
        containerColor == colors.card ||
        containerColor == colors.surface
    val filledBg = if (isPlain) colors.accent else focusFill(bg, colors.isLight)
    val filledFg = if (isPlain) colors.onAccent else contrastLabel(filledBg)

    val animatedBg by animateColorAsState(
        targetValue = if (focused && filledFocus) filledBg else bg,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(140, easing = FastOutSlowInEasing),
        label = "buttonBg",
    )
    val animatedFg by animateColorAsState(
        targetValue = if (focused && filledFocus) filledFg else fg,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(140, easing = FastOutSlowInEasing),
        label = "buttonFg",
    )

    // The same pop as every other control — full-width buttons included: the
    // padding around them leaves room, and a button that animates differently
    // from its neighbours is exactly what makes focus feel inconsistent.
    val scale = rememberFocusScale(focused)
    TvFocusFrame(
        focused = focused,
        cornerRadius = cornerRadius,
        ringColor = colors.accent,
        ringEnabled = !filledFocus,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
    ) {
        Surface(
            onClick = {
                clickSound()
                onClick()
            },
            modifier = Modifier
                .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                .focusProperties { canFocus = focusable && gate }
                .onFocusChanged { focused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(cornerRadius)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = animatedBg,
                focusedContainerColor = animatedBg,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.985f),
        ) {
            Box(
                modifier = Modifier.padding(
                    horizontal = if (compact) 12.dp else 18.dp,
                    vertical = if (compact) 7.dp else 11.dp,
                ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontSize = if (compact) 14.sp else 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    // Animated so the label lights up with the fill.
                    color = animatedFg,
                )
            }
        }
    }
}

/**
 * A whole settings row that can be focused and toggled. Making the row — not
 * the little switch — the focus target is what gives settings its focus border
 * and lets the user press OK anywhere on the line.
 *
 * Rows grow with the same pop as buttons and cards ([rememberFocusScale]), so
 * moving from the back button into a settings row feels like one motion.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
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
        targetValue = if (focused && enabled) {
            lerp(colors.card, colors.accent, 0.14f)
        } else {
            colors.card
        },
        animationSpec = if (AppTheme.simpleUi) snap() else tween(150, easing = FastOutSlowInEasing),
        label = "rowTint",
    )
    val scale = rememberFocusScale(focused && enabled)
    TvFocusFrame(
        focused = focused && enabled,
        cornerRadius = cornerRadius,
        ringColor = colors.accent,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
    ) {
        Surface(
            onClick = {
                clickSound()
                if (enabled) onCheckedChange(!checked)
            },
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .focusProperties { canFocus = focusable && gate }
                .onFocusChanged { focused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(cornerRadius)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = tint,
                focusedContainerColor = tint,
            ),
            border = ClickableSurfaceDefaults.border(
                border = Border(BorderStroke(1.dp, colors.cardBorder)),
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.985f),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = description,
                        fontSize = 13.sp,
                        color = descColor,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                TvSwitch(checked = checked)
            }
        }
    }
}

/** Non-interactive animated switch; the row around it owns focus. */
@Composable
fun TvSwitch(checked: Boolean, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val knobOffset by animateDpAsState(
        targetValue = if (checked) 24.dp else 2.dp,
        animationSpec = if (AppTheme.simpleUi) snap() else spring(
            dampingRatio = 0.82f,
            stiffness = 560f,
        ),
        label = "knob",
    )
    val trackColor by animateColorAsState(
        targetValue = if (checked) colors.accent else colors.track,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(160, easing = FastOutSlowInEasing),
        label = "track",
    )
    val knobColor by animateColorAsState(
        targetValue = if (checked) Color.White else colors.textMuted,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(160, easing = FastOutSlowInEasing),
        label = "knobColor",
    )
    Box(
        modifier = modifier
            .width(50.dp)
            .height(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(trackColor),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = knobOffset)
                .size(24.dp)
                .clip(CircleShape)
                .background(knobColor),
        )
    }
}
