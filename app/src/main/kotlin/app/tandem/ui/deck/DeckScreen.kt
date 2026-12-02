// SPDX-License-Identifier: GPL-3.0-or-later
@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)

package app.tandem.ui.deck

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import app.tandem.deck.DeckTiles
import app.tandem.designsystem.component.LeadingTile
import app.tandem.designsystem.component.SectionHeader
import app.tandem.designsystem.component.TandemConfirmDialog
import app.tandem.designsystem.component.TandemListRow
import app.tandem.designsystem.icon.TandemIcons
import app.tandem.plugins.macro.Macro
import app.tandem.plugins.macro.MacroPresets
import app.tandem.plugins.macro.MacroStep
import app.tandem.protocol.body.KeyModifiers
import app.tandem.protocol.body.MprisAction
import app.tandem.protocol.body.SpecialKey

/** Route entry for the macro deck. */
@Composable
fun DeckEntry(
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
    viewModel: DeckViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    LaunchedEffect(viewModel) { viewModel.messageFlow.collect { onMessage(it) } }
    DeckScreen(
        state = state,
        onBack = onBack,
        onRun = viewModel::run,
        onStop = viewModel::stop,
        onSave = viewModel::save,
        onDelete = viewModel::delete,
        onConfirm = viewModel::confirmRun,
        onCancelConfirm = viewModel::cancelConfirm,
    )
}

/** A grid of macro buttons. A long press edits a button; the plus button adds one. */
@Composable
fun DeckScreen(
    state: DeckUiState,
    onBack: () -> Unit,
    onRun: (Macro) -> Unit,
    onStop: () -> Unit,
    onSave: (Macro, Set<Int>) -> Unit,
    onDelete: (Long) -> Unit,
    onConfirm: () -> Unit,
    onCancelConfirm: () -> Unit,
) {
    var editing by remember { mutableStateOf<Macro?>(null) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.deck_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    if (state.running != null) {
                        TextButton(onClick = onStop) { Text(stringResource(R.string.deck_stop)) }
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { editing = Macro(0, "", "key", emptyList()) }) {
                Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.deck_add))
            }
        },
    ) { padding ->
        if (state.macros.isEmpty()) {
            Text(
                stringResource(R.string.deck_empty),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(padding).padding(16.dp),
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 104.dp),
            modifier = Modifier.padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(state.macros, key = { it.id }) { macro ->
                MacroKey(
                    macro,
                    running = state.running == macro.id,
                    onRun = { onRun(macro) },
                    onEdit = { editing = macro },
                )
            }
        }
    }

    editing?.let { macro ->
        MacroEditor(
            initial = macro,
            commands = state.commands,
            initialTiles = state.tiles[macro.id].orEmpty(),
            onDismiss = { editing = null },
            onSave = { saved, tiles ->
                onSave(saved, tiles)
                editing = null
            },
            onDelete = {
                onDelete(macro.id)
                editing = null
            },
        )
    }
    state.confirm?.let { macro ->
        TandemConfirmDialog(
            title = stringResource(R.string.deck_confirm_title, macro.label),
            text = stringResource(R.string.deck_confirm_body),
            confirmLabel = stringResource(R.string.commands_confirm_run),
            dismissLabel = stringResource(R.string.action_cancel),
            onConfirm = onConfirm,
            onDismiss = onCancelConfirm,
            icon = TandemIcons.Power,
            destructive = true,
        )
    }
}

