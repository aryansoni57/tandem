// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.di

import app.tandem.plugins.macro.MacroSafety
import app.tandem.ui.remote.CommandClassifier
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object DeckModule {
    /** The same guess the commands screen uses to ask before running a risky command. */
    @Provides
    fun macroSafety(): MacroSafety = MacroSafety { CommandClassifier.isDestructive(it.name, it.command) }
}
