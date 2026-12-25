package com.crazylabs.localsendplus.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * TV-only stubs for the touch helpers in `src/mobile`.
 *
 * A TV is driven by a remote, so pointer taps and swipe gestures are compiled
 * out entirely: every modifier is a no-op and focus indication stays enabled.
 * Keeping the same signatures lets the shared UI call them unchanged, and R8
 * removes the empty calls.
 */

@Suppress("UNUSED_PARAMETER")
@Composable
fun Modifier.touchClickable(
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = this

@Suppress("UNUSED_PARAMETER")
fun Modifier.consumeTaps(onTap: (() -> Unit)? = null): Modifier = this

/** TVs never enter touch mode, so a remote is always driving the UI. */
@Composable
fun showFocusIndication(): Boolean = true