@Composable
private fun MacroKey(
    macro: Macro,
    running: Boolean,
    onRun: () -> Unit,
    onEdit: () -> Unit,
) {
    Card(
        modifier =
            Modifier.fillMaxWidth().heightIn(min = 96.dp).combinedClickable(onClick = onRun, onLongClick = onEdit),
    ) {
        Column(
            modifier = Modifier.padding(12.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LeadingTile(
                initials = macro.label.take(1).uppercase().ifEmpty { "?" },
                contentDescription = null,
            )
            Text(
                if (running) stringResource(R.string.deck_running, macro.label) else macro.label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 2,
            )
        }
    }
}

@Composable
private fun MacroEditor(
    initial: Macro,
    commands: List<app.tandem.protocol.body.DesktopCommand>,
    initialTiles: Set<Int>,
    onDismiss: () -> Unit,
    onSave: (Macro, Set<Int>) -> Unit,
    onDelete: () -> Unit,
) {
    var label by remember { mutableStateOf(initial.label) }
    var steps by remember { mutableStateOf(initial.steps) }
    var tiles by remember { mutableStateOf(initialTiles) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(if (initial.id == 0L) R.string.deck_new else R.string.deck_edit))
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(MAX_LABEL) },
                    label = { Text(stringResource(R.string.deck_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (initial.id == 0L) {
                    Text(stringResource(R.string.deck_presets), style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MacroPresets.all.forEach { preset ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    if (label.isBlank()) label = preset.label
                                    steps = steps + preset.steps
                                },
                                label = { Text(preset.label) },
                            )
                        }
                    }
                }
                SectionHeader(stringResource(R.string.deck_steps))
                if (steps.isEmpty()) Text(stringResource(R.string.deck_no_steps))
                steps.forEachIndexed { index, step ->
                    TandemListRow(
                        headline = MacroSteps.describe(step),
                        trailing = {
                            Row {
                                IconButton(onClick = { steps = MacroSteps.move(steps, index, -1) }) {
                                    Icon(
                                        Icons.Filled.KeyboardArrowUp,
                                        contentDescription = stringResource(R.string.deck_move_up),
                                    )
                                }
                                IconButton(onClick = { steps = MacroSteps.move(steps, index, 1) }) {
                                    Icon(
                                        Icons.Filled.KeyboardArrowDown,
                                        contentDescription = stringResource(R.string.deck_move_down),
                                    )
                                }
                                IconButton(onClick = { steps = steps.filterIndexed { i, _ -> i != index } }) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = stringResource(R.string.deck_remove_step),
                                    )
                                }
                            }
                        },
                    )
                }
                AddStep(commands = commands, onAdd = { steps = steps + it })
                if (steps.any { it is MacroStep.Text }) {
                    Text(
                        stringResource(R.string.deck_text_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                SectionHeader(stringResource(R.string.deck_tiles))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..DeckTiles.COUNT).forEach { index ->
                        FilterChip(
                            selected = index in tiles,
                            onClick = { tiles = if (index in tiles) tiles - index else tiles + index },
                            label = { Text(stringResource(R.string.deck_tile_label, index)) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = label.isNotBlank() && steps.isNotEmpty(),
                onClick = { onSave(initial.copy(label = label.trim(), steps = steps), tiles) },
            ) { Text(stringResource(R.string.deck_save)) }
        },
        dismissButton = {
            Row {
                if (initial.id != 0L) {
                    TextButton(onClick = onDelete) {
                        Icon(Icons.Filled.Delete, contentDescription = null)
                        Text(stringResource(R.string.deck_delete))
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}

private enum class StepKind { Keys, Text, Command, Media, Delay }

@Composable
private fun AddStep(
    commands: List<app.tandem.protocol.body.DesktopCommand>,
    onAdd: (MacroStep) -> Unit,
) {
    var kind by remember { mutableStateOf(StepKind.Keys) }
    var key by remember { mutableStateOf("") }
    var special by remember { mutableStateOf<SpecialKey?>(null) }
    var mods by remember { mutableStateOf(KeyModifiers()) }
    var text by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StepKind.entries.forEach { option ->
                FilterChip(
                    selected = kind == option,
                    onClick = { kind = option },
                    label = { Text(option.name) },
                )
            }
        }
        when (kind) {
            StepKind.Keys -> {
                OutlinedTextField(
                    value = key,
                    onValueChange = {
                        key = it.take(1)
                        if (key.isNotEmpty()) special = null
                    },
                    label = { Text(stringResource(R.string.deck_key)) },
                    singleLine = true,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SpecialKey.entries.forEach { option ->
                        FilterChip(
                            selected = special == option,
                            onClick = {
                                special = if (special == option) null else option
                                if (special != null) key = ""
                            },
                            label = { Text(option.name) },
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(mods.ctrl, { mods = mods.copy(ctrl = !mods.ctrl) }, { Text("Ctrl") })
                    FilterChip(mods.alt, { mods = mods.copy(alt = !mods.alt) }, { Text("Alt") })
                    FilterChip(mods.shift, { mods = mods.copy(shift = !mods.shift) }, { Text("Shift") })
                    FilterChip(mods.superKey, { mods = mods.copy(superKey = !mods.superKey) }, { Text("Super") })
                }
                TextButton(
                    enabled = key.isNotEmpty() || special != null,
                    onClick = {
                        onAdd(MacroStep.Keys(key.ifEmpty { null }, special, mods))
                        key = ""
                        special = null
                    },
                ) { Text(stringResource(R.string.deck_add_step)) }
            }
            StepKind.Text -> {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(R.string.deck_text)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    enabled = text.isNotEmpty(),
                    onClick = {
                        onAdd(MacroStep.Text(text))
                        text = ""
                    },
                ) { Text(stringResource(R.string.deck_add_step)) }
            }
            StepKind.Command -> {
                if (commands.isEmpty()) Text(stringResource(R.string.deck_no_commands))
                commands.forEach { command ->
                    TandemListRow(
                        headline = command.name,
                        supporting = command.command,
                        onClick = { onAdd(MacroStep.Command(command.id, command.name, command.command)) },
                    )
                }
            }
            StepKind.Media ->
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MprisAction.entries.forEach { action ->
                        FilterChip(false, { onAdd(MacroStep.Media(action)) }, { Text(action.name) })
                    }
                }
            StepKind.Delay ->
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(250L, 500L, 1_000L, 2_000L).forEach { ms ->
                        FilterChip(false, { onAdd(MacroStep.Delay(ms)) }, { Text("$ms ms") })
                    }
                }
        }
    }
}

private const val MAX_LABEL = 24
