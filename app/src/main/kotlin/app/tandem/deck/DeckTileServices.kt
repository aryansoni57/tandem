// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.deck

import android.service.quicksettings.Tile
import app.tandem.plugins.macro.MacroModule
import app.tandem.tiles.QuickActionTileService

/** A Quick Settings tile that runs one macro, chosen in the deck editor. */
abstract class DeckTileService(private val index: Int) : QuickActionTileService() {
    override val actionId: String = MacroModule.MACRO_ACTION

    override fun actionArg(): String? = DeckTiles.get(this, index)?.macroId?.toString()

    override fun onStartListening() {
        val assignment = DeckTiles.get(this, index)
        qsTile?.apply {
            label =
                assignment?.label?.takeIf { it.isNotBlank() }
                    ?: getString(app.tandem.R.string.deck_tile_label, index)
            state = if (assignment == null) Tile.STATE_UNAVAILABLE else Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        if (DeckTiles.get(this, index) != null) super.onClick()
    }
}

class DeckTile1 : DeckTileService(1)

class DeckTile2 : DeckTileService(2)

class DeckTile3 : DeckTileService(3)
