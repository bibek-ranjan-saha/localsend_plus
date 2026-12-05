package com.crazylabs.localsendplus.ui.components

import android.view.SoundEffectConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.crazylabs.localsendplus.data.model.TransferStage
import com.crazylabs.localsendplus.ui.theme.AppTheme
import com.crazylabs.localsendplus.ui.theme.MotionTokens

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
private val RingWidth = 3.dp

/** Distance between the control's edge and the ring. */
private val RingGap = 2.dp

/**
 * How far the control is inset inside its focus frame.
 *
 * The frame paints the ring in its outermost [RingWidth], then insets the
 * control by the ring plus [RingGap] — which is what leaves a visible gap and
 * puts the outline *outside* the control instead of on its edge.
 */
private val RingContentInset = RingWidth + RingGap

/**
 * How far every focused control grows.
 *
 * One number for the whole app on purpose: focus must feel like the *same*
 * thing moving around the screen. When a rail tab bounced but the button next
 * to it didn't, focus read as broken — so now rail tabs, buttons, settings
 * rows, folder cards and swatches all share this exact growth and the exact
 * same spring.
 */
internal const val FocusScale = MotionTokens.FocusScale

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
        targetValue = if (focused && showFocusIndication()) FocusScale else 1f,
        animationSpec = if (AppTheme.simpleUi) snap() else spring(
            dampingRatio = MotionTokens.FocusDampingRatio,
            stiffness = MotionTokens.FocusStiffness,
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
private fun focusFill(color: Color, isLight: Boolean): Color =
    lerp(color, if (isLight) Color.Black else Color.White, if (isLight) 0.10f else 0.20f)

/**
 * Picks a label colour that stays readable on any fill — used when a button
 * brightens on focus, so text contrast is recomputed instead of assumed.
 */
private fun contrastLabel(background: Color): Color =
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
    /** Space between the ring and content; cards use zero so the ring hugs the row. */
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
        targetValue = if (focused && ringEnabled && showFocusIndication()) ringColor else Color.Transparent,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(MotionTokens.ControlColorDurationMs, easing = FastOutSlowInEasing),
        label = "focusRing",
    )
    Box(
        modifier = modifier
            // The ring, with room to spare around the corners…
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
    /** Long-press OK on a remote, or a long touch press. */
    onLongClick: (() -> Unit)? = null,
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
    val scale = rememberFocusScale(focused)
    val activate = {
        clickSound()
        onClick()
    }
    val longActivate: (() -> Unit)? = onLongClick?.let { action -> { action() } }
    TvFocusFrame(
        focused = focused,
        cornerRadius = cornerRadius,
        ringColor = colors.focusRing,
        ringGap = 0.dp,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
    ) {
        Surface(
            onClick = activate,
            onLongClick = longActivate,
            modifier = Modifier
                .fillMaxWidth()
                .touchClickable(enabled = focusable && gate, onLongClick = longActivate, onClick = activate)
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

/**
 * The app's one and only button. Used for the back affordance, chips, dialog
 * actions — everything — so focus behaviour can never drift between screens.
 *
 * Unfocused buttons stay quiet as text actions; focus fills them with the
 * accent so the active action is obvious from across the room.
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
    /** Fills with the accent on focus instead of drawing a ring. */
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
    // A primary button is already accent-filled, so brightening its fill on
    // focus gives it a second cue beside the ring. Without this, a focused
    // primary button and an unfocused one look the same at a distance.
    val filledBg = when {
        primary -> focusFill(bg, colors.isLight)
        isPlain -> colors.accent
        else -> focusFill(bg, colors.isLight)
    }
    val filledFg = when {
        primary -> contrastLabel(filledBg)
        isPlain -> colors.onAccent
        else -> contrastLabel(filledBg)
    }

    val animatedBg by animateColorAsState(
        targetValue = if (focused && filledFocus) filledBg else bg,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(MotionTokens.ControlColorDurationMs, easing = FastOutSlowInEasing),
        label = "buttonBg",
    )
    val animatedFg by animateColorAsState(
        targetValue = if (focused && filledFocus) filledFg else fg,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(MotionTokens.ControlColorDurationMs, easing = FastOutSlowInEasing),
        label = "buttonFg",
    )

    // The same pop as every other control — full-width buttons included: the
    // padding around them leaves room, and a button that animates differently
    // from its neighbours is exactly what makes focus feel inconsistent.
    val scale = rememberFocusScale(focused)
    val activate = {
        clickSound()
        onClick()
    }
    TvFocusFrame(
        focused = focused,
        cornerRadius = cornerRadius,
        ringColor = colors.focusRing,
        // Every focused button gets the ring. A focused plain button fills
        // with the accent, which on its own looks the same as an unfocused
        // primary button beside it; the ring removes that doubt.
        ringEnabled = true,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
    ) {
        Surface(
            onClick = activate,
            modifier = Modifier
                .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                .touchClickable(enabled = focusable && gate, onClick = activate)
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
        animationSpec = if (AppTheme.simpleUi) snap() else tween(MotionTokens.ControlColorDurationMs, easing = FastOutSlowInEasing),
        label = "rowTint",
    )
    val scale = rememberFocusScale(focused && enabled)
    val activate = {
        clickSound()
        if (enabled) onCheckedChange(!checked)
    }
    TvFocusFrame(
        focused = focused && enabled,
        cornerRadius = cornerRadius,
        ringColor = colors.focusRing,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
    ) {
        Surface(
            onClick = activate,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .touchClickable(enabled = enabled && focusable && gate, onClick = activate)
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
            dampingRatio = MotionTokens.FocusDampingRatio,
            stiffness = MotionTokens.FocusStiffness,
        ),
        label = "knob",
    )
    val trackColor by animateColorAsState(
        targetValue = if (checked) colors.accent else colors.track,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(MotionTokens.ControlColorDurationMs, easing = FastOutSlowInEasing),
        label = "track",
    )
    val knobColor by animateColorAsState(
        targetValue = if (checked) Color.White else colors.textMuted,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(MotionTokens.ControlColorDurationMs, easing = FastOutSlowInEasing),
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

/** A focusable colour dot used to pick the app's accent. */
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
    val shape = CircleShape
    var focused by remember { mutableStateOf(false) }
    val clickSound = rememberClickSound()
    // Same pop as everything else — the ring and the swatch's own colour do
    // the rest of the talking.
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

    val activate = {
        clickSound()
        onClick()
    }
    Box(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .border(width = RingWidth, color = ring, shape = shape)
            .padding(RingContentInset),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            onClick = activate,
            modifier = Modifier
                .touchClickable(enabled = focusable && gate, onClick = activate)
                .focusProperties { canFocus = focusable && gate }
                .onFocusChanged { focused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(shape),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = color,
                focusedContainerColor = color,
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1f, pressedScale = 0.985f),
        ) {
            Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                if (selected) {
                    Text("\u2713", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

/** Small uppercase section heading. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        color = AppTheme.colors.textSecondary,
    )
}

/**
 * Transfer progress with a live, eased fill.
 *
 * A plain width animation is enough for a download sheet, but on a TV the bar
 * is the biggest moving object on screen. This version paints the fill in a
 * Canvas with a spring follow, a moving sheen, and a soft head glow so the bar
 * keeps flowing between progress reports instead of stepping. During checksum
 * verification the same bar changes character: the received track stays full
 * while a scanner beam sweeps it and checked blocks light up from the left.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    indeterminate: Boolean = false,
    stage: TransferStage? = null,
) {
    val colors = AppTheme.colors
    val simpleUi = AppTheme.simpleUi
    val verifying = stage == TransferStage.VERIFYING
    val postTransfer = verifying || stage == TransferStage.PUBLISHING
    val target = progress.coerceIn(0f, 1f)

    // Re-key by stage so a new phase starts from its own value. Without this
    // the bar would visibly rewind from 100% to 0% when checksum verification
    // begins, even though the file itself has already arrived.
    val animated by key(stage) {
        animateFloatAsState(
            targetValue = target,
            animationSpec = if (simpleUi) snap() else spring(
                dampingRatio = 0.94f,
                stiffness = 165f,
                visibilityThreshold = 0.0005f,
            ),
            label = "progress",
        )
    }

    val active = !indeterminate && !verifying && animated < 0.998f
    val sheenPhase = if (!simpleUi && active) {
        val transition = rememberInfiniteTransition(label = "progressSheen")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                tween(durationMillis = 1_500, easing = LinearEasing),
            ),
            label = "progressSheenPhase",
        )
        phase
    } else {
        0f
    }
    val scanPhase = if (!simpleUi && verifying) {
        val transition = rememberInfiniteTransition(label = "verifyScan")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                tween(durationMillis = 1_250, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "verifyScanPhase",
        )
        phase
    } else {
        0f
    }
    val workPhase = if (!simpleUi && indeterminate) {
        val transition = rememberInfiniteTransition(label = "indeterminateProgress")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                tween(durationMillis = 1_050, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "indeterminatePhase",
        )
        phase
    } else {
        0f
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp)),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val radius = h / 2f
            val corner = CornerRadius(radius, radius)
            val trackPath = Path().apply {
                addRoundRect(RoundRect(0f, 0f, w, h, corner))
            }

            drawRoundRect(
                color = colors.track,
                size = Size(w, h),
                cornerRadius = corner,
            )

            if (indeterminate) {
                val segmentWidth = w * 0.34f
                val segmentX = (w - segmentWidth) * workPhase
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(colors.accent, colors.accentSecondary),
                        startX = segmentX,
                        endX = segmentX + segmentWidth,
                    ),
                    topLeft = Offset(segmentX, 0f),
                    size = Size(segmentWidth, h),
                    cornerRadius = corner,
                )
                // A faint moving highlight makes the indeterminate segment feel
                // like it is working rather than sliding on rails.
                if (!simpleUi) {
                    val glowWidth = segmentWidth * 0.38f
                    val glowX = segmentX + segmentWidth * (0.18f + workPhase * 0.44f)
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.White.copy(alpha = 0.22f),
                                Color.Transparent,
                            ),
                            startX = glowX - glowWidth / 2f,
                            endX = glowX + glowWidth / 2f,
                        ),
                        topLeft = Offset(glowX - glowWidth / 2f, 0f),
                        size = Size(glowWidth, h),
                        cornerRadius = corner,
                    )
                }
            } else if (postTransfer) {
                // The received track stays full. The brighter segment is the
                // part that has actually been checked or copied so far.
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            colors.accent.copy(alpha = 0.22f),
                            colors.accentSecondary.copy(alpha = 0.20f),
                        ),
                        startX = 0f,
                        endX = w,
                    ),
                    size = Size(w, h),
                    cornerRadius = corner,
                )
                val checkedWidth = (w * animated).coerceIn(0f, w)
                if (checkedWidth > 0f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(colors.accentSecondary, colors.success),
                            startX = 0f,
                            endX = w,
                        ),
                        size = Size(checkedWidth, h),
                        cornerRadius = corner,
                    )
                }

                if (verifying && !simpleUi) {
                    // Block ticks give the scan a file-like structure: the
                    // bright fill moves through visible chunks rather than a
                    // generic loading track.
                    val tickCount = 20
                    repeat(tickCount) { index ->
                        val x = w * (index + 0.5f) / tickCount
                        drawLine(
                            color = colors.textPrimary.copy(alpha = 0.055f),
                            start = Offset(x, h * 0.20f),
                            end = Offset(x, h * 0.80f),
                            strokeWidth = 1.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }

                    val beamWidth = (w * 0.15f).coerceAtLeast(24.dp.toPx())
                    val beamCenter = beamWidth / 2f + (w - beamWidth) * scanPhase
                    clipPath(trackPath) {
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.26f),
                                    Color.Transparent,
                                ),
                                startX = beamCenter - beamWidth / 2f,
                                endX = beamCenter + beamWidth / 2f,
                            ),
                            topLeft = Offset(beamCenter - beamWidth / 2f, 0f),
                            size = Size(beamWidth, h),
                        )
                        drawLine(
                            color = Color.White.copy(alpha = 0.68f),
                            start = Offset(beamCenter, 0f),
                            end = Offset(beamCenter, h),
                            strokeWidth = 1.5.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
            } else {
                val fillWidth = (w * animated).coerceIn(0f, w)
                if (fillWidth > 0f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(colors.accent, colors.accentSecondary),
                            startX = 0f,
                            endX = w,
                        ),
                        size = Size(fillWidth, h),
                        cornerRadius = corner,
                    )

                    // A soft cap at the head makes the fill look like it has
                    // velocity instead of like a clipped rectangle.
                    if (fillWidth < w - 1f) {
                        drawCircle(
                            color = colors.accentSecondary.copy(alpha = 0.30f),
                            radius = h * 0.82f,
                            center = Offset(fillWidth - h * 0.35f, h / 2f),
                        )
                    }

                    if (!simpleUi && active) {
                        val fillPath = Path().apply {
                            addRoundRect(RoundRect(0f, 0f, fillWidth, h, corner))
                        }
                        val sheenWidth = 34.dp.toPx()
                        val sheenX = -sheenWidth + (fillWidth + sheenWidth * 2f) * sheenPhase
                        clipPath(fillPath) {
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.White.copy(alpha = 0.18f),
                                        Color.Transparent,
                                    ),
                                    startX = sheenX,
                                    endX = sheenX + sheenWidth,
                                ),
                                topLeft = Offset(sheenX, 0f),
                                size = Size(sheenWidth, h),
                            )
                        }
                    }
                }
            }

            // Keep the track's edge crisp without adding another layout node.
            drawRoundRect(
                color = colors.cardBorder.copy(alpha = 0.38f),
                size = Size(w, h),
                cornerRadius = corner,
                style = Stroke(width = 1.dp.toPx()),
            )
        }
    }
}

/** Status dot + label with a smoothly cross-fading colour. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun StatusPill(text: String, active: Boolean, modifier: Modifier = Modifier) {
    val colors = AppTheme.colors
    val color by animateColorAsState(
        targetValue = if (active) colors.success else colors.textMuted,
        animationSpec = if (AppTheme.simpleUi) snap() else tween(MotionTokens.ControlColorDurationMs, easing = FastOutSlowInEasing),
        label = "statusColor",
    )
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color = color, shape = CircleShape),
        )
        Text(text = text, fontSize = 14.sp, color = color)
    }
}

/**
 * Fades and lifts its content into place on first composition. Used sparingly —
 * once per screen or section — so the whole UI "arrives" instead of popping in,
 * without spending frames on long lists.
 *
 * In Simple UI mode the content is simply shown: the fade is skipped and no
 * animation frames are scheduled at all.
 */
@Composable
fun AnimatedAppear(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val simple = AppTheme.simpleUi
    val progress = remember { Animatable(if (simple) 1f else 0f) }
    LaunchedEffect(simple) {
        if (simple) {
            progress.snapTo(1f)
        } else {
            progress.animateTo(
                1f,
                spring(
                    dampingRatio = MotionTokens.ContentSpringDampingRatio,
                    stiffness = MotionTokens.ContentSpringStiffness,
                ),
            )
        }
    }
    Box(
        modifier = modifier.graphicsLayer {
            alpha = progress.value
            translationY = (1f - progress.value) * 10f
        },
    ) {
        content()
    }
}
