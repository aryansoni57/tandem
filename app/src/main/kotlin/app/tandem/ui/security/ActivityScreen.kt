// SPDX-License-Identifier: GPL-3.0-or-later
@file:OptIn(ExperimentalMaterial3Api::class)

package app.tandem.ui.security

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import app.tandem.R
import app.tandem.designsystem.component.TandemListRow
import app.tandem.designsystem.component.accessibleName
import java.text.DateFormat
import java.util.Date

/** Route entry for the activity log. */
@Composable
fun ActivityEntry(
    onBack: () -> Unit,
    viewModel: ActivityViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    ActivityScreen(
        state = state,
        onBack = onBack,
        onSelect = viewModel::select,
        onEnabled = viewModel::setEnabled,
        onClear = viewModel::clear,
    )
}

/** What each paired laptop did through this phone. Types and times only, never contents. */
@Composable
fun ActivityScreen(
    state: ActivityUiState,
    onBack: () -> Unit,
    onSelect: (String) -> Unit,
    onEnabled: (Boolean) -> Unit,
    onClear: () -> Unit,
) {
    val format = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.activity_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier =
                Modifier.fillMaxWidth().padding(padding).verticalScroll(rememberScrollState())
                    .padding(bottom = 24.dp),
        ) {
            TandemListRow(
                headline = stringResource(R.string.activity_enabled),
                supporting = stringResource(R.string.activity_enabled_body),
                trailing = {
                    Switch(
                        checked = state.enabled,
                        onCheckedChange = onEnabled,
                        modifier = Modifier.accessibleName(stringResource(R.string.activity_enabled)),
                    )
                },
            )
            if (state.devices.size > 1) {
                FlowRow(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.devices.forEach { device ->
                        FilterChip(
                            selected = device.deviceId == state.selectedId,
                            onClick = { onSelect(device.deviceId) },
                            label = { Text(device.name) },
                        )
                    }
                }
            }
            if (state.entries.isEmpty()) {
                Text(
                    stringResource(R.string.activity_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(16.dp),
                )
            }
            state.entries.forEach { entry ->
                TandemListRow(
                    headline = ActivityLabels.describe(entry.packetType, entry.outgoing),
                    supporting = format.format(Date(entry.timestamp)),
                )
            }
            if (state.entries.isNotEmpty()) {
                OutlinedButton(onClick = onClear, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(stringResource(R.string.activity_clear))
                }
            }
        }
    }
}
