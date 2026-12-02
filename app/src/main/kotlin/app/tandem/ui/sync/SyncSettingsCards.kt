// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.ui.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import app.tandem.R
import app.tandem.core.data.NotifAppRuleEntity
import app.tandem.core.data.NotifDelivery
import app.tandem.core.policy.PauseReason
import app.tandem.designsystem.component.SectionHeader
import app.tandem.designsystem.component.TandemListRow
import app.tandem.designsystem.component.accessibleName

private const val QUIET_STEP_MINUTES = 30
private const val DAY_MINUTES = 24 * 60

/** One-time code relay: switch, sources, and the apps to scan. */
@Composable
fun OtpSettingsCard(viewModel: OtpSettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    var showApps by remember { mutableStateOf(false) }
    Column {
        SectionHeader(stringResource(R.string.otp_header))
        ToggleRow(R.string.otp_enabled, R.string.otp_enabled_body, state.enabled, viewModel::setEnabled)
        if (state.enabled) {
            ToggleRow(R.string.otp_sms, R.string.otp_sms_body, state.sms, viewModel::setSms)
            ToggleRow(R.string.otp_auto_clear, R.string.otp_auto_clear_body, state.autoClear, viewModel::setAutoClear)
            TandemListRow(
                headline = stringResource(R.string.otp_apps),
                supporting = stringResource(R.string.otp_apps_body, state.allowedApps.size),
                onClick = { showApps = !showApps },
            )
            if (showApps) {
                state.apps.forEach { app ->
                    TandemListRow(
                        headline = app.appName,
                        trailing = {
                            Switch(
                                checked = app.packageName in state.allowedApps,
                                onCheckedChange = { viewModel.setApp(app.packageName, it) },
                                modifier = Modifier.accessibleName(app.appName),
                            )
                        },
                    )
                }
            }
        }
    }
}

/** Quiet hours, burst bundling, and the per-app delivery mode. */
@Composable
fun MirroringSettingsCard(viewModel: MirroringSettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    var showApps by remember { mutableStateOf(false) }
    Column {
        SectionHeader(stringResource(R.string.mirror_header))
        ToggleRow(R.string.mirror_quiet, R.string.mirror_quiet_body, state.quietEnabled, viewModel::setQuietEnabled)
        if (state.quietEnabled) {
            TimeRow(
                label = stringResource(R.string.mirror_quiet_from),
                minutes = state.quietStart,
                onChange = { viewModel.setQuietHours(it, state.quietEnd) },
            )
            TimeRow(
                label = stringResource(R.string.mirror_quiet_to),
                minutes = state.quietEnd,
                onChange = { viewModel.setQuietHours(state.quietStart, it) },
            )
        }
        ToggleRow(R.string.mirror_bundle, R.string.mirror_bundle_body, state.bundle, viewModel::setBundle)
        TandemListRow(
            headline = stringResource(R.string.mirror_per_app),
            supporting = stringResource(R.string.mirror_per_app_body),
            onClick = { showApps = !showApps },
        )
        if (showApps) {
            state.apps.forEach { app -> DeliveryRow(app) { viewModel.setDelivery(app.packageName, it) } }
        }
    }
}

/** Pause background sync on low battery, Battery Saver or a metered network. */
@Composable
fun SyncPolicyCard(viewModel: SyncPolicyViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    Column {
        SectionHeader(stringResource(R.string.policy_header))
        ToggleRow(R.string.policy_manual, R.string.policy_manual_body, state.manual, viewModel::setManual)
        ToggleRow(R.string.policy_enabled, R.string.policy_enabled_body, state.enabled, viewModel::setEnabled)
        if (state.enabled) {
            Text(
                stringResource(R.string.policy_threshold),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(0, 10, 15, 20, 30).forEach { percent ->
                    FilterChip(
                        selected = state.threshold == percent,
                        onClick = { viewModel.setThreshold(percent) },
                        label = {
                            Text(if (percent == 0) stringResource(R.string.policy_never) else "$percent%")
                        },
                    )
                }
            }
            ToggleRow(R.string.policy_saver, R.string.policy_saver_body, state.batterySaver, viewModel::setBatterySaver)
            ToggleRow(R.string.policy_metered, R.string.policy_metered_body, state.metered, viewModel::setMetered)
        }
        if (state.enabled || state.manual) {
            Text(
                state.paused?.let { stringResource(R.string.policy_paused, stringResource(it.labelRes())) }
                    ?: stringResource(R.string.policy_running),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
        }
    }
}

/** Warn when the laptop's battery runs low. */
@Composable
fun LaptopAlertCard(viewModel: LaptopAlertViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    Column {
        SectionHeader(stringResource(R.string.laptop_alert_title))
        ToggleRow(R.string.laptop_alert_title, R.string.laptop_alert_body, state.enabled, viewModel::setEnabled)
        if (state.enabled) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(10, 15, 20, 30).forEach { percent ->
                    FilterChip(
                        selected = state.threshold == percent,
                        onClick = { viewModel.setThreshold(percent) },
                        label = { Text("$percent%") },
                    )
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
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

@Composable
private fun TimeRow(
    label: String,
    minutes: Int,
    onChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onChange(Math.floorMod(minutes - QUIET_STEP_MINUTES, DAY_MINUTES)) }) { Text("−") }
            Text("%02d:%02d".format(minutes / 60, minutes % 60), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { onChange(Math.floorMod(minutes + QUIET_STEP_MINUTES, DAY_MINUTES)) }) { Text("+") }
        }
    }
}

@Composable
private fun DeliveryRow(
    app: NotifAppRuleEntity,
    onChange: (NotifDelivery) -> Unit,
) {
    val next = NotifDelivery.entries[(app.delivery.ordinal + 1) % NotifDelivery.entries.size]
    TandemListRow(
        headline = app.appName,
        trailing = {
            TextButton(onClick = { onChange(next) }) { Text(stringResource(app.delivery.labelRes())) }
        },
    )
}

private fun NotifDelivery.labelRes(): Int =
    when (this) {
        NotifDelivery.DEFAULT -> R.string.mirror_delivery_default
        NotifDelivery.ALWAYS -> R.string.mirror_delivery_always
        NotifDelivery.WHEN_LOCKED -> R.string.mirror_delivery_locked
    }

private fun PauseReason.labelRes(): Int =
    when (this) {
        PauseReason.LOW_BATTERY -> R.string.policy_reason_battery
        PauseReason.BATTERY_SAVER -> R.string.policy_reason_saver
        PauseReason.METERED -> R.string.policy_reason_metered
        PauseReason.MANUAL -> R.string.policy_reason_manual
    }
