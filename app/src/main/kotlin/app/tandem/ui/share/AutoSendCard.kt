// SPDX-License-Identifier: GPL-3.0-or-later
@file:OptIn(ExperimentalLayoutApi::class)

package app.tandem.ui.share

import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tandem.R
import app.tandem.autosend.AutoFolder
import app.tandem.autosend.MediaAccess
import app.tandem.core.data.SettingsStore
import app.tandem.designsystem.component.SectionHeader
import app.tandem.designsystem.component.TandemListRow
import app.tandem.designsystem.component.accessibleName
import app.tandem.plugins.automation.PhoneState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AutoSendUiState(
    val enabled: Boolean = false,
    val folders: Set<String> = emptySet(),
    val automatic: Boolean = false,
    val onlyWhileCharging: Boolean = false,
    val ssid: String? = null,
    val currentSsid: String? = null,
)

@HiltViewModel
class AutoSendViewModel
    @Inject
    constructor(
        private val settings: SettingsStore,
        phone: PhoneState,
    ) : ViewModel() {
        val state: StateFlow<AutoSendUiState> =
            combine(
                combine(settings.autoSendEnabled, settings.autoSendFolders, settings.autoSendAutomatic) { e, f, a ->
                    Triple(e, f, a)
                },
                settings.autoSendOnlyWhileCharging,
                settings.autoSendSsid,
                phone.ssid,
            ) { (enabled, folders, automatic), charging, ssid, current ->
                AutoSendUiState(enabled, folders, automatic, charging, ssid, current)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), AutoSendUiState())

        fun setEnabled(value: Boolean) {
            viewModelScope.launch { settings.setAutoSendEnabled(value) }
        }

        fun setFolder(
            folder: AutoFolder,
            on: Boolean,
        ) {
            viewModelScope.launch { settings.setAutoSendFolder(folder.name, on) }
        }

        fun setAutomatic(value: Boolean) {
            viewModelScope.launch { settings.setAutoSendAutomatic(value) }
        }

        fun setOnlyWhileCharging(value: Boolean) {
            viewModelScope.launch { settings.setAutoSendOnlyWhileCharging(value) }
        }

        fun setSsid(value: String?) {
            viewModelScope.launch { settings.setAutoSendSsid(value) }
        }

        private companion object {
            const val STOP_MS = 5_000L
        }
    }

/** Offer or send new pictures to the laptop. */
@Composable
fun AutoSendCard(viewModel: AutoSendViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val ask =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            if (result.values.any { it }) viewModel.setEnabled(true)
        }
    val toggle = { on: Boolean ->
        val granted =
            MediaAccess.permissions().any {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
        when {
            !on -> viewModel.setEnabled(false)
            granted -> viewModel.setEnabled(true)
            else -> ask.launch(MediaAccess.permissions().toTypedArray())
        }
    }
    Column {
        SectionHeader(stringResource(R.string.autosend_header))
        Row(R.string.autosend_enabled, R.string.autosend_enabled_body, state.enabled, toggle)
        if (state.enabled) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AutoFolder.entries.forEach { folder ->
                    FilterChip(
                        selected = folder.name in state.folders,
                        onClick = { viewModel.setFolder(folder, folder.name !in state.folders) },
                        label = {
                            Text(
                                stringResource(
                                    if (folder == AutoFolder.CAMERA) {
                                        R.string.autosend_camera
                                    } else {
                                        R.string.autosend_screenshots
                                    },
                                ),
                            )
                        },
                    )
                }
            }
            Row(R.string.autosend_automatic, R.string.autosend_automatic_body, state.automatic, viewModel::setAutomatic)
            Row(
                R.string.autosend_charging,
                R.string.autosend_charging_body,
                state.onlyWhileCharging,
                viewModel::setOnlyWhileCharging,
            )
            Row(
                R.string.autosend_wifi,
                R.string.autosend_wifi_body,
                state.ssid != null,
            ) { on -> viewModel.setSsid(if (on) state.currentSsid ?: "" else null) }
            if (state.ssid != null) {
                OutlinedTextField(
                    value = state.ssid.orEmpty(),
                    onValueChange = { viewModel.setSsid(it.ifEmpty { null }) },
                    label = { Text(stringResource(R.string.rules_ssid)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
            }
            Text(
                stringResource(R.string.autosend_note),
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun Row(
    title: Int,
    body: Int,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val name = stringResource(title)
    TandemListRow(
        headline = name,
        supporting = stringResource(body),
        trailing = { Switch(checked = checked, onCheckedChange = onChange, modifier = Modifier.accessibleName(name)) },
    )
}
