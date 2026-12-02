// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import app.tandem.core.policy.BatterySaver
import app.tandem.plugins.macro.MacroStore
import app.tandem.plugins.status.LaptopStatusRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Redraws the widgets when their data changes. Changes within a short time become one redraw. */
@OptIn(FlowPreview::class)
@Singleton
class WidgetRefresher
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val macros: MacroStore,
        private val status: LaptopStatusRepository,
        private val batterySaver: BatterySaver,
    ) {
        private var started = false

        @Synchronized
        fun start(scope: CoroutineScope) {
            if (started) return
            started = true
            scope.launch {
                macros.macros.distinctUntilChanged().debounce(DEBOUNCE_MS).collect {
                    if (!batterySaver.on.value) runCatching { DeckWidget().updateAll(context) }
                }
            }
            scope.launch {
                status.status.distinctUntilChanged().debounce(DEBOUNCE_MS).collect {
                    if (!batterySaver.on.value) runCatching { LaptopStatusWidget().updateAll(context) }
                }
            }
            // Redraw once when battery saver turns off, so the widgets are not left stale.
            scope.launch {
                batterySaver.on.drop(1).filter { !it }.collect { refreshAll() }
            }
        }

        private suspend fun refreshAll() {
            runCatching { DeckWidget().updateAll(context) }
            runCatching { LaptopStatusWidget().updateAll(context) }
        }

        private companion object {
            const val DEBOUNCE_MS = 2_000L
        }
    }
