// SPDX-License-Identifier: GPL-3.0-or-later
@file:OptIn(ExperimentalLayoutApi::class)

package app.tandem.ui.pairing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import app.tandem.R
import app.tandem.core.device.DeviceState
import app.tandem.core.trust.GuestTerms
import java.text.DateFormat
import java.util.Date

private val DURATIONS =
    listOf(
        null to R.string.guest_no_limit,
        GuestTerms.HOUR_MS to R.string.guest_1h,
        GuestTerms.DAY_MS to R.string.guest_1d,
        GuestTerms.WEEK_MS to R.string.guest_1w,
    )

@Composable
private fun TermsEditor(
    terms: TermsUi,
    allPlugins: List<String>,
    onDuration: (Long?) -> Unit,
    onLimited: (Boolean) -> Unit,
    onToggle: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.guest_ends), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DURATIONS.forEach { (ms, label) ->
                FilterChip(
                    selected = terms.durationMs == ms,
                    onClick = { onDuration(ms) },
                    label = { Text(stringResource(label)) },
                )
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.guest_limit), modifier = Modifier.padding(top = 8.dp))
            Switch(checked = terms.plugins != null, onCheckedChange = onLimited)
        }
        terms.plugins?.let { chosen ->
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                allPlugins.forEach { id ->
                    FilterChip(
                        selected = id in chosen,
                        onClick = { onToggle(id) },
                        label = { Text(PluginLabels.of(id)) },
                    )
                }
            }
        }
        Text(stringResource(R.string.guest_note), style = MaterialTheme.typography.bodySmall)
    }
}

/** Shown in the pairing sheet: a guest pairing and what it may use. The choice applies when pairing finishes. */
@Composable
fun GuestPicker(viewModel: GuestPickerViewModel = hiltViewModel()) {
    val terms by viewModel.state.collectAsState()
    Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(stringResource(R.string.guest_title), style = MaterialTheme.typography.titleSmall)
        TermsEditor(terms, viewModel.allPlugins, viewModel::setDuration, viewModel::setLimited, viewModel::toggle)
    }
}

/** Shown on a paired device: its current limits, and a way to change them. */
@Composable
fun GuestDeviceCard(
    device: DeviceState,
    viewModel: GuestDeviceViewModel = hiltViewModel(),
) {
    var editing by remember(device.deviceId) {
        mutableStateOf(TermsUi(plugins = device.allowedPlugins))
    }
    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.guest_title), style = MaterialTheme.typography.titleSmall)
        val expires = device.expiresAt
        Text(
            when {
                expires != null ->
                    stringResource(
                        R.string.guest_until,
                        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(expires)),
                    )
                device.allowedPlugins != null -> stringResource(R.string.guest_limited)
                else -> stringResource(R.string.guest_full)
            },
            style = MaterialTheme.typography.bodyMedium,
        )
        TermsEditor(
            terms = editing,
            allPlugins = viewModel.allPlugins,
            onDuration = { editing = editing.copy(durationMs = it) },
            onLimited = { editing = editing.copy(plugins = if (it) viewModel.allPlugins.toSet() else null) },
            onToggle = { id ->
                editing.plugins?.let { chosen ->
                    editing = editing.copy(plugins = if (id in chosen) chosen - id else chosen + id)
                }
            },
        )
        Button(onClick = { viewModel.apply(device.deviceId, editing.toTerms()) }) {
            Text(stringResource(R.string.guest_apply))
        }
    }
}
