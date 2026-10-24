package com.crazylabs.localsendplus.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import android.view.SoundEffectConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import com.crazylabs.localsendplus.ui.theme.AppTheme

/**
 * Shared, D-pad-first building blocks.
 *
 * Two rules drive everything here, because the user sits across the room:
 *
 *  1. **Every focused control is outlined, and the outline sits OUTSIDE the
 *     control.** The ring is drawn on a wrapper with reserved padding, so it
 *     never overlaps the button's own edge and never causes a layout jump.
 *  2. **Nothing snaps.** Ring colour, focus scale, switches and progress bars
 *     all animate, so the UI flows instead of flickering between states.
 *
 * Colours always come from [AppTheme], never from fixed constants, so light
 * mode and custom accents apply everywhere automatically.
 */

/** Thickness of the focus ring. */
internal val RingWidth = 2.dp

/** Distance between the control's edge and the ring. */
internal val RingGap = 2.dp

/**
 * How far the control is inset inside its focus frame.
 *
 * The frame paints the ring in its outermost [RingWidth], then insets the
 * control by the ring plus [RingGap] — which is what leaves a visible gap and
 * puts the outline *outside* the control instead of on its edge.
 */
internal val RingContentInset = RingWidth + RingGap

/**
 * How far every focused control grows.
 *
 * One number for the whole app on purpose: focus must feel like the *same*
 * thing moving around the screen. When a rail tab bounced but the button next
 * to it didn't, focus read as broken — so now rail tabs, buttons, settings
 * rows, folder cards and swatches all share this exact growth and the exact
 * same spring.
 */
internal const val FocusScale = 1.035f

/**
 * The single focus motion: one scale animation with one spring, shared by
 * every control. Apply it with `Modifier.graphicsLayer` on the control's focus
 * frame so the ring grows with the control instead of being left behind.
 *
 * In Simple UI mode the pop is skipped entirely — the control jumps to its
 * focused size with no spring frames to render.
 */
@Composable
internal fun rememberFocusScale(focused: Boolean): Float =
    animateFloatAsState(
        targetValue = if (focused) FocusScale else 1f,
        animationSpec = if (AppTheme.simpleUi) snap() else spring(
            dampingRatio = 0.78f,
            stiffness = 520f,
        ),
        label = "focusScale",
    ).value

/**
 * Whether the shared controls in this subtree may take focus.
 *
 * An overlay (dialog, language picker) wraps the screen behind it in
 * `CompositionLocalProvider(LocalControlsFocusable provides false)`, so the
 * D-pad can never wander off the dialog and into the page underneath — the
 * single biggest source of "I pressed OK and nothing happened" on TV.
 */
val LocalControlsFocusable = compositionLocalOf { true }

/**
 * Plays the platform's default click sound — the exact same "select" beep the
 * TV plays for its own native buttons.
 *
 * Compose does not get this for free: the whole UI is a single Android view, so
 * the framework never hears individual taps and stays silent (which is why
 * native apps beep and this app did not). Asking the view for the system sound
 * effect restores that feedback without bundling any custom audio — the device
 * plays its own sound, and the user's system-sound setting still applies.
 */
@Composable
fun rememberClickSound(): () -> Unit {
    val view = LocalView.current
    return remember(view) {
        { view.playSoundEffect(SoundEffectConstants.CLICK) }
    }
}

/**
 * The focused fill for buttons that carry their own colour: lift the hue
 * toward white in dark mode (it reads as "lit up") and toward black in light
 * mode (where a lighter fill would wash out against the page).
 */
internal fun focusFill(color: Color, isLight: Boolean): Color =
    lerp(color, if (isLight) Color.Black else Color.White, if (isLight) 0.10f else 0.20f)

/**
 * Picks a label colour that stays readable on any fill — used when a button
 * brightens on focus, so text contrast is recomputed instead of assumed.
 */
internal fun contrastLabel(background: Color): Color =
    if (background.luminance() > 0.45f) Color(0xFF101427) else Color.White

/**
 * Animated focus ring drawn *around* [content] rather than on top of it.
 *
 * The ring gets its own larger corner radius ([cornerRadius] plus the gap), so
 * it stays concentric with the control instead of cutting across its corners.
 * Because the ring lives inside the frame's bounds, it is never clipped by a
 * parent and never shifts the layout when focus moves.
 *
 * Public so one-off rows (like the file browser's back row) can share the
 * exact same focus language without becoming buttons.
 */
@Composable
fun TvFocusFrame(
    focused: Boolean,
    cornerRadius: Dp,
    ringColor: Color,
    modifier: Modifier = Modifier,
    /** Space between the ring and content. Set to zero for card/list rows. */
    ringGap: Dp = RingContentInset,
    /**
     * False for controls whose focus cue is a fill (the back affordances). The
     * frame then only reserves the shared inset, so those controls still line
     * up with ringed ones — they just never paint a ring.
     */
    ringEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val animatedRing by animateColorAsState(
        targetValue = if (focused && ringEnabled) ringColor else Color.Transparent,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(durationMillis = 130, easing = FastOutSlowInEasing),
        label = "focusRing",
    )
    Box(
        modifier = modifier
            .border(
                width = RingWidth,
                color = animatedRing,
                shape = RoundedCornerShape(cornerRadius + ringGap),
            )
            .padding(ringGap),
    ) {
        content()
    }
}

/**
 * A focusable card used for list rows and tiles. Gains an outside ring, a
 * solid tint shift and an always-visible hairline border — so an unfocused
 * screen still has structure instead of reading as blank.
 *
 * Cards grow with the same pop as every other control ([rememberFocusScale]),
 * so a folder row and a rail tab feel like one and the same focus. The growth
 * is small enough that neighbouring cards never collide.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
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
        animationSpec = if (AppTheme.simpleUi) snap() else tween(150, easing = FastOutSlowInEasing),
        label = "cardTint",
    )
    val scale = rememberFocusScale(focused)
    TvFocusFrame(
        focused = focused,
        cornerRadius = cornerRadius,
        ringColor = colors.accent,
        ringGap = 0.dp,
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
            content()
        }
    }
}
