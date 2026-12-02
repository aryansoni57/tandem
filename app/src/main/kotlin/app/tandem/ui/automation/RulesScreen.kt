// SPDX-License-Identifier: GPL-3.0-or-later
@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.tandem.ui.automation

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import app.tandem.R
import app.tandem.designsystem.component.SectionHeader
import app.tandem.designsystem.component.TandemListRow
import app.tandem.designsystem.component.accessibleName
import app.tandem.plugins.automation.Action
import app.tandem.plugins.automation.Condition
import app.tandem.plugins.automation.Rule
import app.tandem.plugins.automation.RuleChoices
import app.tandem.plugins.automation.RuleTemplates
import app.tandem.plugins.automation.RuleText
import app.tandem.plugins.automation.SyncFeature
import app.tandem.plugins.automation.Trigger
import java.util.Locale

/** Route entry for the rules list. */
@Composable
fun RulesEntry(
    onBack: () -> Unit,
    viewModel: RulesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    RulesScreen(
        state = state,
        onBack = onBack,
        onSave = viewModel::save,
        onEnabled = viewModel::setEnabled,
        onDelete = viewModel::delete,
    )
}

/** "When this happens, do that" rules. A switch turns one on or off; tapping one edits it. */
@Composable
fun RulesScreen(
    state: RulesUiState,
    onBack: () -> Unit,
    onSave: (Rule) -> Unit,
    onEnabled: (Rule, Boolean) -> Unit,
    onDelete: (Long) -> Unit,
) {
    var editing by remember { mutableStateOf<Rule?>(null) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.rules_title)) },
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
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editing = Rule(0, true, "", Trigger.CallStarted) },
            ) { Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.rules_add)) }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxWidth().padding(padding).verticalScroll(rememberScrollState())) {
            if (state.rules.isEmpty()) {
                Text(
                    stringResource(R.string.rules_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(16.dp),
                )
            }
            state.rules.forEach { rule ->
                TandemListRow(
                    headline = rule.name,
                    supporting =
                        RuleText.describe(rule.trigger) + ": " + rule.actions.joinToString { RuleText.describe(it) },
                    onClick = { editing = rule },
                    trailing = {
                        Switch(
                            checked = rule.enabled,
                            onCheckedChange = { onEnabled(rule, it) },
                            modifier = Modifier.accessibleName(rule.name),
                        )
                    },
                )
            }
        }
    }
    editing?.let { rule ->
        RuleEditor(
            initial = rule,
            state = state,
            onDismiss = { editing = null },
            onSave = {
                onSave(it)
                editing = null
            },
            onDelete = {
                onDelete(rule.id)
                editing = null
            },
        )
    }
}

private enum class TriggerKind {
    Connected,
    Disconnected,
    WifiEnter,
    WifiLeave,
    Charging,
    Battery,
    Locked,
    LockedFor,
    Call,
    Time,
}

private fun Trigger.kind(): TriggerKind =
    when (this) {
        is Trigger.DeviceConnected -> TriggerKind.Connected
        is Trigger.DeviceDisconnected -> TriggerKind.Disconnected
        is Trigger.WifiEntered -> TriggerKind.WifiEnter
        is Trigger.WifiLeft -> TriggerKind.WifiLeave
        is Trigger.Charging -> TriggerKind.Charging
        is Trigger.BatteryBelow -> TriggerKind.Battery
        Trigger.PhoneLocked -> TriggerKind.Locked
        is Trigger.PhoneLockedFor -> TriggerKind.LockedFor
        Trigger.CallStarted -> TriggerKind.Call
        is Trigger.TimeAt -> TriggerKind.Time
    }

private fun TriggerKind.label(): Int =
    when (this) {
        TriggerKind.Connected -> R.string.rules_t_connected
        TriggerKind.Disconnected -> R.string.rules_t_disconnected
        TriggerKind.WifiEnter -> R.string.rules_t_wifi_enter
        TriggerKind.WifiLeave -> R.string.rules_t_wifi_leave
        TriggerKind.Charging -> R.string.rules_t_charging
        TriggerKind.Battery -> R.string.rules_t_battery
        TriggerKind.Locked -> R.string.rules_t_locked
        TriggerKind.LockedFor -> R.string.rules_t_locked_for
        TriggerKind.Call -> R.string.rules_t_call
        TriggerKind.Time -> R.string.rules_t_time
    }

