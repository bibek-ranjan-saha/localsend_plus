package com.crazylabs.localsendplus.ui.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInputModeManager

/**
 * Pointer-tap support for TV Material surfaces.
 *
 * `androidx.tv.material3.Surface(onClick = ...)` only reacts to D-pad
 * Enter/OK: internally it uses `focusable()` plus an `onKeyEvent` handler, not
 * `clickable`. That is correct for a remote, but it means taps do nothing on a
 * phone, tablet or touchscreen TV.
 *
 * This modifier adds the missing pointer path while leaving the focus/D-pad
 * system untouched, so the same control works with a remote and with a finger.
 * Call it with the same action that is passed to the surface's `onClick`.
 *
 * It also honours [LocalControlsFocusable]: when an overlay has locked the
 * page behind it, those controls ignore taps just as they ignore the D-pad.
 */
@Composable
fun Modifier.touchClickable(
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier {
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnLongClick by rememberUpdatedState(onLongClick)
    val active = enabled && LocalControlsFocusable.current
    if (!active) return this
    val hasLongClick = onLongClick != null
    return pointerInput(hasLongClick) {
        detectTapGestures(
            onLongPress = if (hasLongClick) {
                { currentOnLongClick?.invoke() }
            } else null,
            onTap = { currentOnClick() },
        )
    }
}

/**
 * Makes a full-screen scrim or backdrop swallow taps so they never reach the
 * page underneath. Compose hit-testing stops at the first sibling that has a
 * pointer handler, so this alone blocks taps, drags and scrolls from leaking.
 *
 * [onTap] runs for taps that land on this layer itself (or bubble up from
 * content that does not handle them). Use it for tap-outside-to-dismiss, and
 * put [consumeTaps] with no action on the dialog card so taps on the card's
 * blank areas don't count as "outside".
 */
@Composable
fun Modifier.consumeTaps(onTap: (() -> Unit)? = null): Modifier {
    val currentOnTap by rememberUpdatedState(onTap)
    return pointerInput(Unit) {
        detectTapGestures { currentOnTap?.invoke() }
    }
}

/**
 * True while the user is driving the UI with a remote, D-pad or keyboard.
 *
 * Focus rings and focus "pop" are how a remote user knows where they are, but
 * on a touchscreen they just leave a stale highlight on whatever was focused
 * last. Compose flips the mode to Touch on a tap and back to Keyboard on the
 * next key press, so a TV (never in touch mode) is unaffected and a phone with
 * a keyboard or gamepad gets the rings back as soon as it is used.
 */
@Composable
fun showFocusIndication(): Boolean =
    LocalInputModeManager.current.inputMode == InputMode.Keyboard
