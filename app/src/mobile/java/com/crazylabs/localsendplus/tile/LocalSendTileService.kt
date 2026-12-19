package com.crazylabs.localsendplus.tile

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.crazylabs.localsendplus.R
import com.crazylabs.localsendplus.service.LocalSendService

/**
 * Quick Settings tile that turns file *receiving* on or off without opening the
 * app. Available on API 24+; the manifest entry is simply ignored on devices
 * without Quick Settings.
 *
 * The tile is a pure view of [LocalSendService] state: it never starts the
 * server itself, it asks the service to, so there is exactly one owner of the
 * receive lifecycle.
 *
 * API notes:
 * - [Tile.setState] / [Tile.setLabel] work from API 24.
 * - [Tile.setSubtitle] only exists from API 29, so it is guarded.
 */
@RequiresApi(Build.VERSION_CODES.N)
class LocalSendTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        // Decide the target state up front: the service flips asynchronously,
        // so reading isRunning straight after start() would be stale.
        val turnOn = !LocalSendService.isRunning.get()
        if (turnOn) {
            LocalSendService.start(applicationContext)
        } else {
            LocalSendService.stop(applicationContext)
        }
        // Optimistic update so the tile reacts instantly to the tap.
        applyState(active = turnOn)
        refreshTile()
    }

    private fun refreshTile() = applyState(active = LocalSendService.isRunning.get())

    private fun applyState(active: Boolean) {
        val tile = qsTile ?: return
        val transferCount = LocalSendService.activeTransferCount.get()

        tile.state = if (active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(if (active) R.string.tile_label_active else R.string.tile_label_inactive)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                !active -> getString(R.string.tile_subtitle_inactive)
                transferCount > 0 -> resources.getQuantityString(R.plurals.tile_subtitle_receiving, transferCount, transferCount)
                else -> getString(R.string.tile_subtitle_active)
            }
        }
        tile.updateTile()
    }
}
