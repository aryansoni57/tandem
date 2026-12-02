// SPDX-License-Identifier: GPL-3.0-or-later
@file:OptIn(ExperimentalLayoutApi::class)

package app.tandem.ui.security

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tandem.R
import app.tandem.core.data.SettingsStore
import app.tandem.core.reach.ReachPlanner
import app.tandem.core.reach.ReconnectResult
import app.tandem.core.reach.RemoteReach
import app.tandem.core.reach.VpnMonitor
import app.tandem.designsystem.component.SectionHeader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class RemoteReachUiState(
    val addresses: List<String> = emptyList(),
    val vpnUp: Boolean = false,
    val last: ReconnectResult? = null,
)

@HiltViewModel
class RemoteReachViewModel
    @Inject
    constructor(
        private val settings: SettingsStore,
        private val reach: RemoteReach,
        vpn: VpnMonitor,
    ) : ViewModel() {
        private val last = MutableStateFlow<ReconnectResult?>(null)

        val state: StateFlow<RemoteReachUiState> =
            combine(settings.customIps, vpn.up, last) { ips, up, result ->
                RemoteReachUiState(ips.sorted(), up, result)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), RemoteReachUiState())

        /** Adds [text] if it is an address in numbers. Returns false when it is not. */
        fun add(text: String): Boolean {
            val address = ReachPlanner.parseLiteral(text) ?: return false
            viewModelScope.launch { settings.addCustomIp(address.hostAddress.orEmpty()) }
            return true
        }

        fun remove(address: String) {
            viewModelScope.launch { settings.removeCustomIp(address) }
        }

        fun reconnect() {
            viewModelScope.launch { last.value = reach.reconnectNow() }
        }

        private companion object {
            const val STOP_MS = 5_000L
        }
    }

/** Addresses of a laptop reached over a VPN, and a button to try them now. */
@Composable
fun RemoteReachCard(viewModel: RemoteReachViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    var text by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(stringResource(R.string.reach_header))
        Text(
            stringResource(if (state.vpnUp) R.string.reach_vpn_up else R.string.reach_vpn_down),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Text(
            stringResource(R.string.reach_body),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
        )
        FlowRow(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.addresses.forEach { address ->
                AssistChip(onClick = { viewModel.remove(address) }, label = { Text("$address  ✕") })
            }
        }
        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it
                invalid = false
            },
            label = { Text(stringResource(R.string.reach_address)) },
            isError = invalid,
            supportingText = { if (invalid) Text(stringResource(R.string.reach_invalid)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        )
        TextButton(
            onClick = {
                if (viewModel.add(text)) text = "" else invalid = true
            },
            enabled = text.isNotBlank(),
            modifier = Modifier.padding(horizontal = 8.dp),
        ) { Text(stringResource(R.string.reach_add)) }
        Button(onClick = viewModel::reconnect, modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(stringResource(R.string.reach_reconnect))
        }
        state.last?.let {
            Text(
                if (it.tried == 0) {
                    stringResource(R.string.reach_none)
                } else {
                    stringResource(R.string.reach_tried, it.tried)
                },
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
        }
    }
}
