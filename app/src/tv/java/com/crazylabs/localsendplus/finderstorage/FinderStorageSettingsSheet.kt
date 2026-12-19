package com.crazylabs.localsendplus.finderstorage

import android.content.Context
import androidx.compose.runtime.Composable

/**
 * TV-only stub: Mac Finder Storage is hidden on TV (see SettingsScreen), so
 * the overlay and its TLS/mDNS implementation are not compiled into the TV
 * artifact.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun FinderStorageSettingsOverlay(
    context: Context,
    enabled: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onClose: () -> Unit,
) = Unit
