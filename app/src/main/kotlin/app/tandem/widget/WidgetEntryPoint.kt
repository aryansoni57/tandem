// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.widget

import android.content.Context
import app.tandem.plugins.macro.MacroStore
import app.tandem.plugins.status.LaptopStatusRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/** Gives the widgets, which Hilt does not build, the data they draw. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun macroStore(): MacroStore

    fun laptopStatus(): LaptopStatusRepository

    companion object {
        fun from(context: Context): WidgetEntryPoint =
            EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntryPoint::class.java)
    }
}
