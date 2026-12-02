// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.deck

import android.content.Context
import android.service.quicksettings.TileService

/**
 * Which macro each Quick Settings deck tile runs. A tile service cannot wait for the database, so
 * the choice is kept in plain preferences that it reads at once.
 */
object DeckTiles {
    const val COUNT = 3
    private const val FILE = "deck_tiles"

    data class Assignment(val macroId: Long, val label: String)

    fun get(
        context: Context,
        index: Int,
    ): Assignment? {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val id = prefs.getLong("id_$index", 0L)
        return if (id == 0L) null else Assignment(id, prefs.getString("label_$index", "") ?: "")
    }

    /** Points tile [index] at [macroId], or clears it when [macroId] is null. Other tiles on the same macro are kept. */
    fun set(
        context: Context,
        index: Int,
        macroId: Long?,
        label: String = "",
    ) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putLong("id_$index", macroId ?: 0L)
            .putString("label_$index", label)
            .apply()
        requestRefresh(context, index)
    }

    /** Which of the tiles run [macroId]. */
    fun tilesFor(
        context: Context,
        macroId: Long,
    ): Set<Int> = (1..COUNT).filter { get(context, it)?.macroId == macroId }.toSet()

    /** Drops tiles that point at a macro that no longer exists. */
    fun forget(
        context: Context,
        macroId: Long,
    ) = tilesFor(context, macroId).forEach { set(context, it, null) }

    private fun requestRefresh(
        context: Context,
        index: Int,
    ) {
        val service =
            when (index) {
                1 -> DeckTile1::class.java
                2 -> DeckTile2::class.java
                else -> DeckTile3::class.java
            }
        TileService.requestListeningState(context, android.content.ComponentName(context, service))
    }
}
