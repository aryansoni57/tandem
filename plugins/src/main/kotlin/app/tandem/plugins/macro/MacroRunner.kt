// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins.macro

import app.tandem.protocol.body.MprisAction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** What a macro step does on the laptop. Each returns false when the laptop did not accept it. */
interface MacroActions {
    suspend fun keys(step: MacroStep.Keys): Boolean

    suspend fun text(text: String): Boolean

    suspend fun command(key: String): Boolean

    suspend fun media(action: MprisAction): Boolean
}

sealed interface MacroResult {
    data object Done : MacroResult

    /** Step [index] was refused, so the rest did not run. */
    data class Failed(val index: Int) : MacroResult

    data object Cancelled : MacroResult
}

/**
 * Runs macros one step at a time. Only one macro runs at once: starting another cancels the first.
 * [gapMs] separates steps so the laptop sees key presses in order.
 */
class MacroRunner(
    private val actions: MacroActions,
    private val scope: CoroutineScope,
    private val gapMs: Long = DEFAULT_GAP_MS,
) {
    private val active = MutableStateFlow<Long?>(null)

    /** Id of the macro that is running now, or null. */
    val activeId: StateFlow<Long?> = active.asStateFlow()

    private var job: Job? = null

    /** Runs [steps] in this runner's scope and returns the job. */
    @Synchronized
    fun launch(
        id: Long,
        steps: List<MacroStep>,
        onDone: (MacroResult) -> Unit = {},
    ): Job {
        job?.cancel()
        val started =
            scope.launch {
                active.value = id
                try {
                    val result = run(steps)
                    onDone(result)
                } catch (e: CancellationException) {
                    onDone(MacroResult.Cancelled)
                    throw e
                } finally {
                    if (active.value == id) active.value = null
                }
            }
        job = started
        return started
    }

    @Synchronized
    fun cancel() {
        job?.cancel()
        job = null
        active.value = null
    }

    /** Runs [steps] to the end, or until one is refused. Cancelling the caller stops it between steps. */
    suspend fun run(steps: List<MacroStep>): MacroResult {
        steps.forEachIndexed { index, step ->
            val ok =
                when (step) {
                    is MacroStep.Keys -> actions.keys(step)
                    is MacroStep.Text -> actions.text(step.text)
                    is MacroStep.Command -> actions.command(step.key)
                    is MacroStep.Media -> actions.media(step.action)
                    is MacroStep.Delay -> {
                        delay(step.ms.coerceIn(0, MacroCodec.MAX_DELAY_MS))
                        true
                    }
                }
            if (!ok) return MacroResult.Failed(index)
            if (gapMs > 0 && step !is MacroStep.Delay) delay(gapMs)
        }
        return MacroResult.Done
    }

    companion object {
        const val DEFAULT_GAP_MS = 20L
    }
}