private fun defaultTrigger(kind: TriggerKind): Trigger =
    when (kind) {
        TriggerKind.Connected -> Trigger.DeviceConnected()
        TriggerKind.Disconnected -> Trigger.DeviceDisconnected()
        TriggerKind.WifiEnter -> Trigger.WifiEntered("")
        TriggerKind.WifiLeave -> Trigger.WifiLeft("")
        TriggerKind.Charging -> Trigger.Charging(true)
        TriggerKind.Battery -> Trigger.BatteryBelow(20)
        TriggerKind.Locked -> Trigger.PhoneLocked
        TriggerKind.LockedFor -> Trigger.PhoneLockedFor(5)
        TriggerKind.Call -> Trigger.CallStarted
        TriggerKind.Time -> Trigger.TimeAt(22 * 60)
    }

@Composable
private fun RuleEditor(
    initial: Rule,
    state: RulesUiState,
    onDismiss: () -> Unit,
    onSave: (Rule) -> Unit,
    onDelete: () -> Unit,
) {
    var rule by remember { mutableStateOf(initial) }
    val context = LocalContext.current
    val askLocation =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { onSave(rule) }
    val save = {
        val needs = RuleText.needsLocation(rule.trigger)
        val granted =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        if (needs && !granted) {
            askLocation.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
        } else {
            onSave(rule)
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial.id == 0L) R.string.rules_new else R.string.rules_edit)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (initial.id == 0L) {
                    Text(stringResource(R.string.rules_templates), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RuleTemplates.all.forEach { template ->
                            FilterChip(selected = false, onClick = { rule = template }, label = { Text(template.name) })
                        }
                    }
                }
                OutlinedTextField(
                    value = rule.name,
                    onValueChange = { rule = rule.copy(name = it.take(MAX_NAME)) },
                    label = { Text(stringResource(R.string.rules_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                SectionHeader(stringResource(R.string.rules_when))
                TriggerEditor(rule.trigger) { rule = rule.copy(trigger = it) }
                if (RuleText.linkAlreadyGone(rule.trigger)) {
                    Text(
                        stringResource(R.string.rules_disconnect_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (RuleText.needsLocation(rule.trigger)) {
                    Text(stringResource(R.string.rules_location_note), style = MaterialTheme.typography.bodySmall)
                }
                SectionHeader(stringResource(R.string.rules_only_if))
                ConditionsEditor(rule.conditions) { rule = rule.copy(conditions = it) }
                SectionHeader(stringResource(R.string.rules_then))
                rule.actions.forEachIndexed { index, action ->
                    TandemListRow(
                        headline = describeAction(action, state),
                        trailing = {
                            IconButton(onClick = {
                                rule =
                                    rule.copy(
                                        actions =
                                            rule.actions.filterIndexed {
                                                    i,
                                                    _,
                                                ->
                                                i != index
                                            },
                                    )
                            }) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.rules_remove))
                            }
                        },
                    )
                }
                ActionAdder(state) { rule = rule.copy(actions = rule.actions + it) }
            }
        },
        confirmButton = {
            Button(enabled = RuleTemplates.isComplete(rule), onClick = save) {
                Text(stringResource(R.string.deck_save))
            }
        },
        dismissButton = {
            Row {
                if (initial.id != 0L) TextButton(onClick = onDelete) { Text(stringResource(R.string.deck_delete)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}

private fun describeAction(
    action: Action,
    state: RulesUiState,
): String =
    when (action) {
        is Action.RunMacro ->
            "Run macro " + (state.macros.firstOrNull { it.id == action.macroId }?.label ?: "(deleted)")
        else -> RuleText.describe(action)
    }

@Composable
private fun TriggerEditor(
    trigger: Trigger,
    onChange: (Trigger) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TriggerKind.entries.forEach { kind ->
            FilterChip(
                selected = trigger.kind() == kind,
                onClick = { if (trigger.kind() != kind) onChange(defaultTrigger(kind)) },
                label = { Text(stringResource(kind.label())) },
            )
        }
    }
    when (trigger) {
        is Trigger.WifiEntered ->
            OutlinedTextField(
                trigger.ssid,
                { onChange(Trigger.WifiEntered(it)) },
                label = { Text(stringResource(R.string.rules_ssid)) },
                singleLine = true,
            )
        is Trigger.WifiLeft ->
            OutlinedTextField(
                trigger.ssid,
                { onChange(Trigger.WifiLeft(it)) },
                label = { Text(stringResource(R.string.rules_ssid)) },
                singleLine = true,
            )
        is Trigger.Charging ->
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    trigger.on,
                    { onChange(Trigger.Charging(true)) },
                    { Text(stringResource(R.string.rules_starts)) },
                )
                FilterChip(
                    !trigger.on,
                    { onChange(Trigger.Charging(false)) },
                    { Text(stringResource(R.string.rules_stops)) },
                )
            }
        is Trigger.BatteryBelow ->
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10, 15, 20, 30, 50).forEach { percent ->
                    FilterChip(
                        trigger.percent == percent,
                        { onChange(Trigger.BatteryBelow(percent)) },
                        { Text("$percent%") },
                    )
                }
            }
        is Trigger.PhoneLockedFor ->
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RuleChoices.LOCKED_MINUTES.forEach { minutes ->
                    FilterChip(
                        trigger.minutes == minutes,
                        { onChange(Trigger.PhoneLockedFor(minutes)) },
                        { Text("$minutes min") },
                    )
                }
            }
        is Trigger.TimeAt -> MinuteStepper(trigger.minuteOfDay) { onChange(Trigger.TimeAt(it)) }
        else -> Unit
    }
}

