// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.tiles

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.tandem.core.service.ConnectionService

/**
 * Base for tiles that run a quick action without opening the app. A subclass names the action and
 * its argument; the tile click hands both to [ConnectionService], which runs it in the foreground service.
 */
abstract class QuickActionTileService : TileService() {
    /** Id of the `QuickAction` this tile runs. */
    protected abstract val actionId: String

    /** Argument stored for this tile, for example a macro id, or null. */
    protected open fun actionArg(): String? = null

    override fun onStartListening() {
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        ConnectionService.runQuickAction(this, actionId, actionArg())
    }
}
