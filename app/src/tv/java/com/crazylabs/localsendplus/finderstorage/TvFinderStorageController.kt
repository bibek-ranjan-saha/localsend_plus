package com.crazylabs.localsendplus.finderstorage

import android.content.Context
import com.crazylabs.localsendplus.data.SettingsStore
import com.squareup.moshi.Moshi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** TV implementation — Mac Finder Storage is a mobile-only feature. */
private class TvFinderStorageController : FinderStorageController {
    override val pairedClientCount: StateFlow<Int> = MutableStateFlow(0)
    override val currentChallenge: StateFlow<ActivePairingChallenge?> = MutableStateFlow(null)
    override val listeningPort: Int = 0

    override fun start() = Unit
    override fun setEnabled(enabled: Boolean) = Unit
    override fun stop() = Unit
    override fun revokeAll() = Unit
}

@Suppress("UNUSED_PARAMETER")
fun createFinderStorageController(
    context: Context,
    settings: SettingsStore,
    moshi: Moshi,
): FinderStorageController = TvFinderStorageController()