@Composable
private fun ConditionsEditor(
    conditions: List<Condition>,
    onChange: (List<Condition>) -> Unit,
) {
    val connected = conditions.any { it is Condition.DeviceConnected }
    val window = conditions.filterIsInstance<Condition.TimeWindow>().firstOrNull()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(R.string.rules_c_connected), modifier = Modifier.weight(1f))
        Switch(
            checked = connected,
            onCheckedChange = { on ->
                onChange(
                    if (on) {
                        conditions + Condition.DeviceConnected()
                    } else {
                        conditions.filterNot { it is Condition.DeviceConnected }
                    },
                )
            },
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(R.string.rules_c_window), modifier = Modifier.weight(1f))
        Switch(
            checked = window != null,
            onCheckedChange = { on ->
                onChange(
                    if (on) {
                        conditions + Condition.TimeWindow(22 * 60, 7 * 60)
                    } else {
                        conditions.filterNot { it is Condition.TimeWindow }
                    },
                )
            },
        )
    }
    if (window != null) {
        MinuteStepper(window.startMinute) { start ->
            onChange(conditions.map { if (it is Condition.TimeWindow) it.copy(startMinute = start) else it })
        }
        MinuteStepper(window.endMinute) { end ->
            onChange(conditions.map { if (it is Condition.TimeWindow) it.copy(endMinute = end) else it })
        }
    }
}

@Composable
private fun MinuteStepper(
    minutes: Int,
    onChange: (Int) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { onChange(Math.floorMod(minutes - STEP, MINUTES_PER_DAY)) }) { Text("−") }
        Text(RuleText.time(minutes), style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = { onChange(Math.floorMod(minutes + STEP, MINUTES_PER_DAY)) }) { Text("+") }
    }
}

@Composable
private fun ActionAdder(
    state: RulesUiState,
    onAdd: (Action) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    TextButton(onClick = { open = !open }) { Text(stringResource(R.string.rules_add_action)) }
    if (!open) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(false, { onAdd(Action.LockLaptop) }, { Text(stringResource(R.string.rules_a_lock)) })
        FilterChip(false, { onAdd(Action.PauseLaptopMedia) }, { Text(stringResource(R.string.rules_a_pause)) })
        FilterChip(false, { onAdd(Action.Ping()) }, { Text(stringResource(R.string.rules_a_ping)) })
        listOf(0, 25, 50, 75).forEach { percent ->
            FilterChip(false, {
                onAdd(Action.SetLaptopVolume(percent))
            }, { Text(stringResource(R.string.rules_a_volume, percent)) })
        }
    }
    state.macros.forEach { macro ->
        TandemListRow(headline = stringResource(R.string.rules_a_macro, macro.label), onClick = {
            onAdd(Action.RunMacro(macro.id))
        })
    }
    state.commands.forEach { command ->
        TandemListRow(
            headline = stringResource(R.string.rules_a_command, command.name),
            supporting = command.command,
            onClick = { onAdd(Action.RunCommand(command.id, command.name, command.command)) },
        )
    }
    SyncFeature.entries.forEach { feature ->
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                false,
                { onAdd(Action.SetSync(feature, true)) },
                { Text(RuleText.describe(Action.SetSync(feature, true))) },
            )
            FilterChip(false, {
                onAdd(Action.SetSync(feature, false))
            }, { Text(RuleText.describe(Action.SetSync(feature, false))) })
        }
    }
    Text(
        String.format(Locale.ROOT, "%s", stringResource(R.string.rules_command_note)),
        style = MaterialTheme.typography.bodySmall,
    )
}

private const val MAX_NAME = 40
private const val STEP = 30
private const val MINUTES_PER_DAY = 24 * 60
