package com.crazylabs.localsendplus.tile

import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.TileService

/**
 * Tells Quick Settings to re-bind our tiles so they show the current state.
 * Cheap and safe to call repeatedly — a no-op when no tile is present.
 */
fun refreshQuickSettingsTiles(context: Context) {
    runCatching {
        TileService.requestListeningState(
            context, ComponentName(context, LocalSendTileService::class.java)
        )
        TileService.requestListeningState(
            context, ComponentName(context, SendTileService::class.java)
        )
    }
}
