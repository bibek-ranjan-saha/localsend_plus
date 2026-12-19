package com.crazylabs.localsendplus.finderstorage

import android.content.Context
import com.crazylabs.localsendplus.data.SettingsStore
import com.squareup.moshi.Moshi
import kotlinx.coroutines.flow.StateFlow

/** Mobile implementation backed by [FinderStorageServer] + [FinderPairingManager]. */
private class MobileFinderStorageController(
    context: Context,
    private val settings: SettingsStore,
    moshi: Moshi,
) : FinderStorageController {

    private val appContext = context.applicationContext
    private val pairing = FinderPairingManager(appContext)
    private val server = FinderStorageServer(appContext, settings, moshi, pairing)

    override val pairedClientCount: StateFlow<Int> = pairing.pairedClientCount
    override val currentChallenge: StateFlow<ActivePairingChallenge?> = pairing.currentChallenge
    override val listeningPort: Int get() = server.listeningPort

    override fun start() {
        if (FinderStorageGate.isMobileSupported(appContext) && settings.finderStorageEnabled) {
            server.start()
        }
    }

    override fun setEnabled(enabled: Boolean) {
        if (enabled) server.start() else server.stop()
    }

    override fun stop() = server.stop()

    override fun revokeAll() = pairing.revokeAll()
}

fun createFinderStorageController(
    context: Context,
    settings: SettingsStore,
    moshi: Moshi,
): FinderStorageController = MobileFinderStorageController(context, settings, moshi)
