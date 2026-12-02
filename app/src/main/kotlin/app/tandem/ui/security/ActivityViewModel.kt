// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.ui.security

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tandem.core.data.ActivityDao
import app.tandem.core.data.ActivityEntity
import app.tandem.core.data.SettingsStore
import app.tandem.core.device.DeviceManager
import app.tandem.core.device.DeviceState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ActivityUiState(
    val devices: List<DeviceState> = emptyList(),
    val selectedId: String? = null,
    val entries: List<ActivityEntity> = emptyList(),
    val enabled: Boolean = true,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ActivityViewModel
    @Inject
    constructor(
        deviceManager: DeviceManager,
        private val dao: ActivityDao,
        private val settings: SettingsStore,
    ) : ViewModel() {
        private val chosen = MutableStateFlow<String?>(null)

        private val paired: Flow<List<DeviceState>> =
            combine(deviceManager.deviceStates, chosen) { devices, _ -> devices.filter { it.paired } }

        private val selection: Flow<Pair<List<DeviceState>, String?>> =
            combine(paired, chosen) { devices, pick ->
                devices to (pick?.takeIf { id -> devices.any { it.deviceId == id } } ?: devices.firstOrNull()?.deviceId)
            }

        val state: StateFlow<ActivityUiState> =
            combine(selection, settings.activityLogEnabled) { (devices, selected), enabled ->
                Triple(devices, selected, enabled)
            }.flatMapLatest { (devices, selected, enabled) ->
                if (selected == null) {
                    flowOf(ActivityUiState(devices, null, emptyList(), enabled))
                } else {
                    dao.observe(selected, LIMIT).map { ActivityUiState(devices, selected, it, enabled) }
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ActivityUiState())

        fun select(deviceId: String) {
            chosen.value = deviceId
        }

        fun setEnabled(enabled: Boolean) {
            viewModelScope.launch { settings.setActivityLogEnabled(enabled) }
        }

        fun clear() {
            val id = state.value.selectedId ?: return
            viewModelScope.launch { dao.clear(id) }
        }

        private companion object {
            const val LIMIT = 200
        }
    }
