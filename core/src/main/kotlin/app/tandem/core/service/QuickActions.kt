// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.core.service

import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Something a quick-settings tile, widget or app shortcut can start without opening the app.
 * Features contribute one with `@IntoMap @StringKey("<id>")`. [arg] is what the surface stored,
 * for example a macro id.
 */
fun interface QuickAction {
    /** Returns false when the action could not run, for example because no device is connected. */
    suspend fun run(arg: String?): Boolean
}

/** Looks up and runs quick actions by id. */
@Singleton
class QuickActions
    @Inject
    constructor(
        private val actions: Map<String, @JvmSuppressWildcards QuickAction>,
    ) {
        /** Returns false for an unknown id, or when the action itself reports failure. */
        suspend fun run(
            id: String,
            arg: String?,
        ): Boolean = actions[id]?.run(arg) ?: false
    }

/** Declares the multibound map so that an empty map still injects. */
@Module
@InstallIn(SingletonComponent::class)
abstract class QuickActionModule {
    @Multibinds
    abstract fun quickActions(): Map<String, @JvmSuppressWildcards QuickAction>
}
