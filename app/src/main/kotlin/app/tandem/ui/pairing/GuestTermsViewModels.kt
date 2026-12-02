// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.ui.pairing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tandem.core.device.DeviceManager
import app.tandem.core.device.DeviceState
import app.tandem.core.plugin.PluginRegistry
import app.tandem.core.trust.GuestTerms
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Guest terms being chosen. */
data class TermsUi(
    val durationMs: Long? = null,
    /** Null means every plugin. */
    val plugins: Set<String>? = null,
) {
    fun toTerms() = GuestTerms(durationMs, plugins)
}

/** The plugin ids a guest can be limited to. Plugins the phone only supports for itself are not listed. */
@HiltViewModel
class GuestPickerViewModel
    @Inject
    constructor(
        registry: PluginRegistry,
        private val draft: GuestTermsDraft,
    ) : ViewModel() {
        val allPlugins: List<String> = registry.all().map { it.id }

        private val ui = MutableStateFlow(TermsUi())
        val state: StateFlow<TermsUi> = ui

        fun setDuration(ms: Long?) = update(ui.value.copy(durationMs = ms))

        fun setLimited(limited: Boolean) = update(ui.value.copy(plugins = if (limited) allPlugins.toSet() else null))

        fun toggle(id: String) {
            val current = ui.value.plugins ?: return
            update(ui.value.copy(plugins = if (id in current) current - id else current + id))
        }

        private fun update(next: TermsUi) {
            ui.value = next
            // Nothing limited means a normal pairing: no draft.
            draft.terms = next.toTerms().takeIf { it.durationMs != null || it.plugins != null }
        }

        override fun onCleared() {
            draft.terms = null
        }
    }

/** Guest terms of one paired device. */
@HiltViewModel
class GuestDeviceViewModel
    @Inject
    constructor(
        private val devices: DeviceManager,
        registry: PluginRegistry,
    ) : ViewModel() {
        val allPlugins: List<String> = registry.all().map { it.id }

        val states: StateFlow<List<DeviceState>> = devices.deviceStates

        fun apply(
            deviceId: String,
            terms: GuestTerms,
        ) {
            viewModelScope.launch { devices.setGuestTerms(deviceId, terms) }
        }
    }
