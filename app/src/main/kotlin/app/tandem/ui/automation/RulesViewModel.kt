// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.ui.automation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tandem.core.device.DeviceManager
import app.tandem.core.device.DeviceState
import app.tandem.plugins.automation.Rule
import app.tandem.plugins.automation.RuleStore
import app.tandem.plugins.macro.Macro
import app.tandem.plugins.macro.MacroStore
import app.tandem.plugins.runcommand.RunCommandState
import app.tandem.protocol.body.DesktopCommand
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RulesUiState(
    val rules: List<Rule> = emptyList(),
    val devices: List<DeviceState> = emptyList(),
    val macros: List<Macro> = emptyList(),
    val commands: List<DesktopCommand> = emptyList(),
)

@HiltViewModel
class RulesViewModel
    @Inject
    constructor(
        private val store: RuleStore,
        deviceManager: DeviceManager,
        macroStore: MacroStore,
        commandState: RunCommandState,
    ) : ViewModel() {
        val state: StateFlow<RulesUiState> =
            combine(store.rules, deviceManager.deviceStates, macroStore.macros, commandState.commands) { r, d, m, c ->
                RulesUiState(r, d.filter { it.paired }, m, c)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), RulesUiState())

        fun save(rule: Rule) {
            viewModelScope.launch { store.save(rule) }
        }

        fun setEnabled(
            rule: Rule,
            enabled: Boolean,
        ) {
            viewModelScope.launch { store.setEnabled(rule, enabled) }
        }

        fun delete(id: Long) {
            viewModelScope.launch { store.delete(id) }
        }

        private companion object {
            const val STOP_MS = 5_000L
        }
    }
