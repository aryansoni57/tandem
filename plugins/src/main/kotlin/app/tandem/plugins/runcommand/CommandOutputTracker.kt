// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins.runcommand

import app.tandem.protocol.body.RunCommandOutput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** The output of one command run on the desktop. Newest runs come first in [CommandOutputTracker.runs]. */
data class CommandRun(
    val processId: Long,
    val deviceId: String,
    /** Key of the command, when the run could be matched to a request from this phone. */
    val commandKey: String?,
    val stdout: String,
    val stderr: String,
    val finished: Boolean,
    val success: Boolean?,
    val exitCode: Int?,
    /** True when output past [CommandOutputTracker.MAX_CHARS] was dropped. */
    val truncated: Boolean,
)

/**
 * Collects `kdeconnect.runcommand.output` into runs. The desktop names a run by a counter, not by the
 * command key, so [expect] remembers the last command this phone asked for and the next new run
 * within [MATCH_WINDOW_MS] gets that key.
 */
@Singleton
class CommandOutputTracker(
    output: Flow<DeviceOutput>,
    scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
) {
    @Inject
    constructor(state: RunCommandState) : this(
        state.output,
        CoroutineScope(SupervisorJob() + Dispatchers.Default),
    )

    private val runState = MutableStateFlow<List<CommandRun>>(emptyList())

    /** Latest runs first, at most [MAX_RUNS]. */
    val runs: StateFlow<List<CommandRun>> = runState.asStateFlow()

    private var pendingKey: String? = null
    private var pendingAt = 0L

    init {
        scope.launch { output.collect(::onOutput) }
    }

    /** Call when a run request for [commandKey] is sent. */
    @Synchronized
    fun expect(commandKey: String) {
        pendingKey = commandKey
        pendingAt = now()
    }

    @Synchronized
    private fun takePending(): String? {
        val key = pendingKey?.takeIf { now() - pendingAt <= MATCH_WINDOW_MS }
        pendingKey = null
        return key
    }

    private fun onOutput(item: DeviceOutput) {
        val output = item.output
        runState.update { runs ->
            val index = runs.indexOfFirst { it.processId == output.processId && it.deviceId == item.deviceId }
            val current =
                if (index >= 0) {
                    runs[index]
                } else {
                    CommandRun(output.processId, item.deviceId, takePending(), "", "", false, null, null, false)
                }
            val updated =
                when (output) {
                    is RunCommandOutput.Chunk -> current.append(output.stdout, output.stderr)
                    is RunCommandOutput.Finished ->
                        current.copy(finished = true, success = output.success, exitCode = output.exitCode)
                }
            val without = if (index >= 0) runs.filterIndexed { i, _ -> i != index } else runs
            (listOf(updated) + without).take(MAX_RUNS)
        }
    }

    private fun CommandRun.append(
        out: List<String>,
        err: List<String>,
    ): CommandRun {
        val (newOut, cutOut) = join(stdout, out)
        val (newErr, cutErr) = join(stderr, err)
        return copy(stdout = newOut, stderr = newErr, truncated = truncated || cutOut || cutErr)
    }

    private fun join(
        existing: String,
        lines: List<String>,
    ): Pair<String, Boolean> {
        if (lines.isEmpty()) return existing to false
        val added = lines.joinToString("\n")
        val combined = if (existing.isEmpty()) added else existing + "\n" + added
        return if (combined.length > MAX_CHARS) combined.take(MAX_CHARS) to true else combined to false
    }

    companion object {
        const val MAX_RUNS = 20
        const val MAX_CHARS = 64 * 1024
        const val MATCH_WINDOW_MS = 10_000L
    }
}
