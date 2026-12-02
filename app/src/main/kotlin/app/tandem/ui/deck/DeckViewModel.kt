// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.ui.deck

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tandem.R
import app.tandem.deck.DeckShortcuts
import app.tandem.deck.DeckTiles
import app.tandem.plugins.macro.Macro
import app.tandem.plugins.macro.MacroResult
import app.tandem.plugins.macro.MacroRunner
import app.tandem.plugins.macro.MacroSafety
import app.tandem.plugins.macro.MacroStep
import app.tandem.plugins.macro.MacroStore
import app.tandem.plugins.runcommand.RunCommandState
import app.tandem.protocol.body.DesktopCommand
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DeckUiState(
    val macros: List<Macro> = emptyList(),
    val running: Long? = null,
    val commands: List<DesktopCommand> = emptyList(),
    /** A macro waiting for the user to confirm a risky command. */
    val confirm: Macro? = null,
    /** Quick Settings tiles (1 to 3) that run each macro. */
    val tiles: Map<Long, Set<Int>> = emptyMap(),
)

@HiltViewModel
class DeckViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val store: MacroStore,
        private val runner: MacroRunner,
        commandState: RunCommandState,
        private val safety: MacroSafety,
    ) : ViewModel() {
        private val confirm = MutableStateFlow<Macro?>(null)
        private val tileVersion = MutableStateFlow(0)
        private val messages = Channel<String>(Channel.BUFFERED)

        val messageFlow: Flow<String> = messages.receiveAsFlow()

        val state: StateFlow<DeckUiState> =
            combine(
                store.macros,
                runner.activeId,
                commandState.commands,
                confirm,
                tileVersion,
            ) { macros, running, commands, pending, _ ->
                DeckUiState(
                    macros = macros,
                    running = running,
                    commands = commands,
                    confirm = pending,
                    tiles = macros.associate { it.id to DeckTiles.tilesFor(context, it.id) },
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), DeckUiState())

        init {
            viewModelScope.launch { store.macros.collect { DeckShortcuts.publish(context, it) } }
        }

        /** Runs [macro], or asks first when it has a command that could power off or log out the laptop. */
        fun run(macro: Macro) {
            if (macro.steps.filterIsInstance<MacroStep.Command>().any(safety::isDestructive)) {
                confirm.value = macro
            } else {
                start(macro)
            }
        }

        fun confirmRun() {
            confirm.value?.let(::start)
            confirm.value = null
        }

        fun cancelConfirm() {
            confirm.value = null
        }

        fun stop() = runner.cancel()

        private fun start(macro: Macro) {
            runner.launch(macro.id, macro.steps) { result ->
                if (result is MacroResult.Failed) {
                    messages.trySend(context.getString(R.string.deck_failed, macro.label, result.index + 1))
                }
            }
        }

        /** Saves [macro] and points the chosen Quick Settings tiles at it. */
        fun save(
            macro: Macro,
            tiles: Set<Int>,
        ) {
            viewModelScope.launch {
                val position = if (macro.id == 0L) state.value.macros.size else macro.position
                val id = store.save(macro.copy(position = position))
                for (tile in 1..DeckTiles.COUNT) {
                    val current = DeckTiles.get(context, tile)?.macroId
                    when {
                        tile in tiles -> DeckTiles.set(context, tile, id, macro.label)
                        current == id -> DeckTiles.set(context, tile, null)
                    }
                }
                tileVersion.value++
            }
        }

        fun delete(id: Long) {
            viewModelScope.launch {
                store.delete(id)
                DeckTiles.forget(context, id)
                tileVersion.value++
            }
        }

        private companion object {
            const val STOP_MS = 5_000L
        }
    }
