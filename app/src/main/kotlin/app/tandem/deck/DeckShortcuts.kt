// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.deck

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import app.tandem.R
import app.tandem.plugins.macro.Macro
import app.tandem.plugins.macro.MacroModule

/** Publishes the first macros of the deck as launcher shortcuts. */
object DeckShortcuts {
    fun publish(
        context: Context,
        macros: List<Macro>,
    ) {
        val limit = ShortcutManagerCompat.getMaxShortcutCountPerActivity(context).coerceAtMost(MAX_SHORTCUTS)
        val shortcuts =
            macros.take(limit).map { macro ->
                ShortcutInfoCompat.Builder(context, "macro-${macro.id}")
                    .setShortLabel(macro.label)
                    .setIcon(IconCompat.createWithResource(context, R.drawable.ic_tile_deck))
                    .setIntent(
                        Intent(context, QuickActionActivity::class.java)
                            .setAction(QuickActionActivity.ACTION)
                            .putExtra(QuickActionActivity.EXTRA_ID, MacroModule.MACRO_ACTION)
                            .putExtra(QuickActionActivity.EXTRA_ARG, macro.id.toString()),
                    )
                    .build()
            }
        runCatching { ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts) }
    }

    private const val MAX_SHORTCUTS = 4
}
